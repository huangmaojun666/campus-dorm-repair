package org.campusrepair.acceptance.persistence;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.campusrepair.acceptance.api.AcceptanceDtos.AcceptanceRequest;
import org.campusrepair.acceptance.api.AcceptanceDtos.CreateRatingRequest;
import org.campusrepair.acceptance.api.AcceptanceDtos.RatingResponse;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts.Actor;
import org.campusrepair.repair.persistence.RoundStore.Round;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class AcceptanceStore {
    private final JdbcTemplate db;

    public AcceptanceStore(JdbcTemplate db) {
        this.db = db;
    }

    public void recordDecision(Round round, AcceptanceRequest request, OffsetDateTime now) {
        int inserted = db.update("""
            insert into acceptance_record(id, round_id, student_id, outcome, reason, accepted_at)
            values (?, ?, ?, ?, ?, ?) on conflict (round_id) do nothing
            """, UUID.randomUUID(), round.id(), round.actor().id(), request.outcome().name(), request.reason(), now);
        if (inserted == 0) {
            throw RepairFailure.conflict("ROUND_CONFLICT", "本轮已有验收结果，请刷新工单");
        }
    }

    public void createReworkRound(Round previous) {
        db.update("insert into repair_round(id, order_no, round_no) values (?, ?, ?)",
            UUID.randomUUID(), previous.orderNo(), previous.number() + 1);
    }

    public boolean confirmedByReporter(Round round) {
        return Boolean.TRUE.equals(db.queryForObject("""
            select exists (select 1 from acceptance_record
                where round_id = ? and student_id = ? and outcome = 'FIXED')
            """, Boolean.class, round.id(), round.reporter()));
    }

    public RatingResponse insertRating(Round round, CreateRatingRequest request) {
        return db.query("""
            insert into rating(order_no, student_id, score, comment, submitted_at)
            values (?, ?, ?, ?, clock_timestamp()) on conflict (order_no) do nothing
            returning order_no, score, comment, submitted_at
            """, (rs, row) -> new RatingResponse(rs.getString("order_no"), rs.getInt("score"),
                rs.getString("comment"), rs.getObject("submitted_at", OffsetDateTime.class)),
            round.orderNo(), round.actor().id(), request.score(), request.comment())
            .stream().findFirst().orElseThrow(() ->
                RepairFailure.conflict("ALREADY_RATED", "该工单已评价，请刷新查看原评价"));
    }

    public Optional<RatingResponse> visibleRating(String orderNo, Actor actor) {
        if (actor.role() != AccountRole.STUDENT && actor.role() != AccountRole.DORM_ADMIN) {
            return Optional.empty();
        }
        boolean ownerView = actor.role() == AccountRole.STUDENT;
        String scope = ownerView ? "w.reporter_id = ?" : """
            exists (select 1 from repair_location l join managed_building m on m.building_id = l.building_id
                    where l.id = w.location_id and m.admin_id = ?)
            """;
        return db.query("""
            select t.order_no, t.score, t.submitted_at, case when ? then t.comment end as comment
            from rating t join work_order w on w.order_no = t.order_no and w.reporter_id = t.student_id
            where t.order_no = ? and w.main_order_no is null and w.status = 'CLOSED' and
            """ + scope, (rs, row) -> new RatingResponse(rs.getString("order_no"), rs.getInt("score"),
                rs.getString("comment"), rs.getObject("submitted_at", OffsetDateTime.class)),
            ownerView, orderNo, actor.id()).stream().findFirst();
    }
}
