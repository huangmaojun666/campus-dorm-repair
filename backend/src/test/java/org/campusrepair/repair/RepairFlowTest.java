package org.campusrepair.repair;

import jakarta.servlet.Filter;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.campusrepair.acceptance.AcceptanceService;
import org.campusrepair.acceptance.api.AcceptanceDtos.AcceptanceRequest;
import org.campusrepair.acceptance.api.AcceptanceDtos.CreateRatingRequest;
import org.campusrepair.account.api.AccountDtos.CsrfTokenResponse;
import org.campusrepair.repair.api.RepairDtos.*;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.domain.DispatchPath;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.json.JsonMapper;

import static org.campusrepair.acceptance.domain.AcceptanceOutcome.*;
import static org.campusrepair.workorder.domain.WorkOrderStatus.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "REPAIR_TEST_JDBC_URL", matches = "jdbc:postgresql:.*")
class RepairFlowTest {
    private static final String SCHEMA = "repair_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final OffsetDateTime START = OffsetDateTime.parse("2027-01-02T10:00:00+08:00");
    private static final VisitWindow VISIT = new VisitWindow(START, START.plusHours(1), "请留人");
    @Autowired JdbcTemplate db;
    @Autowired DispatchService dispatch;
    @Autowired AcceptanceService acceptance;
    @Autowired JsonMapper jsonMapper;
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

    private void prepareAcceptance() {
        dispatch.dispatch(no, 1, new DispatchRequest(0, worker, VISIT));
        login(worker, "REPAIR_WORKER");
        repair.claim(no, 1, 1);
        repair.complete(no, 1, new CompletionRequest(2, "更换密封圈", null));
        login(student, "STUDENT");
    }

    @Test
    void reworkRetainsHistoryAndOnlyTheNewRoundCanBeAccepted() throws Exception {
        prepareAcceptance();
        // 用已绑定的附件元数据验证返修后的可见性。真实上传及绑定由 T33 联调。
        UUID photo = UUID.randomUUID();
        db.update("""
            insert into attachment(id,order_no,round_id,uploaded_by,purpose,media_type,byte_count,storage_ref,visibility)
            select ?,order_no,id,?,'RESULT_PHOTO','image/png',128,'test-photo','SHARED'
            from repair_round where order_no=? and round_no=1
            """, photo, worker, no);
        String first = "/api/v1/work-orders/" + no + "/rounds/1/acceptance";
        mvc.perform(post(first).contentType("application/json").content("""
                {"expectedVersion":3,"outcome":"NOT_FIXED","reason":"仍然漏水"}
                """))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.orderNo").value(no))
            .andExpect(jsonPath("$.roundNo").value(2)).andExpect(jsonPath("$.version").value(4))
            .andExpect(jsonPath("$.status").value("PENDING_REWORK"));
        assertEquals("仍然漏水", db.queryForObject("""
            select a.reason from acceptance_record a join repair_round r on a.round_id=r.id
            where r.order_no=? and r.round_no=1 and a.student_id=? and a.outcome='NOT_FIXED'
            """, String.class, no, student));
        assertEquals("更换密封圈", repair.result(no, 1).repairResult());
        assertEquals(1, count("dispatch_record"));
        assertEquals(1, db.queryForObject("""
            select count(*) from handling_record h join repair_round r on r.id=h.round_id
            where r.order_no=? and r.round_no=1 and h.operation_type='REPORT_NOT_FIXED'
              and h.actor_id=? and h.previous_status='PENDING_ACCEPTANCE' and h.next_status='PENDING_REWORK'
            """, Integer.class, no, student));
        login(admin, "DORM_ADMIN");
        dispatch.dispatch(no, 2, new DispatchRequest(4, other, VISIT));
        login(other, "REPAIR_WORKER");
        repair.claim(no, 2, 5);
        repair.complete(no, 2, new CompletionRequest(6, "更换阀门", null));
        login(student, "STUDENT");
        mvc.perform(post(first).contentType("application/json").content("""
                {"expectedVersion":7,"outcome":"FIXED"}
                """))
            .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ROUND_CONFLICT"));
        var closed = acceptance.accept(no, 2, new AcceptanceRequest(7, FIXED, null));
        assertEquals(CLOSED, closed.status());
        assertEquals(2, closed.roundNo());
        assertEquals(8, closed.version());
        assertEquals(2, count("acceptance_record"));
        assertEquals(2, count("dispatch_record"));
        assertEquals("更换密封圈", repair.result(no, 1).repairResult());
        assertEquals("更换阀门", repair.result(no, 2).repairResult());
        assertEquals(photo, repair.result(no, 1).photos().getFirst().attachmentId());
        assertTrue(repair.result(no, 2).photos().isEmpty());
        assertEquals(1, db.queryForObject("""
            select count(*) from handling_record h join repair_round r on h.round_id=r.id
            join acceptance_record a on a.round_id=r.id and a.student_id=h.actor_id
            where r.order_no=? and r.round_no=2 and h.actor_id=? and h.operation_type='CONFIRM_FIXED'
              and h.previous_status='PENDING_ACCEPTANCE' and h.next_status='CLOSED'
              and a.outcome='FIXED' and h.recorded_at=a.accepted_at
            """, Integer.class, no, student));
        login(worker, "REPAIR_WORKER");
        assertThrows(RepairFailure.class, () -> repair.result(no, 1));
    }

    // 固定认证身份，每个请求使用独立会话和实际 /auth/csrf 令牌，保留 Spring Security 过滤链。
    private MockHttpSession studentSession() {
        var session = new MockHttpSession();
        var security = SecurityContextHolder.createEmptyContext();
        security.setAuthentication(new UsernamePasswordAuthenticationToken(
            student.toString(), null, List.of(new SimpleGrantedAuthority("ROLE_STUDENT"))));
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, security);
        return session;
    }

    private MockHttpServletRequestBuilder studentPost(String url, String body) throws Exception {
        var session = studentSession();
        var response = mvc.perform(get("/api/v1/auth/csrf").session(session))
            .andExpect(status().isOk()).andReturn().getResponse();
        var csrf = jsonMapper.readValue(response.getContentAsByteArray(), CsrfTokenResponse.class);
        return post(url).session(session).header(csrf.headerName(), csrf.token())
            .contentType("application/json").content(body);
    }

    private void useSessionFilters() {
        clear();
        mvc = MockMvcBuilders.webAppContextSetup(context)
            .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
    }

    private void raceStudentRequests(String url, String first, String second) throws Exception {
        useSessionFilters();
        var requests = List.of(studentPost(url, first), studentPost(url, second));
        var gate = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = requests.stream().map(request -> (Callable<Integer>) () -> {
                gate.await(5, TimeUnit.SECONDS);
                var result = mvc.perform(request);
                int status = result.andReturn().getResponse().getStatus();
                if (status == 409) {
                    result.andExpect(jsonPath("$.code").isNotEmpty()).andExpect(jsonPath("$.message").isNotEmpty());
                }
                return status;
            }).toList();
            var results = pool.invokeAll(jobs, 15, TimeUnit.SECONDS);
            var statuses = List.of(results.get(0).get(), results.get(1).get());
            assertEquals(List.of(201, 409), statuses.stream().sorted().toList());
        }
    }

    @Test
    void simultaneousConflictingDecisionsProduceOneConsistentOutcome() throws Exception {
        prepareAcceptance();
        String url = "/api/v1/work-orders/" + no + "/rounds/1/acceptance";
        String fixed = "{\"expectedVersion\":3,\"outcome\":\"FIXED\"}";
        raceStudentRequests(url, fixed, """
            {"expectedVersion":3,"outcome":"NOT_FIXED","reason":"仍漏水"}
            """);
        mvc.perform(studentPost(url, fixed)).andExpect(status().isConflict());
        assertEquals(1, count("acceptance_record"));
        assertEquals(4, count("handling_record"));
        assertEquals(1, db.queryForObject("""
            select count(*) from work_order w join repair_round r on w.order_no=r.order_no
            join acceptance_record a on a.round_id=r.id
            join handling_record h on h.round_id=r.id and h.next_status=w.status
            where w.order_no=? and w.version=4 and r.round_no=1 and h.actor_id=a.student_id
              and h.previous_status='PENDING_ACCEPTANCE' and
              ((a.outcome='FIXED' and w.status='CLOSED' and h.operation_type='CONFIRM_FIXED'
                and (select count(*) from repair_round where order_no=w.order_no)=1)
               or (a.outcome='NOT_FIXED' and w.status='PENDING_REWORK' and h.operation_type='REPORT_NOT_FIXED'
                and (select count(*) from repair_round where order_no=w.order_no)=2))
            """, Integer.class, no));
    }

    @Test
    void concurrentRatingsAndRetriesKeepExactlyOneOriginalRating() throws Exception {
        prepareAcceptance();
        acceptance.accept(no, 1, new AcceptanceRequest(3, FIXED, null));
        String url = "/api/v1/work-orders/" + no + "/rating";
        String low = "{\"expectedVersion\":4,\"score\":1}";
        String high = "{\"expectedVersion\":4,\"score\":5}";
        raceStudentRequests(url, low, high);
        var original = mvc.perform(get(url).session(studentSession())).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        mvc.perform(studentPost(url, high)).andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ALREADY_RATED"));
        assertEquals(original, mvc.perform(get(url).session(studentSession())).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString());
        assertEquals(1, db.queryForObject("""
            select count(*) from rating t join work_order w on w.order_no=t.order_no
            where w.order_no=? and w.status='CLOSED' and w.version=4
              and t.student_id=? and t.score in (1,5)
            """, Integer.class, no, student));
    }

    @Test
    void deferringAndPassingTheOverdueThresholdDoNotDecideForTheStudent() throws Exception {
        prepareAcceptance();
        useSessionFilters();
        String url = "/api/v1/work-orders/" + no + "/rounds/1";
        String body = "{\"expectedVersion\":3,\"outcome\":\"FIXED\"}";
        mvc.perform(get(url + "/result")).andExpect(status().isUnauthorized());
        mvc.perform(post(url + "/acceptance").session(studentSession()).contentType("application/json").content(body))
            .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_INVALID"));
        for (String elapsed : List.of("47:59:59", "48:00:00")) {
            db.update("update repair_round set pending_acceptance_since=now()-cast(? as interval) where order_no=?",
                elapsed, no);
            mvc.perform(get(url + "/result").session(studentSession())).andExpect(status().isOk())
                .andExpect(jsonPath("$.repairResult").value("更换密封圈"));
            assertEquals(0, count("acceptance_record"));
            assertEquals(3, count("handling_record"));
        }
        mvc.perform(studentPost(url + "/acceptance", body)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    void failedAuditRollsBackDecisionNewRoundAndVersion() {
        prepareAcceptance();
        // 仅在本次测试的随机 schema 内模拟最后一步审计失败。
        db.execute("""
            alter table handling_record add constraint test_reject_rework
            check (operation_type <> 'REPORT_NOT_FIXED') not valid
            """);
        try {
            assertThrows(DataIntegrityViolationException.class, () ->
                acceptance.accept(no, 1, new AcceptanceRequest(3, NOT_FIXED, "仍漏水")));
        } finally {
            db.execute("alter table handling_record drop constraint test_reject_rework");
        }
        assertEquals(0, count("acceptance_record"));
        assertEquals(3, count("handling_record"));
        assertEquals(1, db.queryForObject("select count(*) from repair_round where order_no=?", Integer.class, no));
        assertEquals(CLOSED, acceptance.accept(no, 1, new AcceptanceRequest(3, FIXED, null)).status());
    }

    @Test
    void invalidDecisionsAndStaleVersionsDoNotWrite() throws Exception {
        prepareAcceptance();
        String url = "/api/v1/work-orders/" + no + "/rounds/1/acceptance";
        for (String json : List.of(
                "{\"expectedVersion\":3,\"outcome\":0}",
                "{\"expectedVersion\":3,\"outcome\":null}",
                "{\"expectedVersion\":3,\"outcome\":\"NOT_FIXED\"}",
                "{\"expectedVersion\":3,\"outcome\":\"NOT_FIXED\",\"reason\":\"  \"}")) {
            mvc.perform(post(url).contentType("application/json").content(json)).andExpect(status().isBadRequest());
        }
        mvc.perform(post(url).contentType("application/json").content("""
            {"expectedVersion":2,"outcome":"FIXED"}
            """)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        assertThrows(RepairFailure.class, () -> acceptance.rate(no, new CreateRatingRequest(3, 5, null)));
        assertEquals(0, count("acceptance_record"));
        assertEquals(3, count("handling_record"));
        assertTrue(acceptance.visibleRating(no).isEmpty());
    }

    @Test
    void onlyReporterCanDecideAndRateAndOnlyTheirAdminCanReadTheScore() throws Exception {
        prepareAcceptance();
        UUID linkedStudent = account("STUDENT");
        String duplicate = no + "-D";
        db.update("update repair_location set location_type='PUBLIC_AREA' where id=?", location);
        db.update("update work_order set location_type_at_report='PUBLIC_AREA' where order_no=?", no);
        db.update("""
            insert into work_order(order_no,reporter_id,location_id,building_name_at_report,
              location_number_at_report,location_type_at_report,category,description,status,source,
              created_at,updated_at,submission_key,main_order_no)
            values (?,?,?,'A','301','PUBLIC_AREA','水电','漏水','LINKED','SELF_SERVICE',now(),now(),?,?)
            """, duplicate, linkedStudent, location, duplicate, no);
        String ratingUrl = "/api/v1/work-orders/" + no + "/rating";
        login(linkedStudent, "STUDENT");
        assertEquals("更换密封圈", repair.result(no, 1).repairResult());
        assertThrows(RepairFailure.class, () -> acceptance.accept(no, 1, new AcceptanceRequest(3, FIXED, null)));
        assertThrows(RepairFailure.class, () -> acceptance.accept(duplicate, 1, new AcceptanceRequest(0, FIXED, null)));
        assertEquals(0, count("acceptance_record"));
        login(student, "STUDENT");
        acceptance.accept(no, 1, new AcceptanceRequest(3, FIXED, null));
        assertThrows(RepairFailure.class, () -> acceptance.accept(no, 1, new AcceptanceRequest(4, NOT_FIXED, "重复")));
        assertEquals(1, count("acceptance_record"));
        assertEquals(4, count("handling_record"));
        mvc.perform(get(ratingUrl)).andExpect(status().isNotFound());
        for (String score : List.of("0", "6")) {
            mvc.perform(post(ratingUrl).contentType("application/json").content("""
                {"expectedVersion":4,"score":%s}
                """.formatted(score))).andExpect(status().isBadRequest());
        }
        mvc.perform(post(ratingUrl).contentType("application/json").content("""
            {"expectedVersion":4,"score":5,"comment":"处理及时"}
            """)).andExpect(status().isCreated()).andExpect(jsonPath("$.score").value(5));
        mvc.perform(post(ratingUrl).contentType("application/json").content("""
            {"expectedVersion":4,"score":1}
            """)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_RATED"));
        mvc.perform(get(ratingUrl)).andExpect(status().isOk()).andExpect(jsonPath("$.score").value(5))
            .andExpect(jsonPath("$.comment").value("处理及时")).andExpect(jsonPath("$.submittedAt").isNotEmpty());
        login(admin, "DORM_ADMIN");
        mvc.perform(get(ratingUrl)).andExpect(status().isOk()).andExpect(jsonPath("$.score").value(5))
            .andExpect(jsonPath("$.comment").doesNotExist()).andExpect(jsonPath("$.submittedAt").isNotEmpty());
        login(account("DORM_ADMIN"), "DORM_ADMIN");
        mvc.perform(get(ratingUrl)).andExpect(status().isNotFound());
        login(linkedStudent, "STUDENT");
        mvc.perform(get(ratingUrl)).andExpect(status().isNotFound());
        mvc.perform(post(ratingUrl).contentType("application/json").content("""
            {"expectedVersion":4,"score":1}
            """)).andExpect(status().isNotFound());
        login(account("STUDENT"), "STUDENT");
        mvc.perform(get(ratingUrl)).andExpect(status().isNotFound());
        login(worker, "REPAIR_WORKER");
        assertTrue(acceptance.visibleRating(no).isEmpty());
        assertThrows(RepairFailure.class, () -> acceptance.rate(no, new CreateRatingRequest(4, 1, null)));
    }

    @Test
    void closedStatusAloneDoesNotAuthorizeRating() {
        prepareAcceptance();
        db.update("update work_order set status='CLOSED' where order_no=?", no);
        assertThrows(RepairFailure.class, () -> acceptance.rate(no, new CreateRatingRequest(3, 4, null)));
        assertTrue(acceptance.visibleRating(no).isEmpty());
    }
}
