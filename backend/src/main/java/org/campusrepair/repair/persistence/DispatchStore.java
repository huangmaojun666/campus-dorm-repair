package org.campusrepair.repair.persistence;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.campusrepair.repair.api.RepairDtos.VisitWindow;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.domain.DispatchPath;
import org.campusrepair.repair.persistence.RoundStore.Round;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DispatchStore {
    private final JdbcTemplate db;

    public DispatchStore(JdbcTemplate db) {
        this.db = db;
    }

    public record Arrangement(UUID workerId, String recipient, OffsetDateTime transferredAt,
                              String externalArrangement, VisitWindow visit) {}

    public Arrangement current(Round round) {
        return db.query("""
            select * from dispatch_record where round_id=? and is_current
            """, (rs, row) -> {
                var start = rs.getObject("visit_start", OffsetDateTime.class);
                return new Arrangement(rs.getObject("worker_id", UUID.class), rs.getString("external_recipient"),
                    rs.getObject("transferred_at", OffsetDateTime.class), rs.getString("external_arrangement"),
                    start == null ? null : new VisitWindow(start, rs.getObject("visit_end", OffsetDateTime.class),
                        rs.getString("attendance_requirement")));
            }, round.id()).stream().findFirst().orElseThrow(RepairFailure::state);
    }

    public void record(Round r, DispatchPath path, Arrangement a, String reason, boolean resetStart,
                       OffsetDateTime now) {
        if (r.path() == null) {
            db.update("update repair_round set dispatch_path=? where id=?", path.name(), r.id());
        } else {
            db.update("update dispatch_record set is_current=false where round_id=? and is_current", r.id());
            if (resetStart) {
                db.update("update repair_round set started_by=null,started_at=null where id=?", r.id());
            }
        }
        VisitWindow v = a.visit();
        db.update("""
            insert into dispatch_record(id,round_id,dispatch_path,handled_by,worker_id,recorded_at,is_current,
                external_recipient,transferred_at,external_arrangement,visit_start,visit_end,
                attendance_requirement,change_reason)
            values (?,?,?,?,?,?,true,?,?,?,?,?,?,?)
            """, UUID.randomUUID(), r.id(), path.name(), r.actor().id(), a.workerId(), now,
            a.recipient(), a.transferredAt(), a.externalArrangement(), v == null ? null : v.startAt(),
            v == null ? null : v.endAt(), v == null ? null : v.attendanceRequirement(), reason);
    }
}
