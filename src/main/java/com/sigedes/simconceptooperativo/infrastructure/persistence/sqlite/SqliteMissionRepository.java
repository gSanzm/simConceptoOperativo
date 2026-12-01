package com.sigedes.simconceptooperativo.infrastructure.persistence.sqlite;

import com.sigedes.simconceptooperativo.application.MissionPersistenceException;
import com.sigedes.simconceptooperativo.application.port.MissionRepository;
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
import com.sigedes.simconceptooperativo.domain.model.StationType;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public final class SqliteMissionRepository implements MissionRepository {
    private final SqliteDatabase database;

    public SqliteMissionRepository(SqliteDatabase database) {
        this.database = database;
    }

    @Override
    public MissionDeployment save(MissionDeployment deployment) {
        String insertMission = "INSERT INTO mission (name, objective) VALUES (?, ?)";
        try (Connection connection = database.open()) {
            connection.setAutoCommit(false);
            try {
                long missionId = deployment.mission().id() == null
                        ? insertMission(connection, insertMission, deployment)
                        : updateMission(connection, deployment);
                for (MissionStationAssignment assignment : deployment.stationAssignments()) {
                    saveStation(connection, assignment.station());
                    saveParticipation(connection, missionId, assignment);
                }

                connection.commit();
                Mission savedMission = new Mission(
                        missionId,
                        deployment.mission().name(),
                        deployment.mission().objective());
                return new MissionDeployment(savedMission, deployment.stationAssignments());
            } catch (SQLException | RuntimeException exception) {
                rollback(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) {
            throw new MissionPersistenceException(
                    "No se pudo guardar la configuración completa de la misión.", exception);
        }
    }

    private long insertMission(
            Connection connection,
            String insertSql,
            MissionDeployment deployment) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                insertSql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, deployment.mission().name());
            statement.setString(2, deployment.mission().objective());
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("SQLite no devolvió el identificador de la misión.");
                }
                return keys.getLong(1);
            }
        }
    }

    private long updateMission(Connection connection, MissionDeployment deployment) throws SQLException {
        long missionId = deployment.mission().id();
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE mission SET name = ?, objective = ? WHERE id = ?")) {
            statement.setString(1, deployment.mission().name());
            statement.setString(2, deployment.mission().objective());
            statement.setLong(3, missionId);
            if (statement.executeUpdate() == 0) {
                throw new SQLException("No se encontró la misión que se quiere actualizar.");
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM mission_deployment_station WHERE mission_id = ?")) {
            statement.setLong(1, missionId);
            statement.executeUpdate();
        }
        return missionId;
    }

    @Override
    public Optional<MissionDeployment> findById(long missionId) {
        String sql = "SELECT id, name, objective FROM mission WHERE id = ?";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, missionId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return Optional.empty();
                }
                Mission mission = readMission(resultSet);
                return Optional.of(new MissionDeployment(mission, readAssignments(connection, missionId)));
            }
        } catch (SQLException exception) {
            throw new MissionPersistenceException("No se pudo recuperar la misión y su configuración.", exception);
        }
    }

    @Override
    public List<MissionDeployment> findAll() {
        String sql = "SELECT id FROM mission ORDER BY id";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            List<Long> ids = new ArrayList<>();
            while (resultSet.next()) {
                ids.add(resultSet.getLong("id"));
            }
            List<MissionDeployment> deployments = new ArrayList<>();
            for (long id : ids) {
                findById(id).ifPresent(deployments::add);
            }
            return List.copyOf(deployments);
        } catch (SQLException exception) {
            throw new MissionPersistenceException("No se pudieron recuperar las misiones.", exception);
        }
    }

    @Override
    public boolean stationExists(UUID stationId) {
        String sql = "SELECT 1 FROM station WHERE id = ?";
        try (Connection connection = database.open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, stationId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next();
            }
        } catch (SQLException exception) {
            throw new MissionPersistenceException(
                    "No se pudo comprobar la existencia de la estación.", exception);
        }
    }

    private void saveStation(Connection connection, Station station) throws SQLException {
        String sql = """
                INSERT INTO station (id, name, type, x, y) VALUES (?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    name = excluded.name, type = excluded.type, x = excluded.x, y = excluded.y
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, station.id().toString());
            statement.setString(2, station.name());
            statement.setString(3, station.type().name());
            statement.setInt(4, station.position().x());
            statement.setInt(5, station.position().y());
            statement.executeUpdate();
        }

        if (station instanceof SensorStation sensorStation) {
            saveSensorConfiguration(connection, sensorStation);
        }
    }

    private void saveSensorConfiguration(Connection connection, SensorStation station) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO sensor_station_configuration (station_id, jammer_mode) VALUES (?, ?)
                ON CONFLICT(station_id) DO UPDATE SET jammer_mode = excluded.jammer_mode
                """)) {
            statement.setString(1, station.id().toString());
            statement.setString(2, station.jammerMode().name());
            statement.executeUpdate();
        }

        try (PreparedStatement deleteReceivers = connection.prepareStatement(
                "DELETE FROM rf_receiver WHERE station_id = ?");
             PreparedStatement deleteDrones = connection.prepareStatement(
                     "DELETE FROM drone WHERE owner_station_id = ?")) {
            deleteReceivers.setString(1, station.id().toString());
            deleteReceivers.executeUpdate();
            deleteDrones.setString(1, station.id().toString());
            deleteDrones.executeUpdate();
        }

        try (PreparedStatement receiverInsert = connection.prepareStatement("""
                INSERT INTO rf_receiver (id, station_id, receiver_order, center_frequency_mhz)
                VALUES (?, ?, ?, ?)
                """)) {
            for (int index = 0; index < station.receivers().size(); index++) {
                RfReceiver receiver = station.receivers().get(index);
                receiverInsert.setString(1, receiver.id().toString());
                receiverInsert.setString(2, station.id().toString());
                receiverInsert.setInt(3, index + 1);
                receiverInsert.setDouble(4, receiver.centerFrequencyMhz());
                receiverInsert.addBatch();
            }
            receiverInsert.executeBatch();
        }

        try (PreparedStatement droneInsert = connection.prepareStatement("""
                INSERT INTO drone (id, name, owner_station_id, x, y, mode)
                VALUES (?, ?, ?, ?, ?, ?)
                """)) {
            for (Drone drone : station.drones()) {
                droneInsert.setString(1, drone.id().toString());
                droneInsert.setString(2, drone.name());
                droneInsert.setString(3, station.id().toString());
                droneInsert.setInt(4, drone.position().x());
                droneInsert.setInt(5, drone.position().y());
                droneInsert.setString(6, drone.mode().name());
                droneInsert.addBatch();
            }
            droneInsert.executeBatch();
        }
    }

    private void saveParticipation(
            Connection connection,
            long missionId,
            MissionStationAssignment assignment) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO mission_deployment_station
                    (mission_id, station_id, hierarchy_position)
                VALUES (?, ?, ?)
                """)) {
            statement.setLong(1, missionId);
            statement.setString(2, assignment.station().id().toString());
            statement.setInt(3, assignment.hierarchyPosition());
            statement.executeUpdate();
        }
    }

    private Mission readMission(ResultSet resultSet) throws SQLException {
        return new Mission(resultSet.getLong("id"),
                resultSet.getString("name"),
                resultSet.getString("objective"));
    }

    private List<MissionStationAssignment> readAssignments(
            Connection connection,
            long missionId) throws SQLException {
        String sql = """
                SELECT s.id, s.name, s.type, s.x, s.y, mds.hierarchy_position
                FROM mission_deployment_station mds
                JOIN station s ON s.id = mds.station_id
                WHERE mds.mission_id = ?
                ORDER BY mds.hierarchy_position
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, missionId);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<MissionStationAssignment> assignments = new ArrayList<>();
                while (resultSet.next()) {
                    Station station = readStation(connection, resultSet);
                    assignments.add(new MissionStationAssignment(
                            station, resultSet.getInt("hierarchy_position")));
                }
                return List.copyOf(assignments);
            }
        }
    }

    private Station readStation(Connection connection, ResultSet resultSet) throws SQLException {
        UUID id = UUID.fromString(resultSet.getString("id"));
        String name = resultSet.getString("name");
        StationType type = StationType.valueOf(resultSet.getString("type"));
        MapPosition position = new MapPosition(resultSet.getInt("x"), resultSet.getInt("y"));
        return switch (type) {
            case CENTRAL -> new CentralStation(id, name, position);
            case SENSOR -> readSensorStation(connection, id, name, position);
        };
    }

    private SensorStation readSensorStation(
            Connection connection,
            UUID stationId,
            String name,
            MapPosition position) throws SQLException {
        String configSql = "SELECT jammer_mode FROM sensor_station_configuration WHERE station_id = ?";
        JammerMode jammerMode = JammerMode.AUTOMATIC;
        try (PreparedStatement statement = connection.prepareStatement(configSql)) {
            statement.setString(1, stationId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    jammerMode = JammerMode.valueOf(resultSet.getString("jammer_mode"));
                }
            }
        }

        List<RfReceiver> receivers = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT id, center_frequency_mhz FROM rf_receiver
                WHERE station_id = ? ORDER BY receiver_order
                """)) {
            statement.setString(1, stationId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    receivers.add(new RfReceiver(
                            UUID.fromString(resultSet.getString("id")),
                            resultSet.getDouble("center_frequency_mhz")));
                }
            }
        }

        List<Drone> drones = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT id, name, x, y, mode FROM drone
                WHERE owner_station_id = ? ORDER BY name
                """)) {
            statement.setString(1, stationId.toString());
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    drones.add(new Drone(
                            UUID.fromString(resultSet.getString("id")),
                            resultSet.getString("name"),
                            stationId,
                            new MapPosition(resultSet.getInt("x"), resultSet.getInt("y")),
                            DroneMode.valueOf(resultSet.getString("mode"))));
                }
            }
        }

        return new SensorStation(stationId, name, position, receivers, jammerMode, drones);
    }

    private void rollback(Connection connection, Exception originalException) {
        try {
            connection.rollback();
        } catch (SQLException rollbackException) {
            originalException.addSuppressed(rollbackException);
        }
    }
}
