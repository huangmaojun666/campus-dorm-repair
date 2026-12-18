package org.campusrepair.repair.persistence;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.campusrepair.attachment.api.AttachmentDtos.AttachmentSummary;
import org.campusrepair.attachment.domain.AttachmentPurpose;
import org.campusrepair.attachment.domain.AttachmentVisibility;
import org.campusrepair.location.domain.LocationType;
import org.campusrepair.repair.api.RepairDtos.*;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts.Actor;
import org.campusrepair.repair.persistence.RoundStore.Round;
import org.campusrepair.workorder.api.WorkOrderDtos.LocationSnapshot;
import org.campusrepair.workorder.domain.WorkOrderStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RepairStore {
    private final JdbcTemplate db;

    public RepairStore(JdbcTemplate db) {
        this.db = db;
    }

    private static final String TASKS = """
         from dispatch_record d join repair_round r on d.round_id=r.id
         join work_order w on w.order_no=r.order_no
         where d.worker_id=? and d.is_current and d.dispatch_path='INTERNAL'
           and r.round_no=(select max(round_no) from repair_round where order_no=w.order_no)
           and (w.status='SCHEDULED' or (not ? and w.status='IN_REPAIR'))
        """;

    public RepairTaskPage tasks(UUID worker, int page, int size, boolean pendingOnly) {
        Long total = db.queryForObject("select count(*) " + TASKS, Long.class, worker, pendingOnly);
        List<RepairTaskItem> items = db.query("select w.*,r.round_no,d.visit_start,d.visit_end,d.attendance_requirement "
            + TASKS + " order by d.visit_start,w.order_no limit ? offset ?", (rs, row) ->
                new RepairTaskItem(rs.getString("order_no"), rs.getInt("round_no"), rs.getInt("version"),
                    WorkOrderStatus.valueOf(rs.getString("status")),
                    new LocationSnapshot(rs.getString("building_name_at_report"), rs.getString("location_number_at_report"),
                        LocationType.valueOf(rs.getString("location_type_at_report"))),
                    rs.getString("category"), rs.getString("description"),
                    new VisitWindow(rs.getObject("visit_start", OffsetDateTime.class),
                        rs.getObject("visit_end", OffsetDateTime.class), rs.getString("attendance_requirement"))),
            worker, pendingOnly, size, (long) (page - 1) * size);
        return new RepairTaskPage(items, page, size, total);
    }

    public void start(Round r, OffsetDateTime startedAt) {
        db.update("update repair_round set started_at=?,started_by=? where id=?",
            startedAt, r.actor().id(), r.id());
    }

    public void complete(Round r, String result, OffsetDateTime now) {
        db.update("""
            update repair_round set repair_result=?,completed_at=?,pending_acceptance_since=? where id=?
            """, result, now, now, r.id());
    }

    public RepairResultResponse result(Actor actor, String no, int number) {
        // 按主单身份或关联报修人的共享范围授权，不能凭轮次号绕过工单权限。
        String scope = switch (actor.role()) {
            case STUDENT -> """
                (w.reporter_id=? or exists (select 1 from work_order linked
                    where linked.main_order_no=w.order_no and linked.reporter_id=?))
                """;
            case DORM_ADMIN -> """
                exists (select 1 from managed_building m join repair_location l on m.building_id=l.building_id
                    where m.admin_id=? and l.id=w.location_id)
                """;
            case REPAIR_WORKER -> """
                exists (select 1 from repair_round current_round join dispatch_record d on d.round_id=current_round.id
                    where current_round.order_no=w.order_no and d.worker_id=? and d.is_current
                    and current_round.round_no=(select max(round_no) from repair_round where order_no=w.order_no))
                """;
        };
        record Result(UUID id, UUID reporter, String text, OffsetDateTime time) {}
        Object[] params = actor.role() == org.campusrepair.account.domain.AccountRole.STUDENT
            ? new Object[]{no, number, actor.id(), actor.id()} : new Object[]{no, number, actor.id()};
        Result result = db.query("""
            select r.id,w.reporter_id,r.repair_result,r.completed_at from work_order w
            join repair_round r on r.order_no=w.order_no
            where w.order_no=? and r.round_no=? and r.completed_at is not null and
            """ + scope, (rs, row) -> new Result(rs.getObject("id", UUID.class), rs.getObject("reporter_id", UUID.class),
                rs.getString("repair_result"), rs.getObject("completed_at", OffsetDateTime.class)), params)
            .stream().findFirst().orElseThrow(RepairFailure::missing);
        boolean privateAccess = actor.id().equals(result.reporter())
            || actor.role() == org.campusrepair.account.domain.AccountRole.DORM_ADMIN;
        var photos = db.query("""
            select id,visibility,media_type,byte_count from attachment where order_no=? and round_id=?
              and purpose='RESULT_PHOTO' and (visibility='SHARED' or ? or uploaded_by=?)
            order by id
            """, (rs, row) -> new AttachmentSummary(rs.getObject("id", UUID.class), AttachmentPurpose.RESULT_PHOTO,
                AttachmentVisibility.valueOf(rs.getString("visibility")), rs.getString("media_type"),
                rs.getLong("byte_count")), no, result.id(), privateAccess, actor.id());
        return new RepairResultResponse(no, number, result.text(), result.time(), photos);
    }
}
