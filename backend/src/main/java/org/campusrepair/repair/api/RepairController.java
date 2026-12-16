package org.campusrepair.repair.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.campusrepair.repair.RepairService;
import org.campusrepair.repair.DispatchService;
import org.campusrepair.repair.api.RepairDtos.AdjustVisitRequest;
import org.campusrepair.repair.api.RepairDtos.CompletionRequest;
import org.campusrepair.repair.api.RepairDtos.DispatchRequest;
import org.campusrepair.repair.api.RepairDtos.ExternalScheduleRequest;
import org.campusrepair.repair.api.RepairDtos.ExternalTransferRequest;
import org.campusrepair.repair.api.RepairDtos.ObstructionRequest;
import org.campusrepair.repair.api.RepairDtos.ProgressRequest;
import org.campusrepair.repair.api.RepairDtos.ReassignmentRequest;
import org.campusrepair.repair.api.RepairDtos.RepairResultResponse;
import org.campusrepair.repair.api.RepairDtos.RepairTaskPage;
import org.campusrepair.repair.api.RepairDtos.StartExternalRequest;
import org.campusrepair.workorder.api.WorkOrderDtos.ExpectedVersionRequest;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderChange;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class RepairController {
    private final DispatchService dispatches;

    private final RepairService repairs;

    public RepairController(DispatchService dispatches, RepairService repairs) {
        this.dispatches = dispatches;
        this.repairs = repairs;
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/dispatch")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> dispatchOrder(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody DispatchRequest request
    ) {
        return ResponseEntity.status(201).body(dispatches.dispatch(orderNo, roundNo, request));
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/external-transfer")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> transferExternally(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody ExternalTransferRequest request
    ) {
        return ResponseEntity.status(201).body(dispatches.transfer(orderNo, roundNo, request));
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/external-schedule")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> scheduleExternalVisit(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody ExternalScheduleRequest request
    ) {
        return ResponseEntity.status(201).body(dispatches.schedule(orderNo, roundNo, request));
    }

    @PatchMapping("/work-orders/{orderNo}/rounds/{roundNo}/appointment")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> adjustVisit(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody AdjustVisitRequest request
    ) {
        return ResponseEntity.ok(dispatches.adjust(orderNo, roundNo, request));
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/reassignment")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> reassignRepair(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody ReassignmentRequest request
    ) {
        return ResponseEntity.status(201).body(dispatches.reassign(orderNo, roundNo, request));
    }

    @GetMapping("/my/tasks")
    @PreAuthorize("hasAnyRole('REPAIR_WORKER')")
    public ResponseEntity<RepairTaskPage> listMyTasks(
        @RequestParam(name = "page", defaultValue = "1") @Min(1) Integer page,
        @RequestParam(name = "size", defaultValue = "20") @Min(1) @Max(100) Integer size,
        @RequestParam(name = "pendingOnly", defaultValue = "true") Boolean pendingOnly
    ) {
        return ResponseEntity.ok(repairs.tasks(page, size, pendingOnly));
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/claim")
    @PreAuthorize("hasAnyRole('REPAIR_WORKER')")
    public ResponseEntity<WorkOrderChange> claimTask(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody ExpectedVersionRequest request
    ) {
        return ResponseEntity.ok(repairs.claim(orderNo, roundNo, request.expectedVersion()));
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/external-start")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> recordExternalStart(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody StartExternalRequest request
    ) {
        return ResponseEntity.ok(repairs.externalStart(orderNo, roundNo, request));
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/progress")
    @PreAuthorize("hasAnyRole('REPAIR_WORKER', 'DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> recordProgress(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody ProgressRequest request
    ) {
        return ResponseEntity.status(201).body(repairs.progress(orderNo, roundNo, request));
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/obstructions")
    @PreAuthorize("hasAnyRole('REPAIR_WORKER', 'DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> recordObstruction(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody ObstructionRequest request
    ) {
        return ResponseEntity.status(201).body(repairs.obstruct(orderNo, roundNo, request));
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/completion")
    @PreAuthorize("hasAnyRole('REPAIR_WORKER', 'DORM_ADMIN')")
    public ResponseEntity<WorkOrderChange> completeRepair(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody CompletionRequest request
    ) {
        return ResponseEntity.status(201).body(repairs.complete(orderNo, roundNo, request));
    }

    @GetMapping("/work-orders/{orderNo}/rounds/{roundNo}/result")
    public ResponseEntity<RepairResultResponse> getRepairResult(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo
    ) {
        return ResponseEntity.ok(repairs.result(orderNo, roundNo));
    }
}
