package org.campusrepair.location.api;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.campusrepair.location.domain.LocationType;

public final class LocationDtos {

    private LocationDtos() {
    }

    public record BuildingOption(
        UUID buildingId,
        String name
    ) {
    }

    public record BuildingOptions(
        List<BuildingOption> items
    ) {
    }

    public record LocationResponse(
        UUID locationId,
        UUID buildingId,
        String locationNumber,
        LocationType locationType,
        Boolean enabled
    ) {
    }

    public record LocationOptions(
        List<LocationResponse> items
    ) {
    }

    public record CreateLocationRequest(
        @NotBlank @Size(max = 64) String locationNumber,
        @NotNull LocationType locationType
    ) {
    }

    public record EditLocationRequest(
        @Pattern(regexp = "(?s).*\\S.*") @Size(max = 64) String locationNumber,
        LocationType locationType,
        Boolean enabled
    ) {

        @JsonIgnore
        @AssertTrue(message = "Provide a location change. An enabled flag, when provided, must be false.")
        public boolean isValidEdit() {
            return (locationNumber != null || locationType != null || enabled != null) && !Boolean.TRUE.equals(enabled);
        }
    }

    public record RepairOptions(
        List<LocationResponse> locations,
        List<String> categories,
        String emergencyContact
    ) {
    }
}
