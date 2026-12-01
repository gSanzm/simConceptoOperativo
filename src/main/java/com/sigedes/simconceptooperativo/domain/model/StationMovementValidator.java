package com.sigedes.simconceptooperativo.domain.model;

import java.util.Optional;
import java.util.UUID;

public final class StationMovementValidator {
    public Optional<MovementRejection> validate(
            MissionDeployment deployment,
            UUID stationId,
            MapPosition destination,
            WorldMap map) {
        Station movingStation = deployment.stationAssignments().stream()
                .map(MissionStationAssignment::station)
                .filter(station -> station.id().equals(stationId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "La estación no pertenece a la misión."));

        if (!map.contains(destination)) {
            return Optional.of(MovementRejection.DESTINATION_OUT_OF_BOUNDS);
        }
        if (movingStation.position().equals(destination)) {
            return Optional.of(MovementRejection.SAME_POSITION);
        }

        for (MissionStationAssignment assignment : deployment.stationAssignments()) {
            Station station = assignment.station();
            if (!station.id().equals(stationId) && station.position().equals(destination)) {
                return Optional.of(MovementRejection.DESTINATION_OCCUPIED);
            }
            if (station instanceof SensorStation sensorStation
                    && sensorStation.drones().stream()
                    .anyMatch(drone -> drone.position().equals(destination))) {
                return Optional.of(MovementRejection.DESTINATION_OCCUPIED);
            }
        }
        return Optional.empty();
    }
}
