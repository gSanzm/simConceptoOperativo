package com.sigedes.simconceptooperativo.domain.model;

import java.util.Objects;
import java.util.UUID;

public record Drone(
        UUID id,
        String name,
        UUID ownerSensorStationId,
        MapPosition position,
        DroneMode mode) {

    public Drone {
        Objects.requireNonNull(id, "id");
        name = requireText(name, "El nombre del dron es obligatorio.");
        Objects.requireNonNull(ownerSensorStationId, "ownerSensorStationId");
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(mode, "mode");
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
