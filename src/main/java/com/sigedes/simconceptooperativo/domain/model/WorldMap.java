package com.sigedes.simconceptooperativo.domain.model;

public record WorldMap(int width, int height) {
    public static final int DEFAULT_SIZE = 64;

    public WorldMap {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException("El mapa debe tener dimensiones positivas.");
        }
    }

    public static WorldMap createDefault() {
        return new WorldMap(DEFAULT_SIZE, DEFAULT_SIZE);
    }

    public boolean contains(MapPosition position) {
        return position.x() < width && position.y() < height;
    }
}
