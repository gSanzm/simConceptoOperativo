package com.sigedes.simconceptooperativo.domain.model;

import java.util.Objects;

public record MissionStationAssignment(Station station, int hierarchyPosition) {
    public MissionStationAssignment {
        Objects.requireNonNull(station, "station");
        if (hierarchyPosition < 1) {
            throw new IllegalArgumentException("La posición jerárquica debe ser un entero positivo.");
        }
    }
}
