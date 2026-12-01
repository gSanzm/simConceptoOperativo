package com.sigedes.simconceptooperativo.domain.model;

import java.util.List;
import java.util.Objects;

public record MissionDeployment(Mission mission, List<MissionStationAssignment> stationAssignments) {
    public MissionDeployment {
        Objects.requireNonNull(mission, "mission");
        stationAssignments = List.copyOf(Objects.requireNonNull(stationAssignments, "stationAssignments"));
    }
}
