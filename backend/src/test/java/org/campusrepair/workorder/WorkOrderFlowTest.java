package org.campusrepair.workorder;

import org.campusrepair.location.persistence.RepairOptionsStore;
import org.campusrepair.repair.DispatchService;
import org.campusrepair.workorder.api.WorkOrderDtos.*;
import org.campusrepair.workorder.domain.WorkOrderSource;
import org.campusrepair.workorder.persistence.WorkOrderCommands;
import org.campusrepair.workorder.persistence.WorkOrderQueries;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.campusrepair.repair.api.RepairDtos.*;
import org.campusrepair.repair.api.RepairFailure;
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

@SpringBootTest(properties = {"repair.mail-initial-delay=3600000", "repair.mail-from=sender@example.invalid",
    "repair.login-url=http://localhost/login"})
@EnabledIfEnvironmentVariable(named = "REPAIR_TEST_JDBC_URL", matches = "jdbc:postgresql:.*")
class WorkOrderFlowTest {
    private static final String SCHEMA = "workorder_test_" + UUID.randomUUID().toString().replace("-", "");
    private static final OffsetDateTime START = OffsetDateTime.parse("2027-01-02T10:00:00+08:00");
    private static final VisitWindow VISIT = new VisitWindow(START, START.plusHours(1), "请留人");
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    org.springframework.mail.MailSender sender;
    @Autowired org.campusrepair.notification.MailDelivery delivery;
    @Autowired org.campusrepair.attachment.persistence.PhotoStore photos;
    @Autowired JdbcTemplate db;
    @Autowired WorkOrderCommands commands;
    @Autowired WorkOrderQueries queries;
    @Autowired RepairOptionsStore options;
    @Autowired TransactionTemplate tx;
    @Autowired DispatchService dispatch;
    @Autowired WebApplicationContext context;
    MockMvc mvc;
    UUID admin, worker, other, student, building, location;
    String no;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        properties.add("repair.uploads-dir", () -> "target/" + SCHEMA);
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
        other = account("STUDENT");
        student = account("STUDENT");
        building = UUID.randomUUID();
        location = UUID.randomUUID();
        db.update("insert into building(id,name) values (?,'A')", building);
        db.update("insert into managed_building values (?,?)", admin, building);
        db.update("insert into repair_location(id,building_id,location_number,location_type) values (?,?,'301','PUBLIC_AREA')",
            location, building);
        login(student, "STUDENT");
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

    CreateWorkOrderRequest report(String text) {
        return new CreateWorkOrderRequest("retry", location, "水电", text, null, null);
    }

    @Test
    void concurrentRetriesCreateOneOrderAndOneAudit() throws Exception {
        var gate = new CyclicBarrier(2);
        Callable<WorkOrderCommands.Submission> submit = () -> {
            login(student, "STUDENT");
            try {
                gate.await(5, TimeUnit.SECONDS);
                return commands.create(report("漏水"));
            } finally {
                clear();
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = pool.invokeAll(List.of(submit, submit), 15, TimeUnit.SECONDS);
            var a = results.getFirst().get();
            var b = results.getLast().get();
            no = a.change().orderNo();
            assertEquals(no, b.change().orderNo());
            assertNotEquals(a.created(), b.created());
        }
        assertEquals(1, count("handling_record"));
        assertEquals(1, queries.list(1, 20, null, null, false).total());
        assertThrows(RepairFailure.class, () -> commands.create(report("改了内容")));
    }

    @Test
    void optionsAndProxyAreScopedAndSnapshotsSurvive() {
        var req = new RecordWorkOrderRequest(student, location, WorkOrderSource.OFFLINE, null, "漏水");
        login(account("DORM_ADMIN"), "DORM_ADMIN");
        assertTrue(options.options().locations().isEmpty());
        assertThrows(RepairFailure.class, () -> commands.record(req));
        login(admin, "DORM_ADMIN");
        assertTrue(options.options().categories().contains("其他"));
        assertEquals(location, options.options().locations().getFirst().locationId());
        no = commands.record(req).orderNo();
        assertEquals(admin, queries.detail(no).recordedBy());
        db.update("update repair_location set enabled=false,location_number='302' where id=?", location);
        assertTrue(options.options().locations().isEmpty());
        login(student, "STUDENT");
        assertEquals("301", queries.detail(no).location().locationNumber());
        assertThrows(RepairFailure.class, () -> commands.create(report("漏水")));
    }

    @Test
    void expiredUploadsAreRemovedButBoundPhotosSurviveCleanup() throws Exception {
        var file = new org.springframework.mock.web.MockMultipartFile("file", "test.png", "image/png", new byte[]{1});
        var purpose = org.campusrepair.attachment.domain.AttachmentPurpose.FAULT_PHOTO;
        var expired = photos.upload(file, purpose).uploadRef();
        var valid = photos.upload(file, purpose).uploadRef();
        db.update("update photo_upload set expires_at=now()-interval '1 second' where id=?", UUID.fromString(expired));
        var rejected = new CreateWorkOrderRequest("retry", location, "水电", "漏水", List.of(expired), null);
        assertThrows(RepairFailure.class, () -> commands.create(rejected));
        var request = new CreateWorkOrderRequest("retry", location, "水电", "漏水", List.of(valid), null);
        no = commands.create(request).change().orderNo();
        photos.removeExpired();
        assertEquals(0, db.queryForObject("select count(*) from photo_upload where uploaded_by=?", Integer.class, student));
        var photo = photos.download(queries.detail(no).attachments().getFirst().attachmentId());
        assertTrue(photo.resource().exists());
        assertFalse(java.nio.file.Files.exists(photo.resource().getFile().toPath().resolveSibling(expired)));
        java.nio.file.Files.delete(photo.resource().getFile().toPath());
    }

    @Test
    void failedMailCanRetryAndAcknowledgedMailIsNeverClaimedAgain() {
        db.update("update business_account set email='student@example.invalid' where id=?", student);
        no = commands.create(report("漏水")).change().orderNo();
        login(admin, "DORM_ADMIN");
        commands.request(no, new RequestSupplementRequest(0, "请补充"));
        org.mockito.Mockito.doThrow(new org.springframework.mail.MailSendException("offline")).doNothing()
            .when(sender).send(org.mockito.ArgumentMatchers.any(org.springframework.mail.SimpleMailMessage.class));
        delivery.deliver();
        assertEquals(PENDING_SUPPLEMENT, queries.detail(no).status());
        assertEquals(1, db.update("""
            update notification_task set next_attempt_at=now()
            where recipient_id=? and send_status='FAILED' and failure_reason is not null
            """, student));
        delivery.deliver();
        delivery.deliver();
        var messages = org.mockito.ArgumentCaptor.forClass(org.springframework.mail.SimpleMailMessage.class);
        org.mockito.Mockito.verify(sender, org.mockito.Mockito.times(2)).send(messages.capture());
        String text = messages.getValue().getText();
        assertTrue(text.contains(no) && text.contains("补充") && text.contains("http://localhost/login"));
        assertTrue(db.queryForObject("""
            select attempts=2 and send_status='ACKNOWLEDGED' and acknowledged_at-created_at<interval '1 minute'
            from notification_task where recipient_id=?
            """, Boolean.class, student));
    }

    @Test
    void supplementAuditAndNotificationRollBackTogether() {
        no = commands.create(report("漏水")).change().orderNo();
        login(admin, "DORM_ADMIN");
        var request = new RequestSupplementRequest(0, "请明确位置");
        tx.executeWithoutResult(t -> {
            commands.request(no, request);
            t.setRollbackOnly();
        });
        assertEquals(1, count("handling_record"));
        assertEquals(0, count("notification_task"));
        assertEquals(PENDING_INTAKE, queries.detail(no).status());
        commands.request(no, request);
        assertEquals(1, count("notification_task"));
        login(other, "STUDENT");
        var submit = new SubmitSupplementRequest(1, "水池漏水");
        assertThrows(RepairFailure.class, () -> commands.supplement(no, submit));
        login(student, "STUDENT");
        assertEquals("请明确位置", queries.detail(no).requestedInformation());
        assertEquals(no, commands.supplement(no, submit).orderNo());
        assertFalse(commands.create(report("漏水")).created());
        login(admin, "DORM_ADMIN");
        assertThrows(RepairFailure.class, () -> commands.intake(no, 1));
        assertEquals(3, count("handling_record"));
        var entry = queries.detail(no).timeline().getLast();
        assertEquals("漏水", entry.previousContent());
        assertEquals("水池漏水", entry.nextContent());
        assertEquals(INTAKE_ACCEPTED, commands.intake(no, 2).status());
    }

    @Test
    void linkedStudentOnlySeesPublicProgressAndCurrentWorkerHasAccess() {
        no = commands.create(report("甲的私人描述")).change().orderNo();
        login(other, "STUDENT");
        String duplicate = commands.create(report("水池漏水")).change().orderNo();
        login(admin, "DORM_ADMIN");
        commands.link(duplicate, new LinkDuplicateRequest(0, no));
        commands.intake(no, 0);
        dispatch.dispatch(no, 1, new DispatchRequest(1, worker, VISIT));
        db.update("""
            insert into attachment(id,order_no,uploaded_by,purpose,media_type,byte_count,storage_ref,visibility)
            values (gen_random_uuid(),?,?,'FAULT_PHOTO','image/png',100,'secret','PRIVATE')
            """, no, student);
        login(worker, "REPAIR_WORKER");
        assertEquals(WorkOrderView.WORKER, queries.detail(no).visibility());
        assertTrue(queries.detail(no).attachments().isEmpty());
        assertThrows(RepairFailure.class, () -> queries.detail(duplicate));
        login(account("REPAIR_WORKER"), "REPAIR_WORKER");
        assertThrows(RepairFailure.class, () -> queries.detail(no));
        login(other, "STUDENT");
        assertThrows(RepairFailure.class, () -> queries.detail(no));
        var view = queries.detail(duplicate);
        assertEquals(WorkOrderView.SHARED, view.visibility());
        assertEquals(SCHEDULED, view.sharedStatus());
        assertNotNull(view.visit());
        assertFalse(view.canAccept());
        assertNull(view.reporterId());
        assertTrue(view.attachments().isEmpty());
        assertFalse(view.toString().contains("甲的私人描述"));
        assertTrue(view.timeline().stream().allMatch(e -> e.actorId() == null && e.internalNotes() == null
            && e.previousContent() == null && e.nextContent() == null));
        assertEquals(1, queries.list(1, 10, building, LINKED, false).total());
    }

    @Test
    void rejectRoomsDifferentLocationsClosedAndDispatchedOrders() {
        no = commands.create(report("漏水")).change().orderNo();
        login(other, "STUDENT");
        String candidate = commands.create(report("漏水")).change().orderNo();
        login(admin, "DORM_ADMIN");
        var link = new LinkDuplicateRequest(0, no);
        db.update("update work_order set location_type_at_report='ROOM' where order_no=?", candidate);
        assertThrows(RepairFailure.class, () -> commands.link(candidate, link));
        var second = UUID.randomUUID();
        db.update("insert into repair_location values (?,?,'302','PUBLIC_AREA',true)", second, building);
        db.update("update work_order set location_type_at_report='PUBLIC_AREA',location_id=? where order_no=?",
            second, candidate);
        assertThrows(RepairFailure.class, () -> commands.link(candidate, link));
        db.update("update work_order set location_id=? where order_no=?", location, candidate);
        db.update("update work_order set status='CLOSED' where order_no=?", no);
        assertThrows(RepairFailure.class, () -> commands.link(candidate, link));
        db.update("update work_order set status='PENDING_INTAKE' where order_no=?", no);
        commands.intake(candidate, 0);
        dispatch.dispatch(candidate, 1, new DispatchRequest(1, worker, VISIT));
        assertThrows(RepairFailure.class, () -> commands.link(candidate, new LinkDuplicateRequest(2, no)));
        assertEquals(SCHEDULED, queries.detail(candidate).status());
    }

    @Test
    void httpValidatesAndDistinguishesCreateFromRetry() throws Exception {
        String path = "/api/v1/work-orders";
        String json = """
            {"submissionKey":"k","locationId":"%s","category":"其他","description":"漏水"}
            """.formatted(location);
        mvc.perform(post(path).contentType("application/json").content(json.replace("漏水", " ")))
            .andExpect(status().isBadRequest());
        mvc.perform(post(path).contentType("application/json").content(json)).andExpect(status().isCreated());
        mvc.perform(post(path).contentType("application/json").content(json)).andExpect(status().isOk());
        mvc.perform(post(path).contentType("application/json").content(json.replace("漏水", "其他故障")))
            .andExpect(status().isConflict());
    }

    @Test
    void overdueFilterKeepsCountAndEligibilityConsistent() {
        no = commands.create(report("漏水")).change().orderNo();
        db.update("update work_order set status='PENDING_ACCEPTANCE' where order_no=?", no);
        login(admin, "DORM_ADMIN");
        db.update("update repair_round set pending_acceptance_since=now()-interval '47 hours' where order_no=?", no);
        assertEquals(0, queries.list(1, 20, building, PENDING_ACCEPTANCE, true).total());
        db.update("update repair_round set pending_acceptance_since=now()-interval '48 hours' where order_no=?", no);
        var page = queries.list(1, 20, building, PENDING_ACCEPTANCE, true);
        assertEquals(1, page.total());
        assertTrue(page.items().getFirst().acceptanceOverdue());
        login(student, "STUDENT");
        assertTrue(queries.detail(no).canAccept());
        assertEquals(PENDING_ACCEPTANCE, queries.detail(no).status());
    }

    @Test
    void recurrenceRequiresOwnClosedOrder() {
        no = commands.create(report("漏水")).change().orderNo();
        var recurrence = new CreateWorkOrderRequest("again", location, "其他", "再次漏水", null, no);
        assertThrows(RepairFailure.class, () -> commands.create(recurrence));
        db.update("update work_order set status='CLOSED' where order_no=?", no);
        login(other, "STUDENT");
        assertThrows(RepairFailure.class, () -> commands.create(recurrence));
        login(student, "STUDENT");
        var change = commands.create(recurrence).change();
        assertNotEquals(no, change.orderNo());
        assertEquals(PENDING_INTAKE, change.status());
        assertEquals(no, queries.detail(change.orderNo()).originalOrderNo());
        assertEquals(CLOSED, queries.detail(no).status());
    }
}
