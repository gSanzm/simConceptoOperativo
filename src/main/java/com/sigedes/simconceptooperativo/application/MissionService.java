package com.sigedes.simconceptooperativo.application;

import com.sigedes.simconceptooperativo.application.port.MissionRepository;
import com.sigedes.simconceptooperativo.domain.model.DeploymentValidationError;
import com.sigedes.simconceptooperativo.domain.model.DeploymentValidator;
import com.sigedes.simconceptooperativo.domain.model.MissionDeployment;
import com.sigedes.simconceptooperativo.domain.model.MissionStationAssignment;
import com.sigedes.simconceptooperativo.domain.model.MapPosition;
import com.sigedes.simconceptooperativo.domain.model.MovementRejection;
import com.sigedes.simconceptooperativo.domain.model.Station;
import com.sigedes.simconceptooperativo.domain.model.StationMovementValidator;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class MissionService {
    private final WorldMap map;
    private final DeploymentValidator validator;
    private final StationMovementValidator movementValidator;
    private final MissionRepository deployments;

    public MissionService(
            WorldMap map,
            DeploymentValidator validator,
            MissionRepository deployments) {
        this.map = map;
        this.validator = validator;
        this.movementValidator = new StationMovementValidator();
        this.deployments = deployments;
    }

    public MissionDeployment save(MissionDeployment deployment) {
        List<DeploymentValidationError> errors = validator.validate(deployment, map);
        if (!errors.isEmpty()) {
            throw new InvalidMissionDeploymentException(errors);
        }
        return deployments.save(deployment);
    }

    public Optional<MissionDeployment> findById(long missionId) {
        return deployments.findById(missionId);
    }

    public List<MissionDeployment> findAll() {
        return deployments.findAll();
    }

    public StationMovementResult moveStation(long missionId, UUID stationId, MapPosition position) {
        final Optional<MissionDeployment> foundDeployment;
        try {
            foundDeployment = deployments.findById(missionId);
        } catch (MissionPersistenceException exception) {
            return persistenceFailure("No se pudo cargar la misión para mover la estación.");
        }
        if (foundDeployment.isEmpty()) {
            return StationMovementResult.rejected(
                    StationMovementStatus.MISSION_NOT_FOUND, "No se encontró la misión.");
        }
        MissionDeployment deployment = foundDeployment.get();

        boolean belongsToMission = deployment.stationAssignments().stream()
                .anyMatch(assignment -> assignment.station().id().equals(stationId));
        if (!belongsToMission) {
            final boolean exists;
            try {
                exists = deployments.stationExists(stationId);
            } catch (MissionPersistenceException exception) {
                return persistenceFailure("No se pudo comprobar la estación que se quiere mover.");
            }
            StationMovementStatus status = exists
                    ? StationMovementStatus.STATION_NOT_IN_MISSION : StationMovementStatus.STATION_NOT_FOUND;
            String message = status == StationMovementStatus.STATION_NOT_FOUND
                    ? "No se encontró la estación."
                    : "La estación no pertenece a la misión activa.";
            return StationMovementResult.rejected(status, message);
        }

        Optional<MovementRejection> rejection =
                movementValidator.validate(deployment, stationId, position, map);
        if (rejection.isPresent()) {
            return rejection(rejection.get());
        }

        List<MissionStationAssignment> assignments = deployment.stationAssignments().stream()
                .map(assignment -> new MissionStationAssignment(
                        assignment.station().id().equals(stationId)
                                ? assignment.station().moveTo(position)
                                : assignment.station(),
                        assignment.hierarchyPosition()))
                .toList();
        try {
            MissionDeployment saved = deployments.save(
                    new MissionDeployment(deployment.mission(), assignments));
            return StationMovementResult.moved(saved);
        } catch (MissionPersistenceException exception) {
            return persistenceFailure(
                    "No se pudo guardar el movimiento. La estación conserva su posición original.");
        }
    }

    private StationMovementResult persistenceFailure(String message) {
        return StationMovementResult.rejected(StationMovementStatus.PERSISTENCE_FAILED, message);
    }

    private StationMovementResult rejection(MovementRejection rejection) {
        return switch (rejection) {
            case DESTINATION_OUT_OF_BOUNDS -> StationMovementResult.rejected(
                    StationMovementStatus.DESTINATION_OUT_OF_BOUNDS,
                    "La posición está fuera de los límites del mapa.");
            case SAME_POSITION -> StationMovementResult.rejected(
                    StationMovementStatus.SAME_POSITION,
                    "La estación ya se encuentra en esa posición.");
            case DESTINATION_OCCUPIED -> StationMovementResult.rejected(
                    StationMovementStatus.DESTINATION_OCCUPIED,
                    "La posición seleccionada está ocupada.");
        };
    }
}
