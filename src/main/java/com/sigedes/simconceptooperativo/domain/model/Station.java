package com.sigedes.simconceptooperativo.domain.model;

import java.util.Objects;
import java.util.UUID;

public abstract class Station {
    private final UUID id;
    private final String name;
    private final MapPosition position;

    protected Station(UUID id, String name, MapPosition position) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = requireText(name, "El nombre de la estación es obligatorio.");
        this.position = Objects.requireNonNull(position, "position");
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public MapPosition position() {
        return position;
    }

    public abstract StationType type();

    public abstract Station moveTo(MapPosition newPosition);

    protected String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
