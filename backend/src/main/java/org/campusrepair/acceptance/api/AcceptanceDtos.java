package org.campusrepair.acceptance.api;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import org.campusrepair.acceptance.domain.AcceptanceOutcome;

public final class AcceptanceDtos {

    private AcceptanceDtos() {
    }

    public record AcceptanceRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotNull AcceptanceOutcome outcome,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 1000) String reason
    ) {

        @JsonIgnore
        @AssertTrue(message = "Only NOT_FIXED requires a reason.")
        public boolean isOutcomeReasonValid() {
            return outcome == null || (outcome == AcceptanceOutcome.NOT_FIXED ? reason != null : reason == null);
        }
    }

    public record CreateRatingRequest(
        @NotNull @PositiveOrZero Integer expectedVersion,
        @NotNull @Min(1) @Max(5) Integer score,
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 1000) String comment
    ) {
    }

    public record RatingResponse(
        String orderNo,
        Integer score,
        String comment,
        OffsetDateTime submittedAt
    ) {
    }
}
