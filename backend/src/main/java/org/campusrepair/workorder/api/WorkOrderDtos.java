package org.campusrepair.workorder.api;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.campusrepair.acceptance.api.AcceptanceDtos.RatingResponse;
import org.campusrepair.account.domain.AccountRole;
import org.campusrepair.attachment.api.AttachmentDtos.AttachmentSummary;
import org.campusrepair.location.domain.LocationType;
import org.campusrepair.repair.api.RepairDtos.VisitWindow;
import org.campusrepair.repair.domain.DispatchPath;
import org.campusrepair.workorder.domain.WorkOrderSource;
import org.campusrepair.workorder.domain.WorkOrderStatus;

public final class WorkOrderDtos {

    private WorkOrderDtos() {
    }

    public record CreateWorkOrderRequest(
        @NotBlank @Size(max = 128) String submissionKey,
        @NotNull UUID locationId,
        @NotBlank @Size(max = 64) String category,
        @NotBlank @Size(max = 4000) String description,
        List<@NotBlank @Size(max = 256) String> photoRefs,
        @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String originalOrderNo
    ) {
    }

    public record RecordWorkOrderRequest(
        @NotNull UUID reporterId,
        @NotNull UUID locationId,
        @NotNull WorkOrderSource source,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 64) String category,
        @NotBlank @Size(max = 4000) String description
    ) {

        @JsonIgnore
        @AssertTrue(message = "Source must be GROUP_CHAT or OFFLINE.")
        public boolean isProxySource() {
            return source == null || source != WorkOrderSource.SELF_SERVICE;
        }
    }

    public record ExpectedVersionRequest(
        @NotNull @PositiveOrZero Integer expectedVersion
    ) {
    }

    public record RequestSupplementRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotBlank @Size(max = 1000) String requestedInformation
    ) {
    }

    public record SubmitSupplementRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotBlank @Size(max = 4000) String supplementalInformation
    ) {
    }

    public record LinkDuplicateRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotNull @Pattern(regexp = "[A-Za-z0-9-]{1,64}") String mainOrderNo
    ) {
    }

    public record WorkOrderChange(
        String orderNo,
        Integer roundNo,
        WorkOrderStatus status,
        Integer version,
        OffsetDateTime updatedAt,
        String nextStep
    ) {
    }

    public record LocationSnapshot(
        String buildingName,
        String locationNumber,
        LocationType locationType
    ) {
    }

    public record WorkOrderListItem(
        String orderNo,
        WorkOrderStatus status,
        OffsetDateTime updatedAt,
        LocationSnapshot location,
        Boolean acceptanceOverdue,
        WorkOrderStatus sharedStatus
    ) {
    }

    public record WorkOrderPage(
        List<WorkOrderListItem> items,
        Integer page,
        Integer size,
        Long total
    ) {
    }

    public record WorkOrderDetail(
        String orderNo,
        WorkOrderStatus status,
        OffsetDateTime updatedAt,
        OffsetDateTime createdAt,
        LocationSnapshot location,
        WorkOrderView visibility,
        Integer roundNo,
        Integer version,
        UUID reporterId,
        UUID recordedBy,
        WorkOrderSource source,
        String category,
        String description,
        String requestedInformation,
        String originalOrderNo,
        String mainOrderNo,
        WorkOrderStatus sharedStatus,
        AccountRole responsibleRole,
        DispatchPath dispatchPath,
        Boolean externalRepair,
        String nextStep,
        VisitWindow visit,
        Boolean acceptanceOverdue,
        Boolean canAccept,
        List<TimelineEntry> timeline,
        List<AttachmentSummary> attachments,
        RatingResponse rating
    ) {
    }

    public record TimelineEntry(
        Integer roundNo,
        OffsetDateTime recordedAt,
        String operationType,
        UUID actorId,
        WorkOrderStatus previousStatus,
        WorkOrderStatus nextStatus,
        String publicProgress,
        String nextStep,
        String obstructionReason,
        String previousContent,
        String nextContent,
        String internalNotes,
        String result
    ) {
    }

    public enum WorkOrderView {
        REPORTER,
        ADMIN,
        WORKER,
        SHARED
    }
}
