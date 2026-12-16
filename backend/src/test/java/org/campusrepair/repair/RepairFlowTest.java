package org.campusrepair.repair;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.campusrepair.repair.api.RepairDtos.*;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.domain.DispatchPath;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.campusrepair.workorder.domain.WorkOrderStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "REPAIR_TEST_JDBC_URL", matches = "jdbc:postgresql:.*")
class RepairFlowTest {
    private static final String SCHEMA = "repair_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final OffsetDateTime START = OffsetDateTime.parse("2027-01-02T10:00:00+08:00");
    private static final VisitWindow VISIT = new VisitWindow(START, START.plusHours(1), "请留人");
    @Autowired JdbcTemplate db;
    @Autowired DispatchService dispatch;
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    UUID admin, worker, other, student, building, location;
    String no;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", () -> System.getenv("REPAIR_TEST_JDBC_URL"));
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("spring.datasource.hikari.schema", () -> SCHEMA);
    }

    @AfterAll
    static void cleanup(@Autowired JdbcTemplate db) {
        db.execute("drop schema if exists " + SCHEMA + " cascade");
    }

    @BeforeEach
    void seed() {
        assertEquals(SCHEMA, db.queryForObject("select current_schema()", String.class));
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        admin = account("DORM_ADMIN");
        worker = account("REPAIR_WORKER");
        other = account("REPAIR_WORKER");
        student = account("STUDENT");
        building = UUID.randomUUID();
        location = UUID.randomUUID();
        no = "TEST-" + UUID.randomUUID();
        db.update("insert into building(id,name) values (?,'A')", building);
        db.update("insert into managed_building values (?,?)", admin, building);
        db.update("insert into repair_location(id,building_id,location_number,location_type) values (?,?,'301','ROOM')",
            location, building);
        db.update("""
            insert into work_order(order_no,reporter_id,location_id,building_name_at_report,
              location_number_at_report,location_type_at_report,category,description,status,source,
              created_at,updated_at,submission_key)
            values (?,?,?,'A','301','ROOM','水电','漏水','INTAKE_ACCEPTED','SELF_SERVICE',now(),now(),?)
            """, no, student, location, no);
        db.update("insert into repair_round(id,order_no,round_no) values (gen_random_uuid(),?,1)", no);
        login(admin, "DORM_ADMIN");
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    UUID account(String role) {
        UUID id = UUID.randomUUID();
        db.update("insert into business_account(id,login_id,password_hash,role) values (?,?,'test',?)",
            id, id.toString(), role);
        return id;
    }

    void login(UUID id, String role) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
            id.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    int count(String table) {
        return db.queryForObject("select count(*) from " + table
            + " where round_id in (select id from repair_round where order_no=?)", Integer.class, no);
    }

    void race(Runnable a, Runnable b, UUID id, String role) throws Exception {
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.of(a,b).stream().map(op -> (Callable<String>) () -> {
                login(id, role);
                try {
                    gate.await(5, TimeUnit.SECONDS);
                    op.run();
                    return "ok";
                } catch (RepairFailure conflict) {
                    return conflict.getMessage();
                } finally {
                    clear();
                }
            }).toList();
            var results = pool.invokeAll(jobs, 15, TimeUnit.SECONDS);
            var messages = List.of(results.get(0).get(), results.get(1).get());
            assertEquals(1, messages.stream().filter("ok"::equals).count(), messages.toString());
            assertTrue(messages.stream().anyMatch(m -> m.contains("刷新")), messages.toString());
        }
    }

    @Test
    void simultaneousDispatchAndTransferHaveExactlyOneWinner() throws Exception {
        race(() -> dispatch.dispatch(no, 1, new DispatchRequest(0, worker, VISIT)),
             () -> dispatch.transfer(no, 1, new ExternalTransferRequest(0, "总包", START)), admin, "DORM_ADMIN");
        assertEquals(1, count("dispatch_record"));
        assertEquals(1, count("handling_record"));
        String status = db.queryForObject("select status from work_order where order_no=?", String.class, no);
        assertEquals("SCHEDULED".equals(status) ? 1 : 0, count("notification_task"));
    }

    @Test
    void invalidRequestsNeverCreateRecords() throws Exception {
        String url = "/api/v1/work-orders/" + no + "/rounds/1/dispatch";
        String body = """
            {"expectedVersion":0,"workerId":"%s","visit":{"startAt":"%s","endAt":"%s","attendanceRequirement":"在场"}}
            """;
        mvc.perform(post(url).contentType("application/json").content(body.formatted(worker, START, START)))
            .andExpect(status().isBadRequest());
        db.update("update business_account set enabled=false where id=?", worker);
        mvc.perform(post(url).contentType("application/json").content(body.formatted(worker, START, START.plusHours(1))))
            .andExpect(status().isBadRequest());
        login(account("DORM_ADMIN"), "DORM_ADMIN");
        mvc.perform(post(url).contentType("application/json").content(body.formatted(other, START, START.plusHours(1))))
            .andExpect(status().isNotFound());
        assertEquals(0, count("dispatch_record"));
        assertEquals(0, count("handling_record"));
        assertEquals(0, count("notification_task"));
    }

    @Test
    void transferWaitsForScheduleAndKeepsHistory() {
        assertEquals(TRANSFERRED, dispatch.transfer(no,1,new ExternalTransferRequest(0,"总包",START)).status());
        assertEquals(0, count("notification_task"));
        assertThrows(RepairFailure.class, () -> dispatch.dispatch(no,1,new DispatchRequest(1,worker,VISIT)));
        assertEquals(SCHEDULED, dispatch.schedule(no,1,new ExternalScheduleRequest(1,"外部甲",VISIT)).status());
        assertThrows(RepairFailure.class, () -> dispatch.reassign(no,1,
            new ReassignmentRequest(2, DispatchPath.INTERNAL,worker,null,null,"改派")));
        dispatch.reassign(no,1,new ReassignmentRequest(2,DispatchPath.EXTERNAL,null,"外部乙",null,"轮班"));
        assertEquals(1, count("notification_task"));
        var later = new VisitWindow(START.plusHours(1),START.plusHours(2),"在场");
        assertEquals(SCHEDULED,dispatch.adjust(no,1,new AdjustVisitRequest(3,later,"延后")).status());
        assertEquals(2, count("notification_task"));
        assertEquals(4, count("dispatch_record"));
        assertEquals(4, count("handling_record"));
    }

    @Autowired RepairService repair;

    @Test
    void reassignmentRevokesOldWorkerAndKeepsVisitAndAudit() {
        dispatch.dispatch(no, 1, new DispatchRequest(0, worker, VISIT));
        login(worker, "REPAIR_WORKER");
        assertEquals(no, repair.tasks(1, 20, true).items().getFirst().orderNo());
        assertEquals(IN_REPAIR, repair.claim(no, 1, 1).status());
        assertEquals(0L, repair.tasks(1, 20, true).total());
        assertEquals(1L, repair.tasks(1, 20, false).total());
        login(admin, "DORM_ADMIN");
        var changed = dispatch.reassign(no, 1,
            new ReassignmentRequest(2, DispatchPath.INTERNAL, other, null, null, "换班"));
        assertEquals(SCHEDULED, changed.status());
        login(worker, "REPAIR_WORKER");
        assertEquals(0L, repair.tasks(1, 20, false).total());
        assertThrows(RepairFailure.class, () -> repair.claim(no, 1, 3));
        login(other, "REPAIR_WORKER");
        assertEquals(START.toInstant(), repair.tasks(1, 20, true).items().getFirst().visit().startAt().toInstant());
        repair.claim(no, 1, 3);
        login(worker, "REPAIR_WORKER");
        assertThrows(RepairFailure.class, () -> repair.complete(no, 1, new CompletionRequest(4, "已修好", null)));
        assertEquals(4, count("handling_record"));
        assertEquals(2, count("dispatch_record"));
        assertEquals(1, count("notification_task"));
    }

    @Test
    void externalWorkKeepsPrivateNotesSeparateAndDoesNotCreateWorkerTasks() {
        dispatch.transfer(no, 1, new ExternalTransferRequest(0, "总包", START));
        dispatch.schedule(no, 1, new ExternalScheduleRequest(1, null, VISIT));
        login(worker, "REPAIR_WORKER");
        assertTrue(repair.tasks(1, 10, false).items().isEmpty());
        assertThrows(RepairFailure.class, () -> repair.claim(no, 1, 2));
        login(admin, "DORM_ADMIN");
        assertEquals(SCHEDULED, repair.obstruct(no, 1, new ObstructionRequest(2, "缺配件", "明日送达")).status());
        repair.externalStart(no, 1, new StartExternalRequest(3, START));
        repair.progress(no, 1, new ProgressRequest(4, "配件到货", "仅内部可见"));
        assertEquals(PENDING_ACCEPTANCE, repair.complete(no, 1, new CompletionRequest(5, "已更换", List.of())).status());
        assertEquals(2, count("notification_task"));
        assertEquals("已更换", repair.result(no, 1).repairResult());
        login(student, "STUDENT");
        assertEquals("已更换", repair.result(no, 1).repairResult());
        login(account("STUDENT"), "STUDENT");
        assertThrows(RepairFailure.class, () -> repair.result(no, 1));
    }

    @Test
    void invalidCompletionAndMissingPhotoBindingLeaveTaskInRepair() throws Exception {
        dispatch.dispatch(no, 1, new DispatchRequest(0, worker, VISIT));
        login(worker, "REPAIR_WORKER");
        repair.claim(no, 1, 1);
        String url = "/api/v1/work-orders/" + no + "/rounds/1/completion";
        mvc.perform(post(url).contentType("application/json").content("""
            {"expectedVersion":2,"repairResult":" "}
            """)).andExpect(status().isBadRequest());
        mvc.perform(post(url).contentType("application/json").content("""
            {"expectedVersion":2,"repairResult":"修复","photoRefs":["unbound"]}
            """)).andExpect(status().isNotImplemented());
        assertEquals(IN_REPAIR, repair.tasks(1, 20, false).items().getFirst().status());
        assertEquals(1, count("notification_task"));
        assertEquals(2, count("handling_record"));
    }
}
