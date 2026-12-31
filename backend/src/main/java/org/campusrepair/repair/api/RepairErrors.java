package org.campusrepair.repair.api;

import java.util.List;
import org.campusrepair.common.api.CommonDtos.ApiError;
import org.campusrepair.common.api.CommonDtos.FieldError;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackages = {"org.campusrepair.attachment.api", "org.campusrepair.repair.api", "org.campusrepair.acceptance.api",
    "org.campusrepair.workorder.api", "org.campusrepair.location.api"})
public class RepairErrors {
    @ExceptionHandler(RepairFailure.class)
    public ResponseEntity<ApiError> handle(RepairFailure failure) {
        List<FieldError> fields = failure.field == null ? List.of()
            : List.of(new FieldError(failure.field, failure.getMessage()));
        return ResponseEntity.status(failure.status)
            .body(new ApiError(failure.code, failure.getMessage(), fields));
    }
}
