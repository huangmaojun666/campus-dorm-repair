package org.campusrepair.acceptance.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import org.campusrepair.acceptance.AcceptanceService;
import org.campusrepair.acceptance.api.AcceptanceDtos.AcceptanceRequest;
import org.campusrepair.acceptance.api.AcceptanceDtos.CreateRatingRequest;
import org.campusrepair.acceptance.api.AcceptanceDtos.RatingResponse;
import org.campusrepair.repair.api.RepairFailure;
import org.campusrepair.workorder.api.WorkOrderDtos.WorkOrderChange;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class AcceptanceController {
    private final AcceptanceService acceptance;

    public AcceptanceController(AcceptanceService acceptance) {
        this.acceptance = acceptance;
    }

    @PostMapping("/work-orders/{orderNo}/rounds/{roundNo}/acceptance")
    @PreAuthorize("hasAnyRole('STUDENT')")
    public ResponseEntity<WorkOrderChange> submitAcceptance(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @PathVariable("roundNo") @Min(1) Integer roundNo,
        @Valid @RequestBody AcceptanceRequest request
    ) {
        return ResponseEntity.status(201).body(acceptance.accept(orderNo, roundNo, request));
    }

    @PostMapping("/work-orders/{orderNo}/rating")
    @PreAuthorize("hasAnyRole('STUDENT')")
    public ResponseEntity<RatingResponse> submitRating(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo,
        @Valid @RequestBody CreateRatingRequest request
    ) {
        return ResponseEntity.status(201).body(acceptance.rate(orderNo, request));
    }

    @GetMapping("/work-orders/{orderNo}/rating")
    @PreAuthorize("hasAnyRole('STUDENT', 'DORM_ADMIN')")
    public ResponseEntity<RatingResponse> getRating(
        @PathVariable("orderNo") @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String orderNo
    ) {
        return ResponseEntity.ok(acceptance.visibleRating(orderNo).orElseThrow(RepairFailure::missing));
    }
}
