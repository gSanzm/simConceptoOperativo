package com.sigedes.simconceptooperativo.domain.model;

public record Mission(Long id, String name, String objective) {
    public Mission {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El identificador de misión debe ser positivo.");
        }
        name = requireText(name, "El nombre de la misión es obligatorio.");
        objective = requireText(objective, "La descripción del objetivo es obligatoria.");
    }

    public static Mission draft(String name, String objective) {
        return new Mission(null, name, objective);
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
