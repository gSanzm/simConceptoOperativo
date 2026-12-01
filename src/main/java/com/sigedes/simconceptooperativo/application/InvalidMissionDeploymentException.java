package com.sigedes.simconceptooperativo.application;

import com.sigedes.simconceptooperativo.domain.model.DeploymentValidationError;

import java.util.List;

public final class InvalidMissionDeploymentException extends RuntimeException {
    private final List<DeploymentValidationError> errors;

    public InvalidMissionDeploymentException(List<DeploymentValidationError> errors) {
        super(errors.stream()
                .map(DeploymentValidationError::message)
                .reduce((first, second) -> first + System.lineSeparator() + second)
                .orElse("La configuración de la misión no es válida."));
        this.errors = List.copyOf(errors);
    }

    public List<DeploymentValidationError> errors() {
        return errors;
    }
}
