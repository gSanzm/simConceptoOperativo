package com.sigedes.simconceptooperativo.ui;

import com.sigedes.simconceptooperativo.application.MissionService;
import com.sigedes.simconceptooperativo.domain.model.CentralStation;
import com.sigedes.simconceptooperativo.domain.model.Drone;
import com.sigedes.simconceptooperativo.domain.model.DroneMode;
import com.sigedes.simconceptooperativo.domain.model.JammerMode;
import com.sigedes.simconceptooperativo.domain.model.MapPosition;
import com.sigedes.simconceptooperativo.domain.model.Mission;
import com.sigedes.simconceptooperativo.domain.model.MissionDeployment;
import com.sigedes.simconceptooperativo.domain.model.MissionStationAssignment;
import com.sigedes.simconceptooperativo.domain.model.RfReceiver;
import com.sigedes.simconceptooperativo.domain.model.SensorStation;
import com.sigedes.simconceptooperativo.domain.model.Station;
import com.sigedes.simconceptooperativo.domain.model.StationType;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class MissionCreationController {
    private final MissionService deployments;

    public MissionCreationController(MissionService deployments) {
        this.deployments = deployments;
    }

    public MissionDeployment save(String name, String objective, List<StationForm> forms) {
        Mission mission = Mission.draft(name, objective);
        List<MissionStationAssignment> assignments = new ArrayList<>();
        for (StationForm form : forms) {
            UUID stationId = UUID.randomUUID();
            MapPosition stationPosition = new MapPosition(
                    parseInteger(form.x(), "X de " + form.name()),
                    parseInteger(form.y(), "Y de " + form.name()));
            Station station;
            if (form.type() == StationType.CENTRAL) {
                station = new CentralStation(stationId, form.name(), stationPosition);
            } else {
                station = createSensorStation(form, stationId, stationPosition);
            }
            int hierarchyPosition = parseInteger(form.hierarchyPosition(),
                    "Posición jerárquica de " + form.name());
            assignments.add(new MissionStationAssignment(station, hierarchyPosition));
        }

        return deployments.save(new MissionDeployment(mission, assignments));
    }

    private SensorStation createSensorStation(
            StationForm form,
            UUID stationId,
            MapPosition stationPosition) {
        List<RfReceiver> receivers = new ArrayList<>();
        for (String frequency : form.receiverFrequenciesMhz()) {
            receivers.add(new RfReceiver(UUID.randomUUID(),
                    parseDecimal(frequency, "La frecuencia central debe ser un valor numérico válido.")));
        }

        List<Drone> drones = new ArrayList<>();
        for (DroneForm droneForm : form.drones()) {
            drones.add(new Drone(
                    UUID.randomUUID(),
                    droneForm.name(),
                    stationId,
                    new MapPosition(
                            parseInteger(droneForm.x(), "X de " + droneForm.name()),
                            parseInteger(droneForm.y(), "Y de " + droneForm.name())),
                    droneForm.mode()));
        }
        return new SensorStation(
                stationId, form.name(), stationPosition, receivers, form.jammerMode(), drones);
    }

    private int parseInteger(String value, String fieldName) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw new InvalidMissionFormException(
                    fieldName + " debe ser un número entero válido.", exception);
        }
    }

    private double parseDecimal(String value, String errorMessage) {
        try {
            return Double.parseDouble(value.trim().replace(',', '.'));
        } catch (NumberFormatException exception) {
            throw new InvalidMissionFormException(errorMessage, exception);
        }
    }

    public record StationForm(
            StationType type,
            String name,
            String x,
            String y,
            String hierarchyPosition,
            List<String> receiverFrequenciesMhz,
            JammerMode jammerMode,
            List<DroneForm> drones) {
        public StationForm {
            receiverFrequenciesMhz = List.copyOf(receiverFrequenciesMhz);
            drones = List.copyOf(drones);
        }
    }

    public record DroneForm(String name, String x, String y, DroneMode mode) {
    }
}
