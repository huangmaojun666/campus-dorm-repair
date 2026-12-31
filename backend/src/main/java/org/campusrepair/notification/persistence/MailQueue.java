package org.campusrepair.notification.persistence;

import java.util.UUID;
import org.campusrepair.notification.domain.NotificationEventType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class MailQueue {
    public record Task(UUID id, String order, NotificationEventType event, String email) {}
    private final JdbcTemplate db;

    public MailQueue(JdbcTemplate db) {
        this.db = db;
    }

    public Task claim() {
        return db.query("""
            select t.id,r.order_no,t.event_type,a.email from notification_task t
            join repair_round r on r.id=t.round_id join business_account a on a.id=t.recipient_id
            where t.send_status<>'ACKNOWLEDGED' and t.next_attempt_at<=now()
            order by t.next_attempt_at limit 1 for update of t skip locked
            """, (rs, i) -> new Task(rs.getObject(1, UUID.class), rs.getString(2),
                NotificationEventType.valueOf(rs.getString(3)), rs.getString(4)))
            .stream().findFirst().orElse(null);
    }

    public void finish(UUID id, String error) {
        if (error == null) {
            db.update("""
                update notification_task set send_status='ACKNOWLEDGED',acknowledged_at=clock_timestamp(),
                    attempts=attempts+1,failure_reason=null where id=?
                """, id);
        } else {
            db.update("""
                update notification_task set send_status='FAILED',failure_reason=?,attempts=attempts+1,
                    next_attempt_at=clock_timestamp()+interval '10 seconds' * power(2,least(attempts,8))
                where id=?
                """, error, id);
        }
    }
}
