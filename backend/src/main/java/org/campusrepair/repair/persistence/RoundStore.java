package org.campusrepair.repair.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.campusrepair.notification.domain.NotificationEventType;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.domain.DispatchPath;
import org.campusrepair.repair.persistence.RepairAccounts.Actor;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderChange;
import org.campusrepair.workorder.domain.WorkOrderStatus;
import org.campusrepair.workorder.domain.WorkOrderTransitions;
import org.campusrepair.workorder.domain.WorkOrderTransitions.Action;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class RoundStore {
    private final JdbcTemplate db;

    public RoundStore(JdbcTemplate db) {
        this.db = db;
    }

    public record Round(String orderNo, UUID reporter, WorkOrderStatus status, int version,
                        UUID id, int number, DispatchPath path, UUID worker, Actor actor) {
        public WorkOrderStatus next(Action action, DispatchPath requested) {
            return WorkOrderTransitions.next(status, action, actor.role(), requested)
                .orElseThrow(RepairFailure::state);
        }
    }

    // 先锁工单，再读最新轮次和有效指派，避免等待锁时取到上一轮的快照。
    public Round lock(Actor actor, String orderNo, Integer roundNo, int version) {
        String scope = switch (actor.role()) {
            case DORM_ADMIN -> """
                exists (select 1 from repair_location l join managed_building m on m.building_id=l.building_id
                        where l.id=w.location_id and m.admin_id=?)
                """;
            case STUDENT -> "w.reporter_id=? and w.main_order_no is null";
            case REPAIR_WORKER -> """
                exists (select 1 from repair_round r join dispatch_record d on d.round_id=r.id
                        where r.order_no=w.order_no and d.is_current and d.worker_id=?
                        and r.round_no=(select max(round_no) from repair_round where order_no=w.order_no))
                """;
        };
        if (db.queryForList("select w.order_no from work_order w where w.order_no=? and " + scope
                + " for update of w", String.class, orderNo, actor.id()).isEmpty()) {
            throw RepairFailure.missing();
        }
        Round round = db.query("""
            select w.reporter_id,w.status,w.version,r.id,r.round_no,r.dispatch_path,d.worker_id
            from work_order w join repair_round r on w.order_no=r.order_no
            left join dispatch_record d on d.round_id=r.id and d.is_current
            where w.order_no=? order by r.round_no desc limit 1
            """, (rs, row) -> {
                String path = rs.getString("dispatch_path");
                return new Round(orderNo, rs.getObject("reporter_id", UUID.class),
                    WorkOrderStatus.valueOf(rs.getString("status")), rs.getInt("version"),
                    rs.getObject("id", UUID.class), rs.getInt("round_no"),
                    path == null ? null : DispatchPath.valueOf(path), rs.getObject("worker_id", UUID.class), actor);
            }, orderNo).stream().findFirst().orElseThrow(RepairFailure::missing);
        if (actor.role() == org.campusrepair.account.domain.AccountRole.REPAIR_WORKER
                && !actor.id().equals(round.worker())) {
            throw RepairFailure.missing();
        }
        if (roundNo != null && round.number() != roundNo) {
            throw RepairFailure.conflict("ROUND_CONFLICT", "当前维修轮次已变化，请刷新");
        }
        if (round.version() != version) {
            throw RepairFailure.conflict("VERSION_CONFLICT", "工单已更新，请刷新后重试");
        }
        return round;
    }

    public record Audit(String previous, String current, String progress, String obstruction,
                        String nextStep, String internalNotes) {
        public static Audit change(String previous, String current) {
            return new Audit(previous, current, null, null, null, null);
        }
    }

    // T07 的状态表是转换依据。状态、处理记录与业务写入共用调用者的事务。
    public WorkOrderChange save(Round r, Action action, DispatchPath path, Audit audit,
                                OffsetDateTime now, String nextStep) {
        return save(r, action, path, audit, now, nextStep, null);
    }

    // LINKED 与主单引用受同一个数据库约束，必须一次更新。
    public WorkOrderChange save(Round r, Action action, DispatchPath path, Audit audit,
                                OffsetDateTime now, String nextStep, String mainOrderNo) {
        if ((action == Action.LINK_DUPLICATE) != (mainOrderNo != null)) throw RepairFailure.state();
        var status = r.next(action, path);
        int updated = db.update("""
            update work_order set status=?,main_order_no=?,version=version+1,updated_at=? where order_no=? and version=?
            """, status.name(), mainOrderNo, now, r.orderNo(), r.version());
        if (updated != 1) {
            throw RepairFailure.conflict("VERSION_CONFLICT", "工单已更新，请刷新后重试");
        }
        db.update("""
            insert into handling_record(id,round_id,actor_id,operation_type,recorded_at,previous_status,
                next_status,previous_content,next_content,public_progress,obstruction_reason,next_step,internal_notes)
            values (?,?,?,?,?,?,?,?,?,?,?,?,?)
            """, UUID.randomUUID(), r.id(), r.actor().id(), action.name(), now, r.status().name(),
            status.name(), audit.previous(), audit.current(), audit.progress(), audit.obstruction(),
            audit.nextStep(), audit.internalNotes());
        int current = action == Action.REPORT_NOT_FIXED ? r.number() + 1 : r.number();
        return new WorkOrderChange(r.orderNo(), current, status, r.version() + 1, now, nextStep);
    }

    // T35 只消费已提交的任务。按轮次、事件及操作版本去重，同一学生只接收一次。
    public void enqueue(Round r, NotificationEventType event, OffsetDateTime now) {
        String key = r.id() + ":" + event + ":" + (r.version() + 1);
        db.update("""
            insert into notification_task(id,round_id,recipient_id,event_key,event_type,send_status,created_at)
            select gen_random_uuid(),?,recipient,?,?,'PENDING',? from (
                select reporter_id as recipient from work_order where order_no=? or main_order_no=?
                group by reporter_id
            ) recipients on conflict (event_key,recipient_id) do nothing
            """, r.id(), key, event.name(), now, r.orderNo(), r.orderNo());
    }
}
