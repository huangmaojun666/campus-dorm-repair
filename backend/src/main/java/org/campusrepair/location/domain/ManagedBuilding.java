package org.campusrepair.location.domain;

import java.util.UUID;

/** Join table with a composite key, managed through explicit queries. */
public record ManagedBuilding(UUID adminId, UUID buildingId) {
}
