package com.sigedes.simconceptooperativo.ui;

import com.sigedes.simconceptooperativo.domain.model.MapPosition;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;

import java.util.Objects;
import java.util.Optional;

public final class MapViewport {
    public static final double CELL_SIZE_PIXELS = 8.0;

    private final WorldMap map;
    private final double cellSize;

    public MapViewport(WorldMap map) {
        this(map, CELL_SIZE_PIXELS);
    }

    MapViewport(WorldMap map, double cellSize) {
        this.map = Objects.requireNonNull(map, "map");
        if (!Double.isFinite(cellSize) || cellSize <= 0) {
            throw new IllegalArgumentException("El tamaño de celda debe ser positivo.");
        }
        this.cellSize = cellSize;
    }

    public double widthPixels() {
        return map.width() * cellSize;
    }

    public double heightPixels() {
        return map.height() * cellSize;
    }

    public double cellSizePixels() {
        return cellSize;
    }

    public MapPoint mapToView(MapPosition position) {
        if (!map.contains(position)) {
            throw new IllegalArgumentException("La posición está fuera de los límites del mapa.");
        }
        return new MapPoint((position.x() + 0.5) * cellSize,
                (position.y() + 0.5) * cellSize);
    }

    public Optional<MapPosition> viewToMap(double pixelX, double pixelY) {
        if (!Double.isFinite(pixelX) || !Double.isFinite(pixelY)
                || pixelX < 0 || pixelY < 0
                || pixelX >= widthPixels() || pixelY >= heightPixels()) {
            return Optional.empty();
        }
        return Optional.of(new MapPosition(
                (int) Math.floor(pixelX / cellSize),
                (int) Math.floor(pixelY / cellSize)));
    }
}
