package org.campusrepair.workorder.domain;

public enum WorkOrderStatus {
    PENDING_INTAKE("待受理"),
    PENDING_SUPPLEMENT("待补充"),
    INTAKE_ACCEPTED("已受理"),
    TRANSFERRED("已转交"),
    SCHEDULED("已安排"),
    IN_REPAIR("维修中"),
    PENDING_ACCEPTANCE("待验收"),
    PENDING_REWORK("待返修"),
    CLOSED("已关闭"),
    LINKED("已关联");

    private final String label;

    WorkOrderStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
