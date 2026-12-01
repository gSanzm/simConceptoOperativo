package com.sigedes.simconceptooperativo.domain.model;

import java.util.UUID;
import java.util.HashSet;
import java.util.List;

public final class SensorStation extends Station {
    public static final int MAX_DRONES = 2;

    private final List<RfReceiver> receivers;
    private final JammerMode jammerMode;
    private final List<Drone> drones;

    public SensorStation(UUID id, String name, MapPosition position) {
        this(id, name, position, List.of(), JammerMode.AUTOMATIC, List.of());
    }

    public SensorStation(
            UUID id,
            String name,
            MapPosition position,
            List<RfReceiver> receivers,
            JammerMode jammerMode,
            List<Drone> drones) {
        super(id, name, position);
        this.receivers = List.copyOf(receivers);
        this.jammerMode = java.util.Objects.requireNonNull(jammerMode, "jammerMode");
        this.drones = List.copyOf(drones);
        if (this.drones.size() > MAX_DRONES) {
            throw new IllegalArgumentException(
                    "Una estación sensora no puede tener más de " + MAX_DRONES + " drones.");
        }
        if (this.drones.stream().anyMatch(drone -> !drone.ownerSensorStationId().equals(id))) {
            throw new IllegalArgumentException("El dron debe pertenecer a esta estación sensora.");
        }
        if (new HashSet<>(this.drones.stream().map(Drone::id).toList()).size() != this.drones.size()) {
            throw new IllegalArgumentException("Los identificadores de los drones deben ser únicos.");
        }
        if (new HashSet<>(this.receivers.stream().map(RfReceiver::id).toList()).size()
                != this.receivers.size()) {
            throw new IllegalArgumentException("Los identificadores de los receptores RF deben ser únicos.");
        }
    }

    @Override
    public StationType type() {
        return StationType.SENSOR;
    }

    public List<RfReceiver> receivers() {
        return receivers;
    }

    public JammerMode jammerMode() {
        return jammerMode;
    }

    public List<Drone> drones() {
        return drones;
    }

    @Override
    public SensorStation moveTo(MapPosition newPosition) {
        return new SensorStation(id(), name(), newPosition, receivers, jammerMode, drones);
    }
}
