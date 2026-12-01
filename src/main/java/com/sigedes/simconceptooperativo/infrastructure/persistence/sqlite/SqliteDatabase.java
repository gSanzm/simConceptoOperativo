package com.sigedes.simconceptooperativo.infrastructure.persistence.sqlite;

import com.sigedes.simconceptooperativo.domain.model.WorldMap;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SqliteDatabase {
    private static final int SCHEMA_VERSION = 1;

    private final String url;
    private final Path databasePath;

    public SqliteDatabase(Path databasePath) {
        this.databasePath = databasePath.toAbsolutePath();
        this.url = "jdbc:sqlite:" + this.databasePath;
    }

    public void initialize() throws SQLException {
        Path parent = databasePath.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (java.io.IOException exception) {
                throw new SQLException("No se pudo crear el directorio de la base de datos.", exception);
            }
        }

        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS station (
                        id TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        type TEXT NOT NULL CHECK (type IN ('CENTRAL', 'SENSOR')),
                        x INTEGER NOT NULL CHECK (x >= 0 AND x < %d),
                        y INTEGER NOT NULL CHECK (y >= 0 AND y < %d)
                    )
                    """.formatted(WorldMap.DEFAULT_SIZE, WorldMap.DEFAULT_SIZE));
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS mission (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        name TEXT NOT NULL,
                        objective TEXT NOT NULL
                    )
                    """);
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS mission_station (
                        mission_id INTEGER NOT NULL REFERENCES mission(id) ON DELETE CASCADE,
                        station_id TEXT NOT NULL UNIQUE REFERENCES station(id) ON DELETE CASCADE,
                        PRIMARY KEY (mission_id, station_id)
                    )
                    """);
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS mission_deployment_station (
                        mission_id INTEGER NOT NULL REFERENCES mission(id) ON DELETE CASCADE,
                        station_id TEXT NOT NULL REFERENCES station(id) ON DELETE CASCADE,
                        hierarchy_position INTEGER NOT NULL CHECK (hierarchy_position > 0),
                        PRIMARY KEY (mission_id, station_id),
                        UNIQUE (mission_id, hierarchy_position)
                    )
                    """);
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS sensor_station_configuration (
                        station_id TEXT PRIMARY KEY REFERENCES station(id) ON DELETE CASCADE,
                        jammer_mode TEXT NOT NULL CHECK (jammer_mode IN ('AUTOMATIC', 'MANUAL'))
                    )
                    """);
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS rf_receiver (
                        id TEXT PRIMARY KEY,
                        station_id TEXT NOT NULL REFERENCES sensor_station_configuration(station_id)
                            ON DELETE CASCADE,
                        receiver_order INTEGER NOT NULL CHECK (receiver_order > 0),
                        center_frequency_mhz REAL NOT NULL CHECK (center_frequency_mhz > 0),
                        UNIQUE (station_id, receiver_order)
                    )
                    """);
                statement.execute("""
                    CREATE TABLE IF NOT EXISTS drone (
                        id TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        owner_station_id TEXT NOT NULL
                            REFERENCES sensor_station_configuration(station_id) ON DELETE CASCADE,
                        x INTEGER NOT NULL CHECK (x >= 0 AND x < %d),
                        y INTEGER NOT NULL CHECK (y >= 0 AND y < %d),
                        mode TEXT NOT NULL CHECK (mode IN ('ESCLAVO', 'INDEPENDIENTE'))
                    )
                    """.formatted(WorldMap.DEFAULT_SIZE, WorldMap.DEFAULT_SIZE));
                statement.execute("""
                    CREATE TRIGGER IF NOT EXISTS station_position_bounds_insert
                    BEFORE INSERT ON station
                    WHEN NEW.x < 0 OR NEW.x >= %d OR NEW.y < 0 OR NEW.y >= %d
                    BEGIN
                        SELECT RAISE(ABORT, 'La estación está fuera del mapa');
                    END
                    """.formatted(WorldMap.DEFAULT_SIZE, WorldMap.DEFAULT_SIZE));
                statement.execute("""
                    CREATE TRIGGER IF NOT EXISTS station_position_bounds_update
                    BEFORE UPDATE OF x, y ON station
                    WHEN NEW.x < 0 OR NEW.x >= %d OR NEW.y < 0 OR NEW.y >= %d
                    BEGIN
                        SELECT RAISE(ABORT, 'La estación está fuera del mapa');
                    END
                    """.formatted(WorldMap.DEFAULT_SIZE, WorldMap.DEFAULT_SIZE));
            }

            int currentVersion = readSchemaVersion(connection);
            if (currentVersion > SCHEMA_VERSION) {
                throw new SQLException("La base de datos usa una versión de esquema más reciente.");
            }
            if (currentVersion < SCHEMA_VERSION) {
                migrateLegacyAssignments(connection);
                setSchemaVersion(connection, SCHEMA_VERSION);
            }
            connection.commit();
        } catch (SQLException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new SQLException("No se pudo inicializar el esquema SQLite.", exception);
        }
    }

    private int readSchemaVersion(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement();
             var resultSet = statement.executeQuery("PRAGMA user_version")) {
            return resultSet.next() ? resultSet.getInt(1) : 0;
        }
    }

    private void setSchemaVersion(Connection connection, int version) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA user_version = " + version);
        }
    }

    private void migrateLegacyAssignments(Connection connection) throws SQLException {
        Map<Long, List<String>> assignmentsByMission = new LinkedHashMap<>();
        try (Statement statement = connection.createStatement();
             var resultSet = statement.executeQuery("""
                     SELECT mission_id, station_id
                     FROM mission_station
                     ORDER BY mission_id, station_id
                     """)) {
            while (resultSet.next()) {
                assignmentsByMission.computeIfAbsent(resultSet.getLong("mission_id"),
                                ignored -> new ArrayList<>())
                        .add(resultSet.getString("station_id"));
            }
        }

        String insertSql = """
                INSERT OR IGNORE INTO mission_deployment_station
                    (mission_id, station_id, hierarchy_position)
                VALUES (?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(insertSql)) {
            for (Map.Entry<Long, List<String>> mission : assignmentsByMission.entrySet()) {
                int position = 1;
                for (String stationId : mission.getValue()) {
                    statement.setLong(1, mission.getKey());
                    statement.setString(2, stationId);
                    statement.setInt(3, position++);
                    statement.addBatch();
                }
            }
            statement.executeBatch();
        }
    }

    Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
        }
        return connection;
    }
}
