package org.campusrepair.location.api;

import jakarta.validation.Valid;
import java.util.UUID;
import org.campusrepair.location.persistence.LocationStore;
import org.campusrepair.location.persistence.RepairOptionsStore;
import org.campusrepair.common.api.NotImplementedException;
import org.campusrepair.location.api.LocationDtos.BuildingOptions;
import org.campusrepair.location.api.LocationDtos.CreateLocationRequest;
import org.campusrepair.location.api.LocationDtos.EditLocationRequest;
import org.campusrepair.location.api.LocationDtos.LocationOptions;
import org.campusrepair.location.api.LocationDtos.LocationResponse;
import org.campusrepair.location.api.LocationDtos.RepairOptions;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class LocationController {
    private final RepairOptionsStore options;
    private final LocationStore locations;

    public LocationController(RepairOptionsStore options, LocationStore locations) {
        this.locations = locations;
        this.options = options;
    }

    @GetMapping("/repair-options")
    @PreAuthorize("hasAnyRole('STUDENT', 'DORM_ADMIN')")
    public ResponseEntity<RepairOptions> getRepairOptions() {
        return ResponseEntity.ok(options.options());
    }

    @GetMapping("/buildings")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<BuildingOptions> listBuildings() {
        throw new NotImplementedException();
    }

    @GetMapping("/buildings/{buildingId}/locations")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<LocationOptions> listLocations(@PathVariable("buildingId") UUID buildingId) {
        return ResponseEntity.ok(locations.list(buildingId));
    }

    @PostMapping("/buildings/{buildingId}/locations")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<LocationResponse> createLocation(
        @PathVariable("buildingId") UUID buildingId,
        @Valid @RequestBody CreateLocationRequest request
    ) {
        return ResponseEntity.status(201).body(locations.create(buildingId, request));
    }

    @PatchMapping("/buildings/{buildingId}/locations/{locationId}")
    @PreAuthorize("hasAnyRole('DORM_ADMIN')")
    public ResponseEntity<LocationResponse> editLocation(
        @PathVariable("buildingId") UUID buildingId,
        @PathVariable("locationId") UUID locationId,
        @Valid @RequestBody EditLocationRequest request
    ) {
        return ResponseEntity.ok(locations.edit(buildingId, locationId, request));
    }
}
