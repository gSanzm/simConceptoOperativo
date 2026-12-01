package com.sigedes.simconceptooperativo.domain.model;

public record MapPosition(int x, int y) {
    public MapPosition {
        if (x < 0 || y < 0) {
            throw new IllegalArgumentException("Las coordenadas no pueden ser negativas.");
        }
    }
}
