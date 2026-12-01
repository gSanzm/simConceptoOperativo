package com.sigedes.simconceptooperativo.domain.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class DeploymentValidator {
    public static final int REQUIRED_RECEIVERS_PER_SENSOR_STATION = 2;

    public List<DeploymentValidationError> validate(MissionDeployment deployment, WorldMap map) {
        List<DeploymentValidationError> errors = new ArrayList<>();
        List<MissionStationAssignment> assignments = deployment.stationAssignments();
        long centralCount = assignments.stream()
                .filter(assignment -> assignment.station().type() == StationType.CENTRAL)
                .count();
        long sensorCount = assignments.stream()
                .filter(assignment -> assignment.station().type() == StationType.SENSOR)
                .count();

        if (centralCount < 1) {
            errors.add(error("mission.central.required",
                    "La misión debe tener al menos una estación central."));
        }
        if (sensorCount < 2) {
            errors.add(error("mission.sensor.minimum",
                    "La misión debe tener al menos dos estaciones sensoras."));
        }

        validateUniqueStations(assignments, errors);
        validateHierarchy(assignments, errors);
        validatePositions(assignments, map, errors);
        return List.copyOf(errors);
    }

    private void validateUniqueStations(
            List<MissionStationAssignment> assignments,
            List<DeploymentValidationError> errors) {
        Set<UUID> stationIds = new HashSet<>();
        Set<UUID> resourceIds = new HashSet<>();
        for (MissionStationAssignment assignment : assignments) {
            Station station = assignment.station();
            if (!stationIds.add(station.id())) {
                errors.add(error("mission.station.duplicate",
                        "Una estación no puede aparecer más de una vez en la misma misión."));
                return;
            }
            if (!resourceIds.add(station.id())) {
                errors.add(error("resource.id.duplicate", "Los identificadores de los recursos deben ser únicos."));
                return;
            }
            if (station instanceof SensorStation sensorStation) {
                for (RfReceiver receiver : sensorStation.receivers()) {
                    if (!resourceIds.add(receiver.id())) {
                        errors.add(error("resource.id.duplicate",
                                "Los identificadores de los recursos deben ser únicos."));
                        return;
                    }
                }
                for (Drone drone : sensorStation.drones()) {
                    if (!resourceIds.add(drone.id())) {
                        errors.add(error("resource.id.duplicate",
                                "Los identificadores de los recursos deben ser únicos."));
                        return;
                    }
                }
            }
        }
    }

    private void validateHierarchy(
            List<MissionStationAssignment> assignments,
            List<DeploymentValidationError> errors) {
        Set<Integer> positions = new HashSet<>();
        for (MissionStationAssignment assignment : assignments) {
            if (!positions.add(assignment.hierarchyPosition())) {
                errors.add(error("mission.hierarchy.duplicate",
                        "Dos estaciones no pueden compartir la misma posición jerárquica."));
                return;
            }
        }

        for (int position = 1; position <= assignments.size(); position++) {
            if (!positions.contains(position)) {
                errors.add(error("mission.hierarchy.incomplete",
                        "El orden jerárquico debe contener todas las posiciones de 1 a "
                                + assignments.size() + "."));
                return;
            }
        }
    }

    private void validatePositions(
            List<MissionStationAssignment> assignments,
            WorldMap map,
            List<DeploymentValidationError> errors) {
        Map<MapPosition, String> occupied = new HashMap<>();
        for (MissionStationAssignment assignment : assignments) {
            Station station = assignment.station();
            registerPosition(station.position(), station.name(), map, occupied, errors);
            if (station instanceof SensorStation sensorStation) {
                validateSensorConfiguration(sensorStation, errors);
                for (Drone drone : sensorStation.drones()) {
                    registerPosition(drone.position(), drone.name(), map, occupied, errors);
                    if (drone.mode() == DroneMode.ESCLAVO
                            && !isAdjacent(station.position(), drone.position())) {
                        errors.add(error("drone.slave.position",
                                "El dron " + drone.name() + " debe comenzar junto a su estación sensora."));
                    }
                }
            }
        }
    }

    private void validateSensorConfiguration(
            SensorStation station,
            List<DeploymentValidationError> errors) {
        if (station.receivers().size() != REQUIRED_RECEIVERS_PER_SENSOR_STATION) {
            errors.add(error("sensor.receivers.count",
                    "La estación sensora " + station.name() + " debe tener exactamente "
                            + REQUIRED_RECEIVERS_PER_SENSOR_STATION + " receptores RF."));
        }
    }

    private void registerPosition(
            MapPosition position,
            String resourceName,
            WorldMap map,
            Map<MapPosition, String> occupied,
            List<DeploymentValidationError> errors) {
        if (!map.contains(position)) {
            errors.add(error("map.position.out.of.bounds",
                    "La posición (" + position.x() + ", " + position.y() + ") de "
                            + resourceName + " está fuera del mapa."));
            return;
        }

        String existingResource = occupied.putIfAbsent(position, resourceName);
        if (existingResource != null) {
            errors.add(error("map.position.occupied",
                    "La posición (" + position.x() + ", " + position.y()
                            + ") ya está ocupada por " + existingResource + "."));
        }
    }

    private boolean isAdjacent(MapPosition stationPosition, MapPosition dronePosition) {
        int deltaX = Math.abs(stationPosition.x() - dronePosition.x());
        int deltaY = Math.abs(stationPosition.y() - dronePosition.y());
        return Math.max(deltaX, deltaY) == 1;
    }

    private DeploymentValidationError error(String code, String message) {
        return new DeploymentValidationError(code, message);
    }
}
