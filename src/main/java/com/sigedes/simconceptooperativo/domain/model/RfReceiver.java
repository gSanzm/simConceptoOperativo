package com.sigedes.simconceptooperativo.domain.model;

import java.util.Objects;
import java.util.UUID;

public record RfReceiver(UUID id, double centerFrequencyMhz) {
    public static final double INSTANTANEOUS_BANDWIDTH_MHZ = 40.0;

    public RfReceiver {
        Objects.requireNonNull(id, "id");
        if (!Double.isFinite(centerFrequencyMhz) || centerFrequencyMhz <= 0) {
            throw new IllegalArgumentException("La frecuencia central debe ser un valor numérico positivo.");
        }
    }

    public double minimumFrequencyMhz() {
        return centerFrequencyMhz - INSTANTANEOUS_BANDWIDTH_MHZ / 2;
    }

    public double maximumFrequencyMhz() {
        return centerFrequencyMhz + INSTANTANEOUS_BANDWIDTH_MHZ / 2;
    }
}
