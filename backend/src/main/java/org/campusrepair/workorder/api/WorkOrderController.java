package org.campusrepair.workorder.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import org.campusrepair.common.api.NotImplementedException;
import org.campusrepair.workorder.api.WorkOrderDtos.CreateWorkOrderRequest;
import org.campusrepair.workorder.api.WorkOrderDtos.ExpectedVersionRequest;
import org.campusrepair.workorder.api.WorkOrderDtos.LinkDuplicateRequest;
import org.campusrepair.workorder.api.WorkOrderDtos.RecordWorkOrderRequest;
import org.campusrepair.workorder.api.WorkOrderDtos.RequestSupplementRequest;
import org.campusrepair.workorder.api.WorkOrderDtos.SubmitSupplementRequest;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderChange;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderDetail;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderPage;
import org.campusrepair.workorder.domain.WorkOrderStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class WorkOrderController {

    @PostMapping("/work-orders")
    @PreAuthorize("hasAnyRole('STUDENT')")
    public ResponseEntity<WorkOrderChange> createWorkOrder(@Valid @RequestBody CreateWorkOrderRequest request) {
        throw new NotImplementedException();
    }

    @PostMapping("/work-orders/on-behalf")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> recordWorkOrder(@Valid @RequestBody RecordWorkOrderRequest request) {
        throw new NotImplementedException();
    }

    @GetMapping("/work-orders")
    @PreAuthorize("hasAnyRole('STUDENT', 'DORM_ADMIN')")
    public ResponseEntity<WorkOrderPage> listWorkOrders(
        @RequestParam(name = "page", defaultValue = "1") @Min(1) Integer page,
        @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) Integer size,
        @RequestParam(name = "buildingId", required = false) UUID buildingId,
        @RequestParam(name = "status", required = false) WorkOrderStatus status,
        @RequestParam(name = "overdueOnly", defaultValue = "false") Boolean overdueOnly
    ) {
        throw new NotImplementedException();
    }

    @GetMapping("/work-orders/{orderNo}")
    public ResponseEntity<WorkOrderDetail> getWorkOrder(@PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo) {
        throw new NotImplementedException();
    }

    @PostMapping("/work-orders/{orderNo}/intake")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> acceptIntake(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @Valid @RequestBody ExpectedVersionRequest request
    ) {
        throw new NotImplementedException();
    }

    @PostMapping("/work-orders/{orderNo}/request-supplement")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> requestSupplement(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @Valid @RequestBody RequestSupplementRequest request
    ) {
        throw new NotImplementedException();
    }

    @PostMapping("/work-orders/{orderNo}/supplements")
    @PreAuthorize("hasAnyRole('STUDENT')")
    public ResponseEntity<WorkOrderChange> submitSupplement(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @Valid @RequestBody SubmitSupplementRequest request
    ) {
        throw new NotImplementedException();
    }

    @PostMapping("/work-orders/{orderNo}/duplicate-link")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> linkDuplicate(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @Valid @RequestBody LinkDuplicateRequest request
    ) {
        throw new NotImplementedException();
    }
}
