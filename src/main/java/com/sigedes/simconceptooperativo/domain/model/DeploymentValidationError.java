package com.sigedes.simconceptooperativo.domain.model;

import java.util.Objects;

public record DeploymentValidationError(String code, String message) {
    public DeploymentValidationError {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(message, "message");
    }
}
