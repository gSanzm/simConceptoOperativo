package com.sigedes.simconceptooperativo.application;

import com.sigedes.simconceptooperativo.application.port.MissionRepository;
import com.sigedes.simconceptooperativo.domain.model.CentralStation;
import com.sigedes.simconceptooperativo.domain.model.DeploymentValidator;
import com.sigedes.simconceptooperativo.domain.model.Drone;
import com.sigedes.simconceptooperativo.domain.model.DroneMode;
import com.sigedes.simconceptooperativo.domain.model.JammerMode;
import com.sigedes.simconceptooperativo.domain.model.MapPosition;
import com.sigedes.simconceptooperativo.domain.model.Mission;
import com.sigedes.simconceptooperativo.domain.model.MissionDeployment;
import com.sigedes.simconceptooperativo.domain.model.MissionStationAssignment;
import com.sigedes.simconceptooperativo.domain.model.RfReceiver;
import com.sigedes.simconceptooperativo.domain.model.SensorStation;
import com.sigedes.simconceptooperativo.domain.model.Station;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MissionServiceTest {
    @Test
    void doesNotCallRepositoryForInvalidMission() {
        RecordingRepository repository = new RecordingRepository();
        MissionService service = service(repository);
        MissionDeployment invalidDeployment = new MissionDeployment(
                Mission.draft("Misión", "Objetivo"),
                List.of(new MissionStationAssignment(
                        new CentralStation(UUID.randomUUID(), "Central", new MapPosition(1, 1)), 1)));

        InvalidMissionDeploymentException exception = assertThrows(
                InvalidMissionDeploymentException.class, () -> service.save(invalidDeployment));

        assertTrue(exception.errors().stream()
                .anyMatch(error -> error.code().equals("mission.sensor.minimum")));
        assertTrue(repository.saved.isEmpty());
    }

    @Test
    void savesValidMissionAndReturnsRepositoryResult() {
        RecordingRepository repository = new RecordingRepository();
        MissionService service = service(repository);
        MissionDeployment deployment = validDeployment();

        MissionDeployment saved = service.save(deployment);

        assertEquals(1, repository.saved.size());
        assertEquals(deployment, saved);
    }

    @Test
    void movesStationToFreePositionAndPersistsCandidate() {
        RecordingRepository repository = new RecordingRepository();
        MissionDeployment original = withMissionId(validDeployment(), 41);
        repository.current = original;
        MissionService service = service(repository);
        Station station = original.stationAssignments().getFirst().station();

        StationMovementResult result = service.moveStation(
                41, station.id(), new MapPosition(2, 2));

        assertEquals(StationMovementStatus.MOVED, result.status());
        assertEquals(new MapPosition(2, 2), result.deployment().orElseThrow()
                .stationAssignments().getFirst().station().position());
        assertEquals(new MapPosition(1, 1),
                original.stationAssignments().getFirst().station().position());
        assertEquals(1, repository.saved.size());
    }

    @Test
    void rejectsDestinationOccupiedByAnotherStation() {
        assertMovementRejected(new MapPosition(5, 5), StationMovementStatus.DESTINATION_OCCUPIED);
    }

    @Test
    void rejectsDestinationOccupiedByDrone() {
        RecordingRepository repository = new RecordingRepository();
        MissionDeployment deployment = withMissionId(deploymentWithDrone(), 41);
        repository.current = deployment;
        MissionService service = service(repository);
        Station station = deployment.stationAssignments().getFirst().station();

        StationMovementResult result = service.moveStation(
                41, station.id(), new MapPosition(11, 10));

        assertEquals(StationMovementStatus.DESTINATION_OCCUPIED, result.status());
        assertTrue(repository.saved.isEmpty());
    }

    @Test
    void rejectsOutOfBoundsDestination() {
        assertMovementRejected(new MapPosition(64, 10), StationMovementStatus.DESTINATION_OUT_OF_BOUNDS);
    }

    @Test
    void rejectsSamePosition() {
        assertMovementRejected(new MapPosition(1, 1), StationMovementStatus.SAME_POSITION);
    }

    @Test
    void distinguishesMissingStationFromStationOutsideMission() {
        RecordingRepository repository = new RecordingRepository();
        repository.current = withMissionId(validDeployment(), 41);
        repository.existingStationIds.add(UUID.randomUUID());
        MissionService service = service(repository);

        StationMovementResult missing = service.moveStation(
                41, UUID.randomUUID(), new MapPosition(2, 2));
        StationMovementResult outsideMission = service.moveStation(
                41, repository.existingStationIds.iterator().next(), new MapPosition(2, 2));

        assertEquals(StationMovementStatus.STATION_NOT_FOUND, missing.status());
        assertEquals(StationMovementStatus.STATION_NOT_IN_MISSION, outsideMission.status());
        assertTrue(repository.saved.isEmpty());
    }

    @Test
    void failedPersistenceLeavesOriginalDeploymentUnchanged() {
        RecordingRepository repository = new RecordingRepository();
        MissionDeployment original = withMissionId(validDeployment(), 41);
        repository.current = original;
        repository.failOnSave = true;
        MissionService service = service(repository);
        Station station = original.stationAssignments().getFirst().station();

        StationMovementResult result = service.moveStation(
                41, station.id(), new MapPosition(2, 2));

        assertEquals(StationMovementStatus.PERSISTENCE_FAILED, result.status());
        assertEquals(new MapPosition(1, 1), repository.current.stationAssignments()
                .getFirst().station().position());
        assertTrue(result.deployment().isEmpty());
    }

    @Test
    void readingDeploymentForSelectionDoesNotModifyDomainOrPersistIt() {
        RecordingRepository repository = new RecordingRepository();
        MissionDeployment original = withMissionId(validDeployment(), 41);
        repository.current = original;
        MissionService service = service(repository);

        MissionDeployment selected = service.findById(41).orElseThrow();

        assertEquals(original, selected);
        assertTrue(repository.saved.isEmpty());
        assertEquals(new MapPosition(1, 1),
                selected.stationAssignments().getFirst().station().position());
    }

    private void assertMovementRejected(MapPosition destination, StationMovementStatus expectedStatus) {
        RecordingRepository repository = new RecordingRepository();
        MissionDeployment original = withMissionId(validDeployment(), 41);
        repository.current = original;
        MissionService service = service(repository);
        Station station = original.stationAssignments().getFirst().station();

        StationMovementResult result = service.moveStation(41, station.id(), destination);

        assertEquals(expectedStatus, result.status());
        assertEquals(new MapPosition(1, 1), repository.current.stationAssignments()
                .getFirst().station().position());
        assertTrue(repository.saved.isEmpty());
    }

    private MissionDeployment deploymentWithDrone() {
        UUID stationId = UUID.randomUUID();
        SensorStation sensor = new SensorStation(
                stationId, "Sensora 1", new MapPosition(20, 20),
                List.of(new RfReceiver(UUID.randomUUID(), 100),
                        new RfReceiver(UUID.randomUUID(), 200)),
                JammerMode.AUTOMATIC,
                List.of(new Drone(UUID.randomUUID(), "Dron 1", stationId,
                        new MapPosition(11, 10), DroneMode.INDEPENDIENTE)));
        List<MissionStationAssignment> assignments = new ArrayList<>(validDeployment().stationAssignments());
        assignments.set(1, new MissionStationAssignment(sensor, 2));
        return new MissionDeployment(Mission.draft("Misión", "Objetivo"), assignments);
    }

    private MissionDeployment withMissionId(MissionDeployment deployment, long missionId) {
        return new MissionDeployment(
                new Mission(missionId, deployment.mission().name(), deployment.mission().objective()),
                deployment.stationAssignments());
    }

    private MissionService service(RecordingRepository repository) {
        return new MissionService(
                WorldMap.createDefault(), new DeploymentValidator(), repository);
    }

    private MissionDeployment validDeployment() {
        return new MissionDeployment(Mission.draft("Misión", "Objetivo"), List.of(
                new MissionStationAssignment(
                        new CentralStation(UUID.randomUUID(), "Central", new MapPosition(1, 1)), 1),
                new MissionStationAssignment(sensor("Sensora 1", new MapPosition(5, 5)), 2),
                new MissionStationAssignment(sensor("Sensora 2", new MapPosition(10, 10)), 3)));
    }

    private SensorStation sensor(String name, MapPosition position) {
        return new SensorStation(UUID.randomUUID(), name, position, List.of(
                new RfReceiver(UUID.randomUUID(), 100),
                new RfReceiver(UUID.randomUUID(), 200)), JammerMode.AUTOMATIC, List.of());
    }

    private static final class RecordingRepository implements MissionRepository {
        private final List<MissionDeployment> saved = new ArrayList<>();
        private final java.util.Set<UUID> existingStationIds = new java.util.HashSet<>();
        private MissionDeployment current;
        private boolean failOnSave;

        @Override
        public MissionDeployment save(MissionDeployment deployment) {
            if (failOnSave) {
                throw new MissionPersistenceException(
                        "Test persistence failure", new java.sql.SQLException("Test failure"));
            }
            saved.add(deployment);
            current = deployment;
            deployment.stationAssignments().stream()
                    .map(MissionStationAssignment::station)
                    .map(Station::id)
                    .forEach(existingStationIds::add);
            return deployment;
        }

        @Override
        public Optional<MissionDeployment> findById(long missionId) {
            return current != null && current.mission().id() == missionId
                    ? Optional.of(current)
                    : Optional.empty();
        }

        @Override
        public List<MissionDeployment> findAll() {
            return List.copyOf(saved);
        }

        @Override
        public boolean stationExists(UUID stationId) {
            return existingStationIds.contains(stationId);
        }
    }
}
