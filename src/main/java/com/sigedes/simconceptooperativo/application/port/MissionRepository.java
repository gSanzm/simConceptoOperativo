package com.sigedes.simconceptooperativo.application.port;

import com.sigedes.simconceptooperativo.domain.model.MissionDeployment;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MissionRepository {
    MissionDeployment save(MissionDeployment deployment);

    Optional<MissionDeployment> findById(long missionId);

    List<MissionDeployment> findAll();

    boolean stationExists(UUID stationId);
}
