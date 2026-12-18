package org.campusrepair.repair;

import java.time.OffsetDateTime;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.common.api.NotImplementedException;
import org.campusrepair.notification.domain.NotificationEventType;
import org.campusrepair.repair.api.RepairDtos.*;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.campusrepair.repair.persistence.RepairStore;
import org.campusrepair.repair.persistence.RoundStore;
import org.campusrepair.repair.persistence.RoundStore.Audit;
import org.campusrepair.repair.persistence.RoundStore.Round;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderChange;
import org.campusrepair.workorder.domain.WorkOrderTransitions.Action;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static org.campusrepair.workorder.domain.WorkOrderTransitions.Action.*;

@Service
@Transactional
public class RepairService {
    private final RepairAccounts accounts;
    private final RoundStore rounds;
    private final RepairStore repairs;
    private final ObjectProvider<ResultPhotoBinder> photos;

    public RepairService(RepairAccounts accounts, RoundStore rounds, RepairStore repairs,
                         ObjectProvider<ResultPhotoBinder> photos) {
        this.accounts = accounts;
        this.rounds = rounds;
        this.repairs = repairs;
        this.photos = photos;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RepairTaskPage tasks(int page, int size, boolean pendingOnly) {
        var actor = accounts.current();
        if (actor.role() != AccountRole.REPAIR_WORKER) {
            throw RepairFailure.forbidden();
        }
        return repairs.tasks(actor.id(), page, size, pendingOnly);
    }

    private Round current(String no, int n, int version, Action action) {
        Round r = rounds.lock(accounts.current(), no, n, version);
        r.next(action, r.path());
        return r;
    }

    public WorkOrderChange claim(String no, int n, int version) {
        return start(current(no, n, version, CLAIM), CLAIM, OffsetDateTime.now());
    }

    public WorkOrderChange externalStart(String no, int n, StartExternalRequest request) {
        return start(current(no, n, request.expectedVersion(), START_EXTERNAL), START_EXTERNAL, request.startedAt());
    }

    private WorkOrderChange start(Round r, Action action, OffsetDateTime startedAt) {
        repairs.start(r, startedAt);
        return rounds.save(r, action, r.path(), Audit.change(null, startedAt.toString()),
            OffsetDateTime.now(), "登记维修进展或提交完工结果");
    }

    public WorkOrderChange progress(String no, int n, ProgressRequest request) {
        Round r = current(no, n, request.expectedVersion(), REPORT_PROGRESS);
        var audit = new Audit(null, null, request.publicProgress(), null, null, request.internalNotes());
        return rounds.save(r, REPORT_PROGRESS, r.path(), audit, OffsetDateTime.now(), "继续维修");
    }

    public WorkOrderChange obstruct(String no, int n, ObstructionRequest request) {
        Round r = current(no, n, request.expectedVersion(), REPORT_OBSTRUCTION);
        var audit = new Audit(null, null, null, request.reason(), request.nextStep(), null);
        return rounds.save(r, REPORT_OBSTRUCTION, r.path(), audit, OffsetDateTime.now(), request.nextStep());
    }

    public WorkOrderChange complete(String no, int n, CompletionRequest request) {
        Round r = current(no, n, request.expectedVersion(), COMPLETE);
        if (request.photoRefs() != null && !request.photoRefs().isEmpty()) {
            ResultPhotoBinder binder = photos.getIfAvailable();
            if (binder == null) {
                throw new NotImplementedException();
            }
            binder.bind(no, r.id(), r.actor().id(), request.photoRefs());
        }
        OffsetDateTime now = OffsetDateTime.now();
        repairs.complete(r, request.repairResult(), now);
        rounds.enqueue(r, NotificationEventType.ACCEPTANCE_REQUESTED, now);
        return rounds.save(r, COMPLETE, r.path(), Audit.change(null, request.repairResult()), now, "请报修人验收");
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RepairResultResponse result(String no, int n) {
        return repairs.result(accounts.current(), no, n);
    }
}
