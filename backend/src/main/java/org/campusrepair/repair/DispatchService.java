package org.campusrepair.repair;

import java.time.OffsetDateTime;
import java.util.Objects;
import org.campusrepair.notification.domain.NotificationEventType;
import org.campusrepair.repair.api.RepairDtos.*;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.repair.domain.DispatchPath;
import org.campusrepair.repair.persistence.DispatchStore;
import org.campusrepair.repair.persistence.DispatchStore.Arrangement;
import org.campusrepair.repair.persistence.RepairAccounts;
import org.campusrepair.repair.persistence.RoundStore;
import org.campusrepair.repair.persistence.RoundStore.Audit;
import org.campusrepair.repair.persistence.RoundStore.Round;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderChange;
import org.campusrepair.workorder.domain.WorkOrderTransitions.Action;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static org.campusrepair.repair.domain.DispatchPath.*;
import static org.campusrepair.workorder.domain.WorkOrderTransitions.Action.*;

@Service
@Transactional
public class DispatchService {
    private final RepairAccounts accounts;
    private final RoundStore rounds;
    private final DispatchStore dispatches;

    public DispatchService(RepairAccounts accounts, RoundStore rounds, DispatchStore dispatches) {
        this.accounts = accounts;
        this.rounds = rounds;
        this.dispatches = dispatches;
    }

    public WorkOrderChange dispatch(String no, int n, DispatchRequest request) {
        Round r = rounds.lock(accounts.current(), no, n, request.expectedVersion());
        accounts.requireWorker(request.workerId());
        return record(r, DISPATCH, INTERNAL, null,
            new Arrangement(request.workerId(), null, null, null, request.visit()), null);
    }

    public WorkOrderChange transfer(String no, int n, ExternalTransferRequest request) {
        Round r = rounds.lock(accounts.current(), no, n, request.expectedVersion());
        return record(r, TRANSFER, EXTERNAL, null,
            new Arrangement(null, request.externalRecipient(), request.transferredAt(), null, null), null);
    }

    public WorkOrderChange schedule(String no, int n, ExternalScheduleRequest request) {
        Round r = rounds.lock(accounts.current(), no, n, request.expectedVersion());
        Arrangement old = dispatches.current(r);
        return record(r, SCHEDULE_EXTERNAL, EXTERNAL, old, new Arrangement(null, old.recipient(),
            old.transferredAt(), request.externalArrangement(), request.visit()), null);
    }

    public WorkOrderChange adjust(String no, int n, AdjustVisitRequest request) {
        Round r = rounds.lock(accounts.current(), no, n, request.expectedVersion());
        Arrangement old = dispatches.current(r);
        return record(r, ADJUST_VISIT, r.path(), old, new Arrangement(old.workerId(), old.recipient(),
            old.transferredAt(), old.externalArrangement(), request.visit()), request.reason());
    }

    public WorkOrderChange reassign(String no, int n, ReassignmentRequest request) {
        Round r = rounds.lock(accounts.current(), no, n, request.expectedVersion());
        if (request.path() != r.path()) {
            throw RepairFailure.state();
        }
        Arrangement old = dispatches.current(r);
        if (r.path() == INTERNAL) {
            accounts.requireWorker(request.workerId());
            if (request.workerId().equals(old.workerId())) {
                throw RepairFailure.invalid("workerId", "改派须选择其他维修人员");
            }
        } else if (Objects.equals(old.externalArrangement(), request.externalArrangement())) {
            throw RepairFailure.invalid("externalArrangement", "改派须填写新的人员安排");
        }
        return record(r, REASSIGN, r.path(), old, new Arrangement(request.workerId(), old.recipient(),
            old.transferredAt(), request.externalArrangement(), request.visit() == null ? old.visit() : request.visit()),
            request.reason());
    }

    private WorkOrderChange record(Round r, Action action, DispatchPath path, Arrangement old,
                                   Arrangement next, String reason) {
        if (old == null ? r.path() != null : r.path() != path) {
            throw RepairFailure.state();
        }
        var status = r.next(action, path);
        OffsetDateTime now = OffsetDateTime.now();
        dispatches.record(r, path, next, reason, action == REASSIGN, now);
        if (next.visit() != null && (old == null || old.visit() == null)) {
            rounds.enqueue(r, NotificationEventType.VISIT_SCHEDULED, now);
        } else if (old != null && !Objects.equals(old.visit(), next.visit())) {
            rounds.enqueue(r, NotificationEventType.VISIT_CHANGED, now);
        }
        String step = switch (status) {
            case TRANSFERRED -> "等待外部上门安排";
            case IN_REPAIR -> "继续维修";
            default -> path == INTERNAL ? "等待维修人员接单" : "等待外部开工";
        };
        Audit audit = new Audit(old == null ? null : old.toString(), next.toString(), null, null, null, reason);
        return rounds.save(r, action, path, audit, now, step);
    }
}
