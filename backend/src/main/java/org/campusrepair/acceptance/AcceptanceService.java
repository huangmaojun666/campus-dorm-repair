package org.campusrepair.acceptance;

import java.time.OffsetDateTime;
import java.util.Optional;
import org.campusrepair.acceptance.api.AcceptanceDtos.AcceptanceRequest;
import org.campusrepair.acceptance.api.AcceptanceDtos.CreateRatingRequest;
import org.campusrepair.acceptance.api.AcceptanceDtos.RatingResponse;
import org.campusrepair.acceptance.domain.AcceptanceOutcome;
import org.campusrepair.acceptance.persistence.AcceptanceStore;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.campusrepair.repair.persistence.RoundStore;
import org.campusrepair.repair.persistence.RoundStore.Audit;
import org.campusrepair.repair.persistence.RoundStore.Round;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderChange;
import org.campusrepair.workorder.domain.WorkOrderStatus;
import org.campusrepair.workorder.domain.WorkOrderTransitions.Action;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AcceptanceService {
    private final RepairAccounts accounts;
    private final RoundStore rounds;
    private final AcceptanceStore store;

    public AcceptanceService(RepairAccounts accounts, RoundStore rounds, AcceptanceStore store) {
        this.accounts = accounts;
        this.rounds = rounds;
        this.store = store;
    }

    private Round lockForReporter(String orderNo, Integer roundNo, int version) {
        var actor = accounts.current();
        if (actor.role() != AccountRole.STUDENT) {
            throw RepairFailure.forbidden();
        }
        // 学生范围只包括本人名下、未关联到其他主单的工单。
        return rounds.lock(actor, orderNo, roundNo, version);
    }

    public WorkOrderChange accept(String orderNo, int roundNo, AcceptanceRequest request) {
        Round round = lockForReporter(orderNo, roundNo, request.expectedVersion());
        boolean rework = request.outcome() == AcceptanceOutcome.NOT_FIXED;
        Action action = rework ? Action.REPORT_NOT_FIXED : Action.CONFIRM_FIXED;
        round.next(action, round.path());
        OffsetDateTime now = OffsetDateTime.now();
        store.recordDecision(round, request, now);
        if (rework) {
            store.createReworkRound(round);
        }
        // 验收结论和审计属于已完工的轮次。返修时响应中的轮次指向新建的空轮次。
        return rounds.save(round, action, round.path(), Audit.change(null, request.outcome().name()), now,
            rework ? "等待宿管重新安排维修" : "可提交维修评价");
    }

    public RatingResponse rate(String orderNo, CreateRatingRequest request) {
        Round round = lockForReporter(orderNo, null, request.expectedVersion());
        if (round.status() != WorkOrderStatus.CLOSED || !store.confirmedByReporter(round)) {
            throw RepairFailure.state();
        }
        return store.insertRating(round, request);
    }

    /** 工单详情可复用此查询。未评价或当前会话无权查看时不返回评分。 */
    @Transactional(readOnly = true)
    public Optional<RatingResponse> visibleRating(String orderNo) {
        return store.visibleRating(orderNo, accounts.current());
    }
}
