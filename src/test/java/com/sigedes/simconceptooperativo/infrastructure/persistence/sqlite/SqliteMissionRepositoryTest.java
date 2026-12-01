package com.sigedes.simconceptooperativo.infrastructure.persistence.sqlite;

import com.sigedes.simconceptooperativo.application.MissionService;
import com.sigedes.simconceptooperativo.application.MissionPersistenceException;
import com.sigedes.simconceptooperativo.application.StationMovementStatus;
import com.sigedes.simconceptooperativo.domain.model.DeploymentValidator;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;
import com.sigedes.simconceptooperativo.domain.model.CentralStation;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqliteMissionRepositoryTest {
    @TempDir
    Path temporaryDirectory;

    private SqliteDatabase database;
    private SqliteMissionRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        database = new SqliteDatabase(temporaryDirectory.resolve("deployment.db"));
        database.initialize();
        repository = new SqliteMissionRepository(database);
    }

    @Test
    void persistsAndRecoversCompleteMissionConfiguration() {
        MissionDeployment saved = repository.save(validDeployment());

        MissionDeployment loaded = repository.findById(saved.mission().id()).orElseThrow();

        assertEquals(saved.mission().id(), loaded.mission().id());
        assertEquals("Operación de prueba", loaded.mission().name());
        assertEquals(3, loaded.stationAssignments().size());
        assertEquals(List.of(1, 2, 3), loaded.stationAssignments().stream()
                .map(MissionStationAssignment::hierarchyPosition)
                .toList());

        SensorStation firstSensor = (SensorStation) loaded.stationAssignments().get(1).station();
        SensorStation secondSensor = (SensorStation) loaded.stationAssignments().get(2).station();
        assertEquals(JammerMode.AUTOMATIC, firstSensor.jammerMode());
        assertEquals(JammerMode.MANUAL, secondSensor.jammerMode());
        assertEquals(List.of(100.0, 250.0), firstSensor.receivers().stream()
                .map(RfReceiver::centerFrequencyMhz).toList());
        assertEquals(List.of(455.5, 800.0), secondSensor.receivers().stream()
                .map(RfReceiver::centerFrequencyMhz).toList());
        assertEquals(1, firstSensor.drones().size());
        assertEquals("Dron 1", firstSensor.drones().getFirst().name());
        assertEquals(new MapPosition(11, 10), firstSensor.drones().getFirst().position());
        assertEquals(DroneMode.ESCLAVO, firstSensor.drones().getFirst().mode());
        assertEquals(0, secondSensor.drones().size());
    }

    @Test
    void rollsBackMissionAndResourcesWhenAnyInsertFails() {
        Station station = central("Duplicada", new MapPosition(1, 1));
        MissionDeployment invalidForDatabase = new MissionDeployment(
                Mission.draft("No debe persistir", "Prueba de rollback"),
                List.of(new MissionStationAssignment(station, 1),
                        new MissionStationAssignment(station, 2)));

        assertThrows(MissionPersistenceException.class, () -> repository.save(invalidForDatabase));
        assertTrue(repository.findAll().isEmpty());
    }

    @Test
    void migrationPreservesLegacyDataAndCreatesDeterministicAssignments() throws Exception {
        Path legacyPath = temporaryDirectory.resolve("legacy.db");
        createLegacyDatabase(legacyPath);
        SqliteDatabase migratedDatabase = new SqliteDatabase(legacyPath);

        migratedDatabase.initialize();

        SqliteMissionRepository migratedRepository = new SqliteMissionRepository(migratedDatabase);
        MissionDeployment migrated = migratedRepository.findById(41).orElseThrow();
        assertEquals("Misión anterior", migrated.mission().name());
        assertEquals(2, migrated.stationAssignments().size());
        assertEquals(1, migrated.stationAssignments().get(0).hierarchyPosition());
        assertEquals(2, migrated.stationAssignments().get(1).hierarchyPosition());
        assertEquals(2, countLegacyAssignments(legacyPath));
        assertEquals(1, readSchemaVersion(legacyPath));
    }

    @Test
    void supportsSameStationParticipatingInDifferentMissions() {
        MissionDeployment initial = repository.save(validDeployment());
        Station sharedStation = initial.stationAssignments().getFirst().station();
        MissionDeployment anotherMission = new MissionDeployment(
                Mission.draft("Segunda misión", "Comparte una estación"),
                List.of(new MissionStationAssignment(sharedStation, 1)));

        MissionDeployment savedSecond = repository.save(anotherMission);

        assertFalse(savedSecond.mission().id().equals(initial.mission().id()));
        assertEquals(1, repository.findById(savedSecond.mission().id()).orElseThrow()
                .stationAssignments().size());
    }

    @Test
    void updatesStationPositionWithoutLosingItsSensorConfiguration() {
        MissionDeployment saved = repository.save(validDeployment());
        SensorStation sensor = (SensorStation) saved.stationAssignments().get(1).station();
        var result = new MissionService(
                WorldMap.createDefault(),
                new DeploymentValidator(),
                repository).moveStation(saved.mission().id(), sensor.id(), new MapPosition(12, 12));

        SensorStation movedSensor = (SensorStation) result.deployment().orElseThrow()
                .stationAssignments().get(1).station();
        assertEquals(StationMovementStatus.MOVED, result.status());
        SensorStation loadedSensor = (SensorStation) repository.findById(saved.mission().id())
                .orElseThrow().stationAssignments().get(1).station();
        assertEquals(new MapPosition(12, 12), loadedSensor.position());
        assertEquals(sensor.receivers(), loadedSensor.receivers());
        assertEquals(sensor.jammerMode(), loadedSensor.jammerMode());
        assertEquals(sensor.drones(), loadedSensor.drones());
        assertEquals(new MapPosition(12, 12), movedSensor.position());
    }

    private MissionDeployment validDeployment() {
        SensorStation firstSensor = sensor(
                "Sensora 1",
                new MapPosition(10, 10),
                JammerMode.AUTOMATIC,
                List.of(100.0, 250.0),
                List.of(new Drone(UUID.randomUUID(), "Dron 1", UUID.randomUUID(),
                        new MapPosition(11, 10), DroneMode.ESCLAVO)));
        SensorStation secondSensor = sensor(
                "Sensora 2",
                new MapPosition(30, 30),
                JammerMode.MANUAL,
                List.of(455.5, 800.0),
                List.of());
        return new MissionDeployment(Mission.draft("Operación de prueba", "Validar persistencia"), List.of(
                new MissionStationAssignment(central("Central 1", new MapPosition(1, 1)), 1),
                new MissionStationAssignment(firstSensor, 2),
                new MissionStationAssignment(secondSensor, 3)));
    }

    private SensorStation sensor(
            String name,
            MapPosition position,
            JammerMode jammerMode,
            List<Double> frequencies,
            List<Drone> drones) {
        UUID stationId = UUID.randomUUID();
        List<Drone> ownedDrones = drones.stream()
                .map(drone -> new Drone(drone.id(), drone.name(), stationId,
                        drone.position(), drone.mode()))
                .toList();
        return new SensorStation(
                stationId,
                name,
                position,
                frequencies.stream()
                        .map(frequency -> new RfReceiver(UUID.randomUUID(), frequency))
                        .toList(),
                jammerMode,
                ownedDrones);
    }

    private CentralStation central(String name, MapPosition position) {
        return new CentralStation(UUID.randomUUID(), name, position);
    }

    private void createLegacyDatabase(Path path) throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + path);
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE station (
                        id TEXT PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL,
                        x INTEGER NOT NULL, y INTEGER NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE mission (
                        id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,
                        objective TEXT NOT NULL
                    )
                    """);
            statement.execute("""
                    CREATE TABLE mission_station (
                        mission_id INTEGER NOT NULL, station_id TEXT NOT NULL UNIQUE,
                        PRIMARY KEY (mission_id, station_id)
                    )
                    """);
            statement.execute("INSERT INTO mission (id, name, objective) "
                    + "VALUES (41, 'Misión anterior', 'Conservar asignaciones')");
            try (PreparedStatement insertStation = connection.prepareStatement(
                    "INSERT INTO station (id, name, type, x, y) VALUES (?, ?, ?, ?, ?)")) {
                insertStation.setString(1, "00000000-0000-0000-0000-000000000002");
                insertStation.setString(2, "Sensora anterior");
                insertStation.setString(3, "SENSOR");
                insertStation.setInt(4, 8);
                insertStation.setInt(5, 9);
                insertStation.executeUpdate();
                insertStation.setString(1, "00000000-0000-0000-0000-000000000001");
                insertStation.setString(2, "Central anterior");
                insertStation.setString(3, "CENTRAL");
                insertStation.setInt(4, 1);
                insertStation.setInt(5, 2);
                insertStation.executeUpdate();
            }
            statement.execute("""
                    INSERT INTO mission_station (mission_id, station_id) VALUES
                    (41, '00000000-0000-0000-0000-000000000002'),
                    (41, '00000000-0000-0000-0000-000000000001')
                    """);
        }
    }

    private int countLegacyAssignments(Path path) throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + path);
             Statement statement = connection.createStatement();
             var resultSet = statement.executeQuery("SELECT COUNT(*) FROM mission_station")) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }

    private int readSchemaVersion(Path path) throws Exception {
        try (Connection connection = DriverManager.getConnection("jdbc:sqlite:" + path);
             Statement statement = connection.createStatement();
             var resultSet = statement.executeQuery("PRAGMA user_version")) {
            resultSet.next();
            return resultSet.getInt(1);
        }
    }
}
