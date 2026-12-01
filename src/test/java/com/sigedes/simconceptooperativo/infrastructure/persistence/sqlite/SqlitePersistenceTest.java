package com.sigedes.simconceptooperativo.infrastructure.persistence.sqlite;

import com.sigedes.simconceptooperativo.application.MissionService;
import com.sigedes.simconceptooperativo.application.InvalidMissionDeploymentException;
import com.sigedes.simconceptooperativo.application.StationMovementStatus;
import com.sigedes.simconceptooperativo.domain.model.CentralStation;
import com.sigedes.simconceptooperativo.domain.model.DeploymentValidator;
import com.sigedes.simconceptooperativo.domain.model.JammerMode;
import com.sigedes.simconceptooperativo.domain.model.MapPosition;
import com.sigedes.simconceptooperativo.domain.model.Mission;
import com.sigedes.simconceptooperativo.domain.model.MissionDeployment;
import com.sigedes.simconceptooperativo.domain.model.MissionStationAssignment;
import com.sigedes.simconceptooperativo.domain.model.RfReceiver;
import com.sigedes.simconceptooperativo.domain.model.SensorStation;
import com.sigedes.simconceptooperativo.domain.model.Station;
import com.sigedes.simconceptooperativo.domain.model.StationType;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlitePersistenceTest {
    @TempDir
    Path temporaryDirectory;

    private SqliteMissionRepository repository;
    private MissionService missionService;
    private WorldMap map;

    @BeforeEach
    void setUp() throws Exception {
        SqliteDatabase database = new SqliteDatabase(temporaryDirectory.resolve("simulator.db"));
        database.initialize();
        repository = new SqliteMissionRepository(database);
        map = WorldMap.createDefault();
        missionService = new MissionService(map, new DeploymentValidator(), repository);
    }

    @Test
    void stationCanBeCreatedMovedAndLoadedFromDatabase() {
        MissionDeployment deployment = missionService.save(validDeployment());
        Station central = deployment.stationAssignments().getFirst().station();

        var result = missionService.moveStation(
                deployment.mission().id(), central.id(), new MapPosition(63, 63));
        Station reloaded = repository.findById(deployment.mission().id()).orElseThrow()
                .stationAssignments().getFirst().station();

        assertEquals(StationMovementStatus.MOVED, result.status());
        assertEquals(new MapPosition(63, 63), reloaded.position());
        assertEquals(StationType.CENTRAL, reloaded.type());
        assertEquals(new MapPosition(63, 63), result.deployment().orElseThrow()
                .stationAssignments().getFirst().station().position());
    }

    @Test
    void missionIdIsGeneratedAndStationAssignmentPersists() {
        MissionDeployment deployment = missionService.save(validDeployment());

        MissionDeployment reloaded = repository.findById(deployment.mission().id()).orElseThrow();

        assertTrue(reloaded.mission().id() > 0);
        assertEquals(3, reloaded.stationAssignments().size());
        assertEquals(StationType.CENTRAL, reloaded.stationAssignments().getFirst().station().type());
    }

    @Test
    void stationCanParticipateInMoreThanOneMission() {
        MissionDeployment first = missionService.save(validDeployment());
        Station sharedStation = first.stationAssignments().getFirst().station();
        MissionDeployment secondDraft = new MissionDeployment(
                Mission.draft("Segunda misión", "Compartir estación"),
                List.of(new MissionStationAssignment(sharedStation, 1)));

        MissionDeployment second = repository.save(secondDraft);

        assertEquals(1, second.stationAssignments().size());
        assertEquals(3, repository.findById(first.mission().id()).orElseThrow()
                .stationAssignments().size());
    }

    @Test
    void stationCannotBePlacedOutsideTheMap() {
        MissionDeployment invalid = new MissionDeployment(
                Mission.draft("Fuera del mapa", "Validar límites"),
                List.of(
                        new MissionStationAssignment(
                                new CentralStation(UUID.randomUUID(), "Central", new MapPosition(64, 0)), 1),
                        new MissionStationAssignment(sensor("Sensora 1", new MapPosition(5, 5)), 2),
                        new MissionStationAssignment(sensor("Sensora 2", new MapPosition(10, 10)), 3)));

        InvalidMissionDeploymentException exception = assertThrows(
                InvalidMissionDeploymentException.class, () -> missionService.save(invalid));
        assertTrue(exception.errors().stream()
                .anyMatch(error -> error.code().equals("map.position.out.of.bounds")));
        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void persistenceFailureRollsBackPositionAndReturnsFailure() throws Exception {
        MissionDeployment deployment = missionService.save(validDeployment());
        Station central = deployment.stationAssignments().getFirst().station();
        try (Connection connection = new SqliteDatabase(temporaryDirectory.resolve("simulator.db")).open();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TRIGGER reject_station_move
                    BEFORE UPDATE OF x, y ON station
                    WHEN OLD.id = '%s'
                    BEGIN
                        SELECT RAISE(ABORT, 'Simulated persistence failure');
                    END
                    """.formatted(central.id()));
        }

        var result = missionService.moveStation(
                deployment.mission().id(), central.id(), new MapPosition(2, 2));
        MissionDeployment reloaded = repository.findById(deployment.mission().id()).orElseThrow();
        Station persistedCentral = reloaded.stationAssignments().getFirst().station();

        assertEquals(StationMovementStatus.PERSISTENCE_FAILED, result.status());
        assertEquals(new MapPosition(1, 1), persistedCentral.position());
        assertTrue(result.deployment().isEmpty());
    }

    private MissionDeployment validDeployment() {
        return new MissionDeployment(Mission.draft("Prueba", "Persistencia de misión"), List.of(
                new MissionStationAssignment(
                        new CentralStation(UUID.randomUUID(), "Central", new MapPosition(1, 1)), 1),
                new MissionStationAssignment(sensor("Sensora 1", new MapPosition(5, 5)), 2),
                new MissionStationAssignment(sensor("Sensora 2", new MapPosition(10, 10)), 3)));
    }

    private SensorStation sensor(String name, MapPosition position) {
        return new SensorStation(UUID.randomUUID(), name, position, List.of(
                new RfReceiver(UUID.randomUUID(), 100),
                new RfReceiver(UUID.randomUUID(), 150)), JammerMode.AUTOMATIC, List.of());
    }
}
