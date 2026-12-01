package com.sigedes.simconceptooperativo.domain.model;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeploymentValidatorTest {
    private final DeploymentValidator validator = new DeploymentValidator();
    private final WorldMap map = WorldMap.createDefault();

    @Test
    void acceptsMissionWithCentralAndTwoSensorStations() {
        MissionDeployment deployment = deployment(
                central("Central 1", new MapPosition(1, 1), 1),
                sensor("Sensora 1", new MapPosition(5, 5), 2),
                sensor("Sensora 2", new MapPosition(10, 10), 3));

        assertTrue(validator.validate(deployment, map).isEmpty());
    }

    @Test
    void rejectsMissionWithoutCentralStation() {
        MissionDeployment deployment = deployment(
                sensor("Sensora 1", new MapPosition(5, 5), 1),
                sensor("Sensora 2", new MapPosition(10, 10), 2));

        assertContainsError(deployment, "mission.central.required");
    }

    @Test
    void rejectsMissionWithFewerThanTwoSensorStations() {
        MissionDeployment deployment = deployment(
                central("Central 1", new MapPosition(1, 1), 1),
                sensor("Sensora 1", new MapPosition(5, 5), 2));

        assertContainsError(deployment, "mission.sensor.minimum");
    }

    @Test
    void rejectsDuplicateHierarchyPositions() {
        MissionDeployment deployment = deployment(
                central("Central 1", new MapPosition(1, 1), 1),
                sensor("Sensora 1", new MapPosition(5, 5), 1),
                sensor("Sensora 2", new MapPosition(10, 10), 3));

        assertContainsError(deployment, "mission.hierarchy.duplicate");
    }

    @Test
    void acceptsMapCornerAndRejectsPositionsOutsideMap() {
        MissionDeployment valid = deployment(
                central("Central 1", new MapPosition(0, 0), 1),
                sensor("Sensora 1", new MapPosition(63, 0), 2),
                sensor("Sensora 2", new MapPosition(0, 63), 3));
        MissionDeployment invalid = deployment(
                central("Central 1", new MapPosition(64, 0), 1),
                sensor("Sensora 1", new MapPosition(63, 0), 2),
                sensor("Sensora 2", new MapPosition(0, 63), 3));

        assertTrue(validator.validate(valid, map).isEmpty());
        assertContainsError(invalid, "map.position.out.of.bounds");
    }

    @Test
    void rejectsTwoResourcesInSameCell() {
        MissionDeployment deployment = deployment(
                central("Central 1", new MapPosition(4, 4), 1),
                sensor("Sensora 1", new MapPosition(4, 4), 2),
                sensor("Sensora 2", new MapPosition(10, 10), 3));

        assertContainsError(deployment, "map.position.occupied");
    }

    @Test
    void rejectsDroneSharingPositionWithItsStation() {
        SensorStation station = sensorWithDrones(List.of(
                drone(null, "Dron 1", new MapPosition(10, 10), DroneMode.INDEPENDIENTE)));
        MissionDeployment deployment = deployment(
                central("Central 1", new MapPosition(1, 1), 1),
                new MissionStationAssignment(station, 2),
                sensor("Sensora 2", new MapPosition(20, 20), 3));

        assertContainsError(deployment, "map.position.occupied");
    }

    @Test
    void rejectsTwoDronesSharingPosition() {
        SensorStation station = sensorWithDrones(List.of(
                drone(null, "Dron 1", new MapPosition(12, 12), DroneMode.INDEPENDIENTE),
                drone(null, "Dron 2", new MapPosition(12, 12), DroneMode.INDEPENDIENTE)));
        MissionDeployment deployment = deployment(
                central("Central 1", new MapPosition(1, 1), 1),
                new MissionStationAssignment(station, 2),
                sensor("Sensora 2", new MapPosition(20, 20), 3));

        assertContainsError(deployment, "map.position.occupied");
    }

    @Test
    void acceptsSensorStationWithZeroOneOrTwoDrones() {
        for (int droneCount = 0; droneCount <= SensorStation.MAX_DRONES; droneCount++) {
            SensorStation station = sensorWithDrones(droneCount);
            assertEquals(droneCount, station.drones().size());
        }
    }

    @Test
    void rejectsThirdDroneAtSensorStation() {
        UUID stationId = UUID.randomUUID();
        List<Drone> drones = List.of(
                drone(stationId, "Dron 1", new MapPosition(2, 1), DroneMode.ESCLAVO),
                drone(stationId, "Dron 2", new MapPosition(1, 2), DroneMode.ESCLAVO),
                drone(stationId, "Dron 3", new MapPosition(2, 2), DroneMode.ESCLAVO));

        assertThrows(IllegalArgumentException.class, () -> new SensorStation(
                stationId, "Sensora", new MapPosition(1, 1), receivers(),
                JammerMode.AUTOMATIC, drones));
    }

    @Test
    void validatesInitialSlaveDroneAdjacencyIncludingDiagonal() {
        SensorStation station = sensorWithDrones(List.of(
                drone(null, "Dron diagonal", new MapPosition(11, 11), DroneMode.ESCLAVO)));
        MissionDeployment valid = deployment(
                central("Central 1", new MapPosition(1, 1), 1),
                new MissionStationAssignment(station, 2),
                sensor("Sensora 2", new MapPosition(20, 20), 3));
        SensorStation isolatedStation = sensorWithDrones(List.of(
                drone(null, "Dron lejano", new MapPosition(13, 11), DroneMode.ESCLAVO)));
        MissionDeployment invalid = deployment(
                central("Central 1", new MapPosition(1, 1), 1),
                new MissionStationAssignment(isolatedStation, 2),
                sensor("Sensora 2", new MapPosition(20, 20), 3));

        assertTrue(validator.validate(valid, map).isEmpty());
        assertContainsError(invalid, "drone.slave.position");
    }

    @Test
    void acceptsIndependentDroneAwayFromOwnerStation() {
        SensorStation station = sensorWithDrones(List.of(
                drone(null, "Dron independiente", new MapPosition(15, 15), DroneMode.INDEPENDIENTE)));
        MissionDeployment deployment = deployment(
                central("Central 1", new MapPosition(1, 1), 1),
                new MissionStationAssignment(station, 2),
                sensor("Sensora 2", new MapPosition(20, 20), 3));

        assertTrue(validator.validate(deployment, map).isEmpty());
    }

    @Test
    void calculatesReceiverRangeFromSingleBandwidthConstant() {
        RfReceiver receiver = new RfReceiver(UUID.randomUUID(), 100);

        assertEquals(80, receiver.minimumFrequencyMhz());
        assertEquals(120, receiver.maximumFrequencyMhz());
    }

    private MissionDeployment deployment(MissionStationAssignment... assignments) {
        return new MissionDeployment(
                Mission.draft("Misión de prueba", "Objetivo de prueba"),
                List.of(assignments));
    }

    private MissionStationAssignment central(String name, MapPosition position, int hierarchy) {
        return new MissionStationAssignment(
                new CentralStation(UUID.randomUUID(), name, position), hierarchy);
    }

    private MissionStationAssignment sensor(String name, MapPosition position, int hierarchy) {
        return new MissionStationAssignment(
                sensorStation(UUID.randomUUID(), name, position, List.of()), hierarchy);
    }

    private SensorStation sensorWithDrones(int count) {
        UUID stationId = UUID.randomUUID();
        List<Drone> drones = switch (count) {
            case 0 -> List.of();
            case 1 -> List.of(drone(stationId, "Dron 1", new MapPosition(2, 1), DroneMode.ESCLAVO));
            case 2 -> List.of(
                    drone(stationId, "Dron 1", new MapPosition(2, 1), DroneMode.ESCLAVO),
                    drone(stationId, "Dron 2", new MapPosition(1, 2), DroneMode.ESCLAVO));
            default -> throw new IllegalArgumentException("Unsupported drone count");
        };
        return sensorStation(stationId, "Sensora", new MapPosition(1, 1), drones);
    }

    private SensorStation sensorWithDrones(List<Drone> drones) {
        UUID stationId = UUID.randomUUID();
        List<Drone> ownedDrones = drones.stream()
                .map(item -> drone(stationId, item.name(), item.position(), item.mode()))
                .toList();
        return sensorStation(stationId, "Sensora", new MapPosition(10, 10), ownedDrones);
    }

    private SensorStation sensorStation(
            UUID id,
            String name,
            MapPosition position,
            List<Drone> drones) {
        return new SensorStation(id, name, position, receivers(), JammerMode.AUTOMATIC, drones);
    }

    private List<RfReceiver> receivers() {
        return List.of(
                new RfReceiver(UUID.randomUUID(), 100),
                new RfReceiver(UUID.randomUUID(), 200));
    }

    private Drone drone(UUID stationId, String name, MapPosition position, DroneMode mode) {
        UUID ownerId = stationId == null ? UUID.randomUUID() : stationId;
        return new Drone(UUID.randomUUID(), name, ownerId, position, mode);
    }

    private void assertContainsError(MissionDeployment deployment, String code) {
        assertFalse(validator.validate(deployment, map).stream()
                .noneMatch(error -> error.code().equals(code)));
    }
}
