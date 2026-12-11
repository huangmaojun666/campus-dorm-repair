package org.campusrepair.workorder.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.campusrepair.account.domain.AccountRole.DORM_ADMIN;
import static org.campusrepair.account.domain.AccountRole.REPAIR_WORKER;
import static org.campusrepair.account.domain.AccountRole.STUDENT;
import static org.campusrepair.repair.domain.DispatchPath.EXTERNAL;
import static org.campusrepair.repair.domain.DispatchPath.INTERNAL;
import static org.campusrepair.workorder.domain.WorkOrderStatus.*;
import static org.campusrepair.workorder.domain.WorkOrderTransitions.Action.*;
import static org.campusrepair.workorder.domain.WorkOrderTransitions.next;

class WorkOrderTransitionsTest {

    @Test
    void externalWorkRequiresTheExternalPathAndAdmin() {
        assertThat(next(SCHEDULED, START_EXTERNAL, DORM_ADMIN, EXTERNAL)).contains(IN_REPAIR);
        assertThat(next(SCHEDULED, START_EXTERNAL, DORM_ADMIN, INTERNAL)).isEmpty();
        assertThat(next(SCHEDULED, CLAIM, REPAIR_WORKER, EXTERNAL)).isEmpty();
        assertThat(next(IN_REPAIR, COMPLETE, DORM_ADMIN, EXTERNAL)).contains(PENDING_ACCEPTANCE);
        assertThat(next(IN_REPAIR, COMPLETE, REPAIR_WORKER, EXTERNAL)).isEmpty();
    }

    @Test
    void anObstructionOrVisitAdjustmentKeepsTheCurrentStatus() {
        assertThat(next(SCHEDULED, REPORT_OBSTRUCTION, REPAIR_WORKER, INTERNAL)).contains(SCHEDULED);
        assertThat(next(SCHEDULED, REPORT_OBSTRUCTION, DORM_ADMIN, EXTERNAL)).contains(SCHEDULED);
        assertThat(next(SCHEDULED, REPORT_PROGRESS, REPAIR_WORKER, INTERNAL)).isEmpty();
        assertThat(next(IN_REPAIR, ADJUST_VISIT, DORM_ADMIN, INTERNAL)).contains(IN_REPAIR);
        assertThat(next(IN_REPAIR, REASSIGN, DORM_ADMIN, INTERNAL)).contains(SCHEDULED);
    }

    @Test
    void onlyPendingAcceptanceCanCloseOrStartRework() {
        assertThat(next(PENDING_ACCEPTANCE, CONFIRM_FIXED, STUDENT, null)).contains(CLOSED);
        assertThat(next(PENDING_ACCEPTANCE, REPORT_NOT_FIXED, STUDENT, null)).contains(PENDING_REWORK);
        assertThat(next(PENDING_ACCEPTANCE, DEFER_ACCEPTANCE, STUDENT, null)).contains(PENDING_ACCEPTANCE);
        assertThat(next(CLOSED, REPORT_NOT_FIXED, STUDENT, null)).isEmpty();
        assertThat(next(LINKED, CONFIRM_FIXED, STUDENT, null)).isEmpty();
    }
}
