package org.campusrepair.workorder.persistence;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;
import org.campusrepair.attachment.persistence.PhotoStore;
import org.campusrepair.location.persistence.RepairOptionsStore;
import org.campusrepair.notification.domain.NotificationEventType;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.campusrepair.repair.persistence.RoundStore;
import org.campusrepair.repair.persistence.RoundStore.Audit;
import org.campusrepair.workorder.api.WorkOrderDtos.*;
import org.campusrepair.workorder.domain.WorkOrderSource;
import org.campusrepair.workorder.domain.WorkOrderStatus;
import org.campusrepair.workorder.domain.WorkOrderTransitions;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static org.campusrepair.account.domain.AccountRole.*;
import static org.campusrepair.workorder.domain.WorkOrderTransitions.Action.*;

@Service
@Transactional
public class WorkOrderCommands {
    private final PhotoStore photos;
    private final JdbcTemplate db;
    private final RepairAccounts accounts;
    private final RoundStore rounds;
    private final RepairOptionsStore options;

    public WorkOrderCommands(JdbcTemplate db, RepairAccounts accounts, RoundStore rounds, RepairOptionsStore options, PhotoStore photos) {
        this.photos = photos;
        this.db = db;
        this.accounts = accounts;
        this.rounds = rounds;
        this.options = options;
    }

    public record Submission(WorkOrderChange change, boolean created) {}

    public Submission create(CreateWorkOrderRequest req) {
        var actor = accounts.current();
        if (actor.role() != STUDENT) throw RepairFailure.forbidden();
        var prior = replay(actor.id(), req);
        if (prior != null) return prior;
        options.checkCategory(req.category());
        if (req.originalOrderNo() != null && db.queryForList("""
                select order_no from work_order where order_no=? and reporter_id=? and status='CLOSED' for share
                """, String.class, req.originalOrderNo(), actor.id()).isEmpty()) {
            throw RepairFailure.invalid("originalOrderNo", "只能关联本人已关闭的工单");
        }
        var created = insert(actor.id(), null, req.locationId(), WorkOrderSource.SELF_SERVICE,
            req.category(), req.description(), req.submissionKey(), req.originalOrderNo());
        if (created != null && req.photoRefs() != null && !req.photoRefs().isEmpty()) {
            photos.bind(created.orderNo(), null, actor.id(), req.photoRefs());
        }
        // 唯一索引仲裁并发提交。READ COMMITTED 下新语句能读取已提交的胜出记录。
        return created == null ? Objects.requireNonNull(replay(actor.id(), req)) : new Submission(created, true);
    }

    private Submission replay(UUID student, CreateWorkOrderRequest req) {
        return db.query("""
            select w.*, r.round_no, h.next_content as initial_description
            from work_order w join repair_round r on r.order_no=w.order_no
            join repair_round first_round on first_round.order_no=w.order_no and first_round.round_no=1
            left join handling_record h on h.round_id=first_round.id and h.operation_type='CREATE'
            where w.reporter_id=? and w.submission_key=? order by r.round_no desc limit 1
            """, (rs, i) -> {
                var saved = db.queryForList("""
                    select storage_ref from attachment where order_no=? and purpose='FAULT_PHOTO' order by storage_ref
                    """, String.class, rs.getString("order_no"));
                if (!saved.equals(req.photoRefs() == null ? java.util.List.of() : req.photoRefs().stream().sorted().toList())
                        || !req.locationId().equals(rs.getObject("location_id"))
                        || !req.description().equals(rs.getString("initial_description"))
                        || !req.category().equals(rs.getString("category"))
                        || !Objects.equals(req.originalOrderNo(), rs.getString("original_order_no"))) {
                    throw RepairFailure.conflict("SUBMISSION_CONFLICT", "提交标识已用于不同内容");
                }
                var status = WorkOrderStatus.valueOf(rs.getString("status"));
                return new Submission(new WorkOrderChange(rs.getString("order_no"), rs.getInt("round_no"),
                    status, rs.getInt("version"), rs.getObject("updated_at", OffsetDateTime.class),
                    WorkOrderQueries.nextStep(status)), false);
            }, student, req.submissionKey()).stream().findFirst().orElse(null);
    }

    public WorkOrderChange record(RecordWorkOrderRequest req) {
        var actor = accounts.current();
        if (actor.role() != DORM_ADMIN || !req.isProxySource()) throw RepairFailure.forbidden();
        if (req.category() != null) options.checkCategory(req.category());
        if (db.queryForList("""
                select id from business_account where id=? and role='STUDENT' and enabled for share
                """, UUID.class, req.reporterId()).isEmpty()) {
            throw RepairFailure.invalid("reporterId", "请选择有效的报修学生");
        }
        return insert(req.reporterId(), actor.id(), req.locationId(), req.source(),
            req.category(), req.description(), null, null);
    }

    private WorkOrderChange insert(UUID reporter, UUID admin, UUID location, WorkOrderSource source,
                                   String category, String description, String key, String original) {
        var place = db.query("""
            select b.name,l.location_number,l.location_type from repair_location l
            join building b on b.id=l.building_id where l.id=? and l.enabled
            and (? or exists (select 1 from managed_building m where m.building_id=b.id and m.admin_id=?))
            for share of l,b
            """, (rs, i) -> new String[]{rs.getString(1), rs.getString(2), rs.getString(3)},
            location, admin == null, admin).stream().findFirst().orElseThrow(RepairFailure::missing);
        String no = "WO-" + UUID.randomUUID();
        var now = OffsetDateTime.now();
        var status = WorkOrderTransitions.initialStatus();
        int count = db.update("""
            insert into work_order(order_no,reporter_id,recorded_by,location_id,building_name_at_report,
                location_number_at_report,location_type_at_report,category,description,status,source,
                created_at,updated_at,submission_key,original_order_no)
            values (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) on conflict (reporter_id,submission_key) do nothing
            """, no, reporter, admin, location, place[0], place[1], place[2], category, description,
            status.name(), source.name(), now, now, key, original);
        if (count == 0) return null;
        UUID round = UUID.randomUUID();
        db.update("insert into repair_round(id,order_no,round_no) values (?,?,1)", round, no);
        db.update("""
            insert into handling_record(id,round_id,actor_id,operation_type,recorded_at,next_status,next_content)
            values (gen_random_uuid(),?,?,?,?,?,?)
            """, round, admin == null ? reporter : admin, admin == null ? "CREATE" : "RECORD",
            now, status.name(), description);
        return new WorkOrderChange(no, 1, status, 0, now, WorkOrderQueries.nextStep(status));
    }

    public WorkOrderChange intake(String no, int version) {
        var round = rounds.lock(accounts.current(), no, null, version);
        return rounds.save(round, ACCEPT_INTAKE, null, Audit.change(null, null),
            OffsetDateTime.now(), "等待派单或转交");
    }

    public WorkOrderChange request(String no, RequestSupplementRequest req) {
        var round = rounds.lock(accounts.current(), no, null, req.expectedVersion());
        var now = OffsetDateTime.now();
        var change = rounds.save(round, REQUEST_SUPPLEMENT, null, Audit.change(null, req.requestedInformation()),
            now, "请补充报修信息");
        db.update("""
            insert into notification_task(id,round_id,recipient_id,event_key,event_type,send_status,created_at)
            values (gen_random_uuid(),?,?,?,?,'PENDING',?)
            """, round.id(), round.reporter(), round.id() + ":SUPPLEMENT_REQUESTED:" + change.version(),
            NotificationEventType.SUPPLEMENT_REQUESTED.name(), now);
        return change;
    }

    public WorkOrderChange supplement(String no, SubmitSupplementRequest req) {
        var round = rounds.lock(accounts.current(), no, null, req.expectedVersion());
        round.next(SUPPLEMENT, null);
        String before = db.queryForObject("select description from work_order where order_no=?", String.class, no);
        db.update("update work_order set description=? where order_no=?", req.supplementalInformation(), no);
        return rounds.save(round, SUPPLEMENT, null, Audit.change(before, req.supplementalInformation()),
            OffsetDateTime.now(), "等待宿管受理");
    }

    public WorkOrderChange link(String no, LinkDuplicateRequest req) {
        var actor = accounts.current();
        if (actor.role() != DORM_ADMIN) throw RepairFailure.forbidden();
        String main = req.mainOrderNo();
        if (main.equals(no)) throw RepairFailure.invalid("mainOrderNo", "不可关联自身");
        var locked = db.queryForList("""
            select w.order_no from work_order w join repair_location l on l.id=w.location_id
            join managed_building m on m.building_id=l.building_id and m.admin_id=?
            where w.order_no in (?,?) order by w.order_no for update of w
            """, String.class, actor.id(), no, main);
        if (locked.size() != 2) throw RepairFailure.missing();
        var round = rounds.lock(actor, no, null, req.expectedVersion());
        // 宿管确认同一故障，服务端排除地点和已知类别不一致、链式关联及独立派发。
        String problem = db.queryForObject("""
            select case
                when a.location_type_at_report <> 'PUBLIC_AREA' or b.location_type_at_report <> 'PUBLIC_AREA'
                    then '仅公共区域报修可关联'
                when a.location_id <> b.location_id then '两单报修地点不同'
                when b.status in ('LINKED','CLOSED') then '主工单已关联或已关闭'
                when a.category <> b.category and a.category <> '其他' and b.category <> '其他'
                    then '两单故障类别不同'
                when exists (select 1 from work_order where main_order_no=a.order_no) then '候选单已有从单'
                when exists (select 1 from dispatch_record where round_id=?) then '本轮已独立派发'
            end
            from work_order a,work_order b where a.order_no=? and b.order_no=?
            """, String.class, round.id(), no, main);
        if (problem != null) throw RepairFailure.conflict("INVALID_STATE", problem);
        if (round.path() != null) throw RepairFailure.state();
        return rounds.save(round, LINK_DUPLICATE, null, Audit.change(null, main),
            OffsetDateTime.now(), "查看主工单进度", main);
    }
}
