package com.sigedes.simconceptooperativo.ui;

import com.sigedes.simconceptooperativo.application.MissionService;
import com.sigedes.simconceptooperativo.domain.model.Drone;
import com.sigedes.simconceptooperativo.domain.model.DroneMode;
import com.sigedes.simconceptooperativo.domain.model.JammerMode;
import com.sigedes.simconceptooperativo.domain.model.MapPosition;
import com.sigedes.simconceptooperativo.domain.model.MissionDeployment;
import com.sigedes.simconceptooperativo.domain.model.MissionStationAssignment;
import com.sigedes.simconceptooperativo.domain.model.SensorStation;
import com.sigedes.simconceptooperativo.domain.model.Station;
import com.sigedes.simconceptooperativo.domain.model.StationType;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;
import javafx.geometry.Insets;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.input.KeyCode;

import java.util.UUID;

public final class MissionMapView extends BorderPane {
    private static final Color GRID_COLOR = Color.web("#d9e0e8");

    private final WorldMap map;
    private final MapViewport viewport;
    private final MissionService missions;
    private final Runnable onHome;
    private final Canvas mapCanvas;
    private final Label details = new Label("Selecciona una unidad en el mapa para consultar sus datos.");
    private final Label status = new Label();
    private MissionDeployment deployment;
    private UUID selectedStationId;
    private UUID selectedDroneId;

    public MissionMapView(
            WorldMap map,
            MissionDeployment deployment,
            MissionService deployments,
            Runnable onHome) {
        this.map = map;
        this.viewport = new MapViewport(map);
        this.mapCanvas = new Canvas(viewport.widthPixels(), viewport.heightPixels());
        this.deployment = deployment;
        this.missions = deployments;
        this.onHome = onHome;
        buildLayout();
        drawMap();
    }

    private void buildLayout() {
        setStyle("-fx-font-family: 'Segoe UI'; -fx-background-color: #f5f7fa;");
        setPadding(new Insets(16));

        Label title = new Label(deployment.mission().name());
        title.setStyle("-fx-font-size: 21px; -fx-font-weight: bold;");
        Label objective = new Label(deployment.mission().objective());
        objective.setWrapText(true);
        objective.setStyle("-fx-text-fill: #596579;");
        Button home = new Button("Inicio");
        home.setOnAction(event -> onHome.run());
        Button cancelSelection = new Button("Cancelar selección (Esc)");
        cancelSelection.setOnAction(event -> clearSelection());
        VBox heading = new VBox(4, title, objective);
        HBox top = new HBox(12, heading, cancelSelection, home);
        top.setPadding(new Insets(0, 0, 12, 0));
        HBox.setHgrow(heading, Priority.ALWAYS);
        setTop(top);

        ScrollPane mapContainer = new ScrollPane(mapCanvas);
        mapContainer.setFitToWidth(false);
        mapContainer.setFitToHeight(false);
        mapContainer.setPannable(false);
        mapContainer.setStyle("-fx-background-color: white; -fx-border-color: #cbd4df;");
        mapCanvas.setOnMouseClicked(event -> handleMapClick(event.getX(), event.getY()));
        HBox.setHgrow(mapContainer, Priority.ALWAYS);
        setFocusTraversable(true);
        setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                clearSelection();
                event.consume();
            }
        });

        Label detailsHeading = new Label("Unidad seleccionada");
        detailsHeading.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        details.setWrapText(true);
        details.setMinHeight(120);
        details.setStyle("-fx-padding: 10px; -fx-background-color: white; -fx-border-color: #cbd4df;");
        Label legend = new Label("● Central    ■ Sensora    ▲ Dron");
        legend.setStyle("-fx-text-fill: #596579;");
        VBox information = new VBox(12, detailsHeading, details, legend);
        information.setPrefWidth(290);
        information.setPadding(new Insets(0, 0, 0, 16));
        HBox content = new HBox(mapContainer, information);
        HBox.setHgrow(mapContainer, Priority.ALWAYS);
        setCenter(content);

        status.setPadding(new Insets(10, 0, 0, 0));
        status.setStyle("-fx-text-fill: #596579;");
        setBottom(status);
    }

    private void handleMapClick(double mouseX, double mouseY) {
        requestFocus();
        var position = viewport.viewToMap(mouseX, mouseY);
        if (position.isEmpty()) {
            status.setText("La posición está fuera de los límites del mapa.");
            return;
        }

        MapPosition destination = position.get();
        if (selectedStationId == null) {
            if (selectResourceAt(destination)) {
                drawMap();
                return;
            }
            selectedDroneId = null;
            details.setText("Selecciona una estación para moverla. Pulsa Esc para cancelar la selección.");
            status.setText("No hay una unidad en esa posición.");
            drawMap();
            return;
        }

        if (selectOtherStationAt(destination)) {
            drawMap();
            return;
        }
        moveSelectedStation(destination);
    }

    private boolean selectOtherStationAt(MapPosition position) {
        for (MissionStationAssignment assignment : deployment.stationAssignments()) {
            Station station = assignment.station();
            if (!station.id().equals(selectedStationId) && station.position().equals(position)) {
                selectedStationId = station.id();
                selectedDroneId = null;
                showStationDetails(assignment);
                status.setText("Estación seleccionada.");
                return true;
            }
        }
        return false;
    }

    private boolean selectResourceAt(MapPosition position) {
        for (MissionStationAssignment assignment : deployment.stationAssignments()) {
            Station station = assignment.station();
            if (station.position().equals(position)) {
                selectedStationId = station.id();
                selectedDroneId = null;
                showStationDetails(assignment);
                status.setText("Estación seleccionada.");
                return true;
            }
            if (station instanceof SensorStation sensorStation) {
                for (Drone drone : sensorStation.drones()) {
                    if (drone.position().equals(position)) {
                        selectedStationId = null;
                        selectedDroneId = drone.id();
                        showDroneDetails(drone, sensorStation);
                        status.setText("Dron seleccionado.");
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void moveSelectedStation(MapPosition position) {
        var result = missions.moveStation(deployment.mission().id(), selectedStationId, position);
        status.setText(result.message());
        if (result.moved()) {
            deployment = result.deployment().orElseThrow();
            deployment.stationAssignments().stream()
                    .filter(assignment -> assignment.station().id().equals(selectedStationId))
                    .findFirst()
                    .ifPresent(this::showStationDetails);
            drawMap();
        }
    }

    private void showStationDetails(MissionStationAssignment assignment) {
        Station station = assignment.station();
        StringBuilder text = new StringBuilder()
                .append("ID: ").append(station.id())
                .append("\n")
                .append("Nombre: ").append(station.name())
                .append("\nTipo: ").append(station.type() == StationType.CENTRAL ? "Estación central" : "Estación sensora")
                .append("\nCoordenadas: (").append(station.position().x()).append(", ")
                .append(station.position().y()).append(')')
                .append("\nMisión: ").append(deployment.mission().name())
                .append("\nOrden jerárquico: ").append(assignment.hierarchyPosition());
        if (station instanceof SensorStation sensorStation) {
            text.append("\nJammer: ").append(sensorStation.jammerMode() == JammerMode.AUTOMATIC
                            ? "Automático" : "Manual")
                    .append("\nReceptores RF:");
            for (int index = 0; index < sensorStation.receivers().size(); index++) {
                var receiver = sensorStation.receivers().get(index);
                text.append("\n  ").append(index + 1).append(": ")
                        .append(receiver.centerFrequencyMhz()).append(" MHz (")
                        .append(receiver.minimumFrequencyMhz()).append("-")
                        .append(receiver.maximumFrequencyMhz()).append(" MHz)");
            }
            text.append("\nDrones asociados: ").append(sensorStation.drones().size());
        }
        details.setText(text.toString());
    }

    private void showDroneDetails(Drone drone, SensorStation owner) {
        details.setText("Nombre: " + drone.name()
                + "\nTipo: Dron sensor"
                + "\nCoordenadas: (" + drone.position().x() + ", " + drone.position().y() + ")"
                + "\nMisión: " + deployment.mission().name()
                + "\nEstación propietaria: " + owner.name()
                + "\nModo de operación: "
                + (drone.mode() == DroneMode.ESCLAVO
                ? "Esclavo" : "Independiente"));
    }

    private void drawMap() {
        GraphicsContext graphics = mapCanvas.getGraphicsContext2D();
        graphics.setFill(Color.WHITE);
        graphics.fillRect(0, 0, viewport.widthPixels(), viewport.heightPixels());
        double cell = viewport.cellSizePixels();
        graphics.setFill(Color.web("#f5f7fa"));
        graphics.fillRect(0, 0, viewport.widthPixels(), viewport.heightPixels());
        graphics.setStroke(GRID_COLOR);
        graphics.setLineWidth(0.5);
        for (int x = 0; x <= map.width(); x++) {
            double lineX = x * cell;
            graphics.strokeLine(lineX, 0, lineX, viewport.heightPixels());
        }
        for (int y = 0; y <= map.height(); y++) {
            double lineY = y * cell;
            graphics.strokeLine(0, lineY, viewport.widthPixels(), lineY);
        }

        for (MissionStationAssignment assignment : deployment.stationAssignments()) {
            Station station = assignment.station();
            drawStation(graphics, station, cell);
            if (station instanceof SensorStation sensorStation) {
                for (Drone drone : sensorStation.drones()) {
                    drawDrone(graphics, drone, cell);
                }
            }
        }
    }

    private void drawStation(
            GraphicsContext graphics,
            Station station,
            double cell) {
        MapPoint center = viewport.mapToView(station.position());
        double centerX = center.x();
        double centerY = center.y();
        double size = Math.max(4, Math.min(9, cell * 0.38));
        boolean selected = station.id().equals(selectedStationId);
        graphics.setFill(station.type() == StationType.CENTRAL
                ? Color.web("#2366c2") : Color.web("#23845c"));
        if (station.type() == StationType.CENTRAL) {
            graphics.fillOval(centerX - size, centerY - size, size * 2, size * 2);
        } else {
            graphics.fillRect(centerX - size, centerY - size, size * 2, size * 2);
        }
        if (selected) {
            graphics.setStroke(Color.web("#172b4d"));
            graphics.setLineWidth(2);
            graphics.strokeOval(centerX - size - 2, centerY - size - 2,
                    (size + 2) * 2, (size + 2) * 2);
        }
    }

    private void drawDrone(
            GraphicsContext graphics,
            Drone drone,
            double cell) {
        MapPoint center = viewport.mapToView(drone.position());
        double centerX = center.x();
        double centerY = center.y();
        double size = Math.max(4, Math.min(8, cell * 0.35));
        graphics.setFill(Color.web("#bd4b36"));
        graphics.fillPolygon(
                new double[]{centerX, centerX - size, centerX + size},
                new double[]{centerY - size, centerY + size, centerY + size},
                3);
        if (drone.id().equals(selectedDroneId)) {
            graphics.setStroke(Color.web("#172b4d"));
            graphics.setLineWidth(2);
            graphics.strokeOval(centerX - size - 2, centerY - size - 2,
                    (size + 2) * 2, (size + 2) * 2);
        }
    }

    private void clearSelection() {
        selectedStationId = null;
        selectedDroneId = null;
        details.setText("Selecciona una unidad en el mapa para consultar sus datos.");
        status.setText("Selección cancelada.");
        drawMap();
    }
}
