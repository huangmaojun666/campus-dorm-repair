package org.campusrepair.workorder.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.campusrepair.acceptance.api.AcceptanceDtos.RatingResponse;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.attachment.api.AttachmentDtos.AttachmentSummary;
import org.campusrepair.attachment.domain.AttachmentPurpose;
import org.campusrepair.attachment.domain.AttachmentVisibility;
import org.campusrepair.location.domain.LocationType;
import org.campusrepair.repair.api.RepairDtos.VisitWindow;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.domain.DispatchPath;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.campusrepair.workorder.api.WorkOrderDtos.*;
import org.campusrepair.workorder.domain.WorkOrderSource;
import org.campusrepair.workorder.domain.WorkOrderStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static org.campusrepair.account.domain.AccountRole.*;
import static org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderView.*;
import static org.campusrepair.workorder.domain.WorkOrderStatus.*;

@Repository
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class WorkOrderQueries {
    private final JdbcTemplate db;
    private final RepairAccounts accounts;
    private final int hours;

    public WorkOrderQueries(JdbcTemplate db, RepairAccounts accounts,
                            @Value("${repair.acceptance-overdue-hours:48}") int hours) {
        this.db = db;
        this.accounts = accounts;
        this.hours = hours;
    }

    private static final String FROM = """
        from work_order w join repair_location l on l.id=w.location_id
        left join work_order m on m.order_no=w.main_order_no
        join lateral (select * from repair_round where order_no=coalesce(m.order_no,w.order_no)
                      order by round_no desc limit 1) r on true
        left join dispatch_record d on d.round_id=r.id and d.is_current
        where
        """;
    private static final String OVERDUE = """
        (w.status='PENDING_ACCEPTANCE' and r.pending_acceptance_since is not null
         and r.pending_acceptance_since <= now() - ? * interval '1 hour')
        """;

    private static String scope(AccountRole role) {
        return switch (role) {
            case STUDENT -> "w.reporter_id=?";
            case DORM_ADMIN -> "exists (select 1 from managed_building where building_id=l.building_id and admin_id=?)";
            case REPAIR_WORKER -> "w.main_order_no is null and d.worker_id=?";
        };
    }

    public WorkOrderPage list(int page, int size, UUID building, WorkOrderStatus status, boolean overdue) {
        var actor = accounts.current();
        if (actor.role() == REPAIR_WORKER) throw RepairFailure.forbidden();
        if (actor.role() == DORM_ADMIN && building != null && db.queryForList(
                "select building_id from managed_building where admin_id=? and building_id=?",
                UUID.class, actor.id(), building).isEmpty()) throw RepairFailure.forbidden();
        var args = new ArrayList<Object>();
        args.add(actor.id());
        String filter = FROM + scope(actor.role());
        if (building != null) {
            filter += " and l.building_id=?";
            args.add(building);
        }
        if (status != null) {
            filter += " and w.status=?";
            args.add(status.name());
        }
        if (overdue) {
            filter += " and " + OVERDUE;
            args.add(hours);
        }
        long total = db.queryForObject("select count(*) " + filter, Long.class, args.toArray());
        args.addFirst(hours);
        args.add(size);
        args.add((long) (page - 1) * size);
        var items = db.query("select w.*,m.status as shared,greatest(w.updated_at,m.updated_at) as last_update," + OVERDUE + " as overdue " + filter
            + " order by last_update desc,w.order_no limit ? offset ?", (rs, i) ->
                new WorkOrderListItem(rs.getString("order_no"), status(rs,"status"),
                    time(rs,"last_update"), location(rs), rs.getBoolean("overdue"), status(rs,"shared")),
            args.toArray());
        return new WorkOrderPage(items, page, size, total);
    }

    public WorkOrderDetail detail(String no) {
        var actor = accounts.current();
        return db.query("""
            select w.*,m.status as shared,greatest(w.updated_at,m.updated_at) as last_update,r.round_no,r.dispatch_path,d.visit_start,d.visit_end,
                   d.attendance_requirement,
            """ + OVERDUE + " as overdue " + FROM + scope(actor.role()) + " and w.order_no=?",
            (rs, i) -> view(rs, actor), hours, actor.id(), no)
            .stream().findFirst().orElseThrow(RepairFailure::missing);
    }

    private WorkOrderDetail view(ResultSet rs, RepairAccounts.Actor actor) throws SQLException {
        var role = actor.role();
        String no = rs.getString("order_no");
        String main = rs.getString("main_order_no");
        var visibility = switch (role) {
            case STUDENT -> main == null ? REPORTER : SHARED;
            case DORM_ADMIN -> ADMIN;
            case REPAIR_WORKER -> WORKER;
        };
        boolean admin = visibility == ADMIN;
        boolean owner = admin || visibility == REPORTER;
        boolean shared = visibility == SHARED;
        var ownStatus = status(rs, "status");
        var sharedStatus = status(rs, "shared");
        var current = main == null ? ownStatus : sharedStatus;
        String pathName = rs.getString("dispatch_path");
        var path = pathName == null ? null : DispatchPath.valueOf(pathName);
        var visit = time(rs, "visit_start") == null ? null : new VisitWindow(time(rs, "visit_start"),
            time(rs, "visit_end"), rs.getString("attendance_requirement"));
        String request = null;
        if (owner && ownStatus == PENDING_SUPPLEMENT) {
            request = db.queryForList("""
                select h.next_content from handling_record h join repair_round r on r.id=h.round_id
                where r.order_no=? and h.operation_type='REQUEST_SUPPLEMENT' order by h.recorded_at desc limit 1
                """, String.class, no).stream().findFirst().orElse(null);
        }
        String progressNo = shared ? main : no;
        return new WorkOrderDetail(no, ownStatus, time(rs,"last_update"), time(rs,"created_at"),
            location(rs), visibility, rs.getInt("round_no"), shared ? null : rs.getInt("version"),
            admin ? rs.getObject("reporter_id", UUID.class) : null,
            admin ? rs.getObject("recorded_by", UUID.class) : null,
            owner ? WorkOrderSource.valueOf(rs.getString("source")) : null,
            rs.getString("category"), rs.getString("description"), request,
            owner ? rs.getString("original_order_no") : null, main, sharedStatus,
            responsible(current, path), path, path == DispatchPath.EXTERNAL, nextStep(current), visit,
            rs.getBoolean("overdue"), visibility == REPORTER && ownStatus == PENDING_ACCEPTANCE,
            timeline(progressNo, visibility), attachments(progressNo, owner, actor.id()), owner ? rating(no) : null);
    }

    private List<TimelineEntry> timeline(String no, WorkOrderView visibility) {
        boolean admin = visibility == ADMIN;
        return db.query("""
            select r.round_no,r.repair_result,h.* from repair_round r join handling_record h on h.round_id=r.id
            where r.order_no=? order by r.round_no,h.recorded_at,h.id
            """, (rs, i) -> new TimelineEntry(rs.getInt("round_no"), time(rs,"recorded_at"),
            rs.getString("operation_type"), admin ? rs.getObject("actor_id", UUID.class) : null,
            status(rs,"previous_status"), status(rs,"next_status"), rs.getString("public_progress"),
            rs.getString("next_step"), admin ? rs.getString("obstruction_reason") : null,
            admin ? rs.getString("previous_content") : null, admin ? rs.getString("next_content") : null,
            admin ? rs.getString("internal_notes") : null,
            "COMPLETE".equals(rs.getString("operation_type")) ? rs.getString("repair_result") : null), no);
    }

    private List<AttachmentSummary> attachments(String no, boolean owner, UUID actor) {
        return db.query("""
            select id,purpose,visibility,media_type,byte_count from attachment
            where order_no=? and (? or visibility='SHARED' or uploaded_by=?) order by id
            """, (rs, i) -> new AttachmentSummary(rs.getObject("id", UUID.class),
            AttachmentPurpose.valueOf(rs.getString("purpose")), AttachmentVisibility.valueOf(rs.getString("visibility")),
            rs.getString("media_type"), rs.getLong("byte_count")), no, owner, actor);
    }

    private RatingResponse rating(String no) {
        return db.query("select * from rating where order_no=?", (rs, i) ->
            new RatingResponse(no, rs.getInt("score"), rs.getString("comment"), time(rs,"submitted_at")),
            no).stream().findFirst().orElse(null);
    }

    private static LocationSnapshot location(ResultSet rs) throws SQLException {
        return new LocationSnapshot(rs.getString("building_name_at_report"), rs.getString("location_number_at_report"),
            LocationType.valueOf(rs.getString("location_type_at_report")));
    }

    private static OffsetDateTime time(ResultSet rs, String field) throws SQLException {
        return rs.getObject(field, OffsetDateTime.class);
    }

    private static WorkOrderStatus status(ResultSet rs, String field) throws SQLException {
        String value = rs.getString(field);
        return value == null ? null : WorkOrderStatus.valueOf(value);
    }

    private static AccountRole responsible(WorkOrderStatus status, DispatchPath path) {
        return switch (status) {
            case PENDING_ACCEPTANCE, PENDING_SUPPLEMENT -> STUDENT;
            case SCHEDULED, IN_REPAIR -> path == DispatchPath.INTERNAL ? REPAIR_WORKER : DORM_ADMIN;
            case CLOSED, LINKED -> null;
            default -> DORM_ADMIN;
        };
    }

    static String nextStep(WorkOrderStatus status) {
        return switch (status) {
            case PENDING_INTAKE -> "等待宿管受理";
            case PENDING_SUPPLEMENT -> "等待报修人补充信息";
            case INTAKE_ACCEPTED, PENDING_REWORK -> "等待派单或转交";
            case TRANSFERRED -> "待安排";
            case SCHEDULED -> "等待上门维修";
            case IN_REPAIR -> "等待维修完成";
            case PENDING_ACCEPTANCE -> "等待报修人验收";
            case CLOSED -> "已关闭";
            case LINKED -> "查看主工单进度";
        };
    }
}
