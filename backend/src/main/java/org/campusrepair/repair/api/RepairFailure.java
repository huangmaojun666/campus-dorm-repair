package org.campusrepair.repair.api;

import org.springframework.http.HttpStatus;

public final class RepairFailure extends RuntimeException {
    final HttpStatus status;
    final String code;
    final String field;

    private RepairFailure(HttpStatus status, String code, String message, String field) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
    }

    public static RepairFailure forbidden() {
        return new RepairFailure(HttpStatus.FORBIDDEN, "FORBIDDEN", "当前账号无权执行此操作", null);
    }

    public static RepairFailure missing() {
        return new RepairFailure(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "记录不存在或不可见", null);
    }

    public static RepairFailure invalid(String field, String message) {
        return new RepairFailure(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message, field);
    }

    public static RepairFailure conflict(String code, String message) {
        return new RepairFailure(HttpStatus.CONFLICT, code, message, null);
    }

    public static RepairFailure state() {
        return conflict("INVALID_STATE", "当前状态或派发路径不允许此操作，请刷新工单");
    }
}
