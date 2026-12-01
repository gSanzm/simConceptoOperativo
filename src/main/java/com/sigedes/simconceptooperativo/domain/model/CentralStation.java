package com.sigedes.simconceptooperativo.domain.model;

import java.util.UUID;

public final class CentralStation extends Station {
    public CentralStation(UUID id, String name, MapPosition position) {
        super(id, name, position);
    }

    @Override
    public StationType type() {
        return StationType.CENTRAL;
    }

    @Override
    public CentralStation moveTo(MapPosition newPosition) {
        return new CentralStation(id(), name(), newPosition);
    }
}
