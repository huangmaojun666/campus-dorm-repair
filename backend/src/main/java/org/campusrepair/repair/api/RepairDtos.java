package org.campusrepair.repair.api;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.campusrepair.attachment.api.AttachmentDtos.AttachmentSummary;
import org.campusrepair.repair.domain.DispatchPath;
import org.campusrepair.workorder.api.WorkOrderDtos.LocationSnapshot;
import org.campusrepair.workorder.domain.WorkOrderStatus;

public final class RepairDtos {

    private RepairDtos() {
    }

    public record VisitWindow(
        @NotNull OffsetDateTime startAt,
        @NotNull OffsetDateTime endAt,
        @NotBlank @Size(max = 500) String attendanceRequirement
    ) {

        @JsonIgnore
        @AssertTrue(message = "endAt must be later than startAt")
        public boolean isChronological() {
            return startAt == null || endAt == null || endAt.isAfter(startAt);
        }
    }

    public record DispatchRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotNull UUID workerId,
        @NotNull @Valid VisitWindow visit
    ) {
    }

    public record ExternalTransferRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotBlank @Size(max = 128) String externalRecipient,
        @NotNull OffsetDateTime transferredAt
    ) {
    }

    public record ExternalScheduleRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 1000) String externalArrangement,
        @NotNull @Valid VisitWindow visit
    ) {
    }

    public record AdjustVisitRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotNull @Valid VisitWindow visit,
        @NotBlank @Size(max = 1000) String reason
    ) {
    }

    public record ReassignmentRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotNull DispatchPath path,
        UUID workerId,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 1000) String externalArrangement,
        @Valid VisitWindow visit,
        @NotBlank @Size(max = 1000) String reason
    ) {

        @JsonIgnore
        @AssertTrue(message = "Provide the assignee for the current dispatch path only.")
        public boolean isAssigneeValid() {
            return path == null || switch (path) {
                case INTERNAL -> workerId != null && externalArrangement == null;
                case EXTERNAL -> externalArrangement != null && workerId == null;
            };
        }
    }

    public record StartExternalRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotNull OffsetDateTime startedAt
    ) {
    }

    public record ProgressRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 4000) String publicProgress,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 4000) String internalNotes
    ) {

        @JsonIgnore
        @AssertTrue(message = "Provide publicProgress or internalNotes.")
        public boolean isProgressPresent() {
            return publicProgress != null || internalNotes != null;
        }
    }

    public record ObstructionRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotBlank @Size(max = 1000) String reason,
        @NotBlank @Size(max = 1000) String nextStep
    ) {
    }

    public record CompletionRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotBlank @Size(max = 4000) String repairResult,
        List<@NotBlank @Size(max = 256) String> photoRefs
    ) {
    }

    public record RepairTaskItem(
        String orderNo,
        Integer roundNo,
        Integer version,
        WorkOrderStatus status,
        LocationSnapshot location,
        String category,
        String description,
        VisitWindow visit
    ) {
    }

    public record RepairTaskPage(
        List<RepairTaskItem> items,
        Integer page,
        Integer size,
        Long total
    ) {
    }

    public record RepairResultResponse(
        String orderNo,
        Integer roundNo,
        String repairResult,
        OffsetDateTime completedAt,
        List<AttachmentSummary> photos
    ) {
    }
}
