package org.campusrepair.workorder.domain;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.repair.domain.DispatchPath;

import static org.campusrepair.account.domain.AccountRole.DORM_ADMIN;
import static org.campusrepair.account.domain.AccountRole.REPAIR_WORKER;
import static org.campusrepair.account.domain.AccountRole.STUDENT;
import static org.campusrepair.repair.domain.DispatchPath.EXTERNAL;
import static org.campusrepair.repair.domain.DispatchPath.INTERNAL;
import static org.campusrepair.workorder.domain.WorkOrderStatus.*;

public final class WorkOrderTransitions {

    public enum Action {
        ACCEPT_INTAKE, REQUEST_SUPPLEMENT, SUPPLEMENT, LINK_DUPLICATE,
        DISPATCH, TRANSFER, SCHEDULE_EXTERNAL, CLAIM, START_EXTERNAL,
        ADJUST_VISIT, REASSIGN, REPORT_PROGRESS, REPORT_OBSTRUCTION,
        COMPLETE, CONFIRM_FIXED, REPORT_NOT_FIXED, DEFER_ACCEPTANCE
    }

    private record Rule(Action action, WorkOrderStatus from, WorkOrderStatus to,
                        AccountRole actor, DispatchPath path) {

        boolean matches(Action action, WorkOrderStatus state, AccountRole actor, DispatchPath path) {
            return this.action == action && from == state && this.actor == actor
                && (this.path == null || this.path == path);
        }
    }

    private static final List<Rule> RULES = List.of(
        new Rule(Action.ACCEPT_INTAKE, PENDING_INTAKE, INTAKE_ACCEPTED, DORM_ADMIN, null),
        new Rule(Action.REQUEST_SUPPLEMENT, PENDING_INTAKE, PENDING_SUPPLEMENT, DORM_ADMIN, null),
        new Rule(Action.SUPPLEMENT, PENDING_SUPPLEMENT, PENDING_INTAKE, STUDENT, null),
        new Rule(Action.LINK_DUPLICATE, PENDING_INTAKE, LINKED, DORM_ADMIN, null),
        new Rule(Action.LINK_DUPLICATE, PENDING_SUPPLEMENT, LINKED, DORM_ADMIN, null),
        new Rule(Action.LINK_DUPLICATE, INTAKE_ACCEPTED, LINKED, DORM_ADMIN, null),
        new Rule(Action.LINK_DUPLICATE, PENDING_REWORK, LINKED, DORM_ADMIN, null),
        new Rule(Action.DISPATCH, INTAKE_ACCEPTED, SCHEDULED, DORM_ADMIN, INTERNAL),
        new Rule(Action.DISPATCH, PENDING_REWORK, SCHEDULED, DORM_ADMIN, INTERNAL),
        new Rule(Action.TRANSFER, INTAKE_ACCEPTED, TRANSFERRED, DORM_ADMIN, EXTERNAL),
        new Rule(Action.TRANSFER, PENDING_REWORK, TRANSFERRED, DORM_ADMIN, EXTERNAL),
        new Rule(Action.SCHEDULE_EXTERNAL, TRANSFERRED, SCHEDULED, DORM_ADMIN, EXTERNAL),
        new Rule(Action.CLAIM, SCHEDULED, IN_REPAIR, REPAIR_WORKER, INTERNAL),
        new Rule(Action.START_EXTERNAL, SCHEDULED, IN_REPAIR, DORM_ADMIN, EXTERNAL),
        new Rule(Action.ADJUST_VISIT, SCHEDULED, SCHEDULED, DORM_ADMIN, INTERNAL),
        new Rule(Action.ADJUST_VISIT, SCHEDULED, SCHEDULED, DORM_ADMIN, EXTERNAL),
        new Rule(Action.ADJUST_VISIT, IN_REPAIR, IN_REPAIR, DORM_ADMIN, INTERNAL),
        new Rule(Action.ADJUST_VISIT, IN_REPAIR, IN_REPAIR, DORM_ADMIN, EXTERNAL),
        new Rule(Action.REASSIGN, SCHEDULED, SCHEDULED, DORM_ADMIN, INTERNAL),
        new Rule(Action.REASSIGN, SCHEDULED, SCHEDULED, DORM_ADMIN, EXTERNAL),
        new Rule(Action.REASSIGN, IN_REPAIR, SCHEDULED, DORM_ADMIN, INTERNAL),
        new Rule(Action.REASSIGN, IN_REPAIR, SCHEDULED, DORM_ADMIN, EXTERNAL),
        new Rule(Action.REPORT_PROGRESS, IN_REPAIR, IN_REPAIR, REPAIR_WORKER, INTERNAL),
        new Rule(Action.REPORT_PROGRESS, IN_REPAIR, IN_REPAIR, DORM_ADMIN, EXTERNAL),
        new Rule(Action.REPORT_OBSTRUCTION, SCHEDULED, SCHEDULED, REPAIR_WORKER, INTERNAL),
        new Rule(Action.REPORT_OBSTRUCTION, SCHEDULED, SCHEDULED, DORM_ADMIN, EXTERNAL),
        new Rule(Action.REPORT_OBSTRUCTION, IN_REPAIR, IN_REPAIR, REPAIR_WORKER, INTERNAL),
        new Rule(Action.REPORT_OBSTRUCTION, IN_REPAIR, IN_REPAIR, DORM_ADMIN, EXTERNAL),
        new Rule(Action.COMPLETE, IN_REPAIR, PENDING_ACCEPTANCE, REPAIR_WORKER, INTERNAL),
        new Rule(Action.COMPLETE, IN_REPAIR, PENDING_ACCEPTANCE, DORM_ADMIN, EXTERNAL),
        new Rule(Action.CONFIRM_FIXED, PENDING_ACCEPTANCE, CLOSED, STUDENT, null),
        new Rule(Action.REPORT_NOT_FIXED, PENDING_ACCEPTANCE, PENDING_REWORK, STUDENT, null),
        new Rule(Action.DEFER_ACCEPTANCE, PENDING_ACCEPTANCE, PENDING_ACCEPTANCE, STUDENT, null)
    );

    private WorkOrderTransitions() {
    }

    public static WorkOrderStatus initialStatus() {
        return PENDING_INTAKE;
    }

    /**
     * Checks state, action, role and path. The caller checks ownership, active
     * assignment, current round, version and all operation-specific conditions.
     * For the initial dispatch or transfer, path is the requested path.
     */
    public static Optional<WorkOrderStatus> next(
        WorkOrderStatus state, Action action, AccountRole actor, DispatchPath path
    ) {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(actor, "actor");
        return RULES.stream()
            .filter(rule -> rule.matches(action, state, actor, path))
            .map(Rule::to)
            .findFirst();
    }
}
