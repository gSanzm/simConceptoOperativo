package com.sigedes.simconceptooperativo.application;

import com.sigedes.simconceptooperativo.domain.model.MissionDeployment;

import java.util.Objects;
import java.util.Optional;

public record StationMovementResult(
        StationMovementStatus status,
        Optional<MissionDeployment> deployment,
        String message) {
    public StationMovementResult {
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(deployment, "deployment");
        Objects.requireNonNull(message, "message");
    }

    public boolean moved() {
        return status == StationMovementStatus.MOVED;
    }

    public static StationMovementResult moved(MissionDeployment deployment) {
        return new StationMovementResult(
                StationMovementStatus.MOVED, Optional.of(deployment), "Estación movida.");
    }

    public static StationMovementResult rejected(StationMovementStatus status, String message) {
        return new StationMovementResult(status, Optional.empty(), message);
    }
}
