package com.sigedes.simconceptooperativo.ui;

import com.sigedes.simconceptooperativo.application.InvalidMissionDeploymentException;
import com.sigedes.simconceptooperativo.domain.model.DroneMode;
import com.sigedes.simconceptooperativo.domain.model.JammerMode;
import com.sigedes.simconceptooperativo.domain.model.MissionDeployment;
import com.sigedes.simconceptooperativo.domain.model.SensorStation;
import com.sigedes.simconceptooperativo.domain.model.StationType;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class MissionCreationView extends BorderPane {
    private final MissionCreationController controller;
    private final Consumer<MissionDeployment> onSaved;
    private final Runnable onCancel;

    private final TextField missionName = new TextField();
    private final TextArea missionObjective = new TextArea();
    private final TextField centralCount = new TextField("1");
    private final TextField sensorCount = new TextField("2");
    private final VBox stationForms = new VBox(12);
    private final List<StationFormPane> generatedForms = new ArrayList<>();
    private boolean formsGenerated;
    private int generatedCentralCount;
    private int generatedSensorCount;

    public MissionCreationView(
            MissionCreationController controller,
            Consumer<MissionDeployment> onSaved,
            Runnable onCancel) {
        this.controller = controller;
        this.onSaved = onSaved;
        this.onCancel = onCancel;
        buildLayout();
    }

    private void buildLayout() {
        setStyle("-fx-font-family: 'Segoe UI'; -fx-background-color: #f5f7fa;");
        setPadding(new Insets(16));

        Label title = new Label("Crear misión");
        title.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");
        Button cancel = new Button("Volver");
        cancel.setOnAction(event -> onCancel.run());
        HBox heading = new HBox(12, title, cancel);
        heading.setPadding(new Insets(0, 0, 12, 0));
        setTop(heading);

        missionObjective.setPrefRowCount(3);
        GridPane generalForm = new GridPane();
        generalForm.setHgap(10);
        generalForm.setVgap(8);
        generalForm.addRow(0, new Label("Nombre de la misión"), missionName);
        generalForm.addRow(1, new Label("Descripción del objetivo"), missionObjective);
        GridPane.setHgrow(missionName, Priority.ALWAYS);
        GridPane.setHgrow(missionObjective, Priority.ALWAYS);
        generalForm.setMaxWidth(Double.MAX_VALUE);

        Button configureButton = new Button("Configurar estaciones");
        configureButton.setOnAction(event -> generateStationForms());
        GridPane counts = new GridPane();
        counts.setHgap(10);
        counts.setVgap(8);
        counts.addRow(0, new Label("Estaciones centrales"), centralCount);
        counts.addRow(1, new Label("Estaciones sensoras"), sensorCount);

        VBox content = new VBox(16,
                section("Datos generales"), generalForm,
                section("Selección de medios"), counts, configureButton,
                stationForms, buildFooter());
        content.setPadding(new Insets(8));
        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: #f5f7fa; -fx-background-color: #f5f7fa;");
        setCenter(scrollPane);
    }

    private HBox buildFooter() {
        Button save = new Button("Validar y guardar misión");
        save.setDefaultButton(true);
        save.setOnAction(event -> saveMission());
        HBox footer = new HBox(save);
        footer.setPadding(new Insets(8, 0, 4, 0));
        return footer;
    }

    private void generateStationForms() {
        try {
            int centralTotal = parseCount(centralCount.getText(), "centrales");
            int sensorTotal = parseCount(sensorCount.getText(), "sensoras");
            if (centralTotal < 1) {
                showMessage("La misión debe tener al menos una estación central.");
                return;
            }
            if (sensorTotal < 2) {
                showMessage("La misión debe tener al menos dos estaciones sensoras.");
                return;
            }
            if (formsGenerated && !confirmRegeneration()) {
                return;
            }

            generatedForms.clear();
            stationForms.getChildren().clear();
            int stationSlot = 0;
            for (int index = 0; index < centralTotal; index++) {
                StationFormPane form = new StationFormPane(
                        StationType.CENTRAL, index + 1, stationSlot++, 1 + index);
                generatedForms.add(form);
                stationForms.getChildren().add(form);
            }
            for (int index = 0; index < sensorTotal; index++) {
                StationFormPane form = new StationFormPane(
                        StationType.SENSOR, index + 1, stationSlot++, centralTotal + index + 1);
                generatedForms.add(form);
                stationForms.getChildren().add(form);
            }
            formsGenerated = true;
            generatedCentralCount = centralTotal;
            generatedSensorCount = sensorTotal;
        } catch (IllegalArgumentException exception) {
            showMessage(exception.getMessage());
        }
    }

    private int parseCount(String value, String kind) {
        final int count;
        try {
            count = Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    "El número de estaciones " + kind + " debe ser un entero no negativo.");
        }
        if (count < 0) {
            throw new IllegalArgumentException(
                    "El número de estaciones " + kind + " no puede ser negativo.");
        }
        return count;
    }

    private boolean confirmRegeneration() {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Regenerar configuración");
        alert.setHeaderText("Se reemplazarán los formularios de estación actuales.");
        alert.setContentText("Los datos introducidos en esos formularios se perderán.");
        return alert.showAndWait().filter(ButtonType.OK::equals).isPresent();
    }

    private void saveMission() {
        if (!formsGenerated) {
            showMessage("Indica las cantidades y pulsa «Configurar estaciones» antes de guardar.");
            return;
        }
        try {
            if (parseCount(centralCount.getText(), "centrales") != generatedCentralCount
                    || parseCount(sensorCount.getText(), "sensoras") != generatedSensorCount) {
                showMessage("Las cantidades han cambiado. Vuelve a configurar las estaciones antes de guardar.");
                return;
            }
            List<MissionCreationController.StationForm> forms = generatedForms.stream()
                    .map(StationFormPane::toForm)
                    .toList();
            MissionDeployment deployment = controller.save(
                    missionName.getText(),
                    missionObjective.getText(),
                    forms);
            onSaved.accept(deployment);
        } catch (InvalidMissionDeploymentException exception) {
            showMessage(String.join("\n", exception.errors().stream()
                    .map(error -> "• " + error.message())
                    .toList()));
        } catch (RuntimeException exception) {
            showMessage(exception.getMessage() == null
                    ? "No se pudo guardar la misión."
                    : exception.getMessage());
        }
    }

    private Label section(String text) {
        Label label = new Label(text);
        label.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        return label;
    }

    private void showMessage(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Revisa la configuración");
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private final class StationFormPane extends VBox {
        private final StationType type;
        private final TextField name = new TextField();
        private final TextField x = new TextField();
        private final TextField y = new TextField();
        private final TextField hierarchy = new TextField();
        private final TextField firstFrequency = new TextField();
        private final TextField secondFrequency = new TextField();
        private final ComboBox<JammerMode> jammerMode = new ComboBox<>();
        private final ComboBox<Integer> droneCount = new ComboBox<>();
        private final VBox droneForms = new VBox(8);

        private StationFormPane(StationType type, int stationNumber, int stationSlot, int order) {
            this.type = type;
            setSpacing(8);
            setPadding(new Insets(12));
            setStyle("-fx-background-color: white; -fx-border-color: #cbd4df;");
            name.setText((type == StationType.CENTRAL ? "Central " : "Sensora ") + stationNumber);
            hierarchy.setText(Integer.toString(order));
            MapDefaults defaults = stationDefaults(stationSlot);
            x.setText(Integer.toString(defaults.x()));
            y.setText(Integer.toString(defaults.y()));

            Label title = section((type == StationType.CENTRAL ? "Estación central " : "Estación sensora ")
                    + stationNumber);
            GridPane fields = new GridPane();
            fields.setHgap(10);
            fields.setVgap(8);
            fields.addRow(0, new Label("Nombre"), name);
            fields.addRow(1, new Label("Posición X"), x, new Label("Posición Y"), y);
            fields.addRow(2, new Label("Orden jerárquico"), hierarchy);
            GridPane.setHgrow(name, Priority.ALWAYS);
            getChildren().addAll(title, fields);

            if (type == StationType.SENSOR) {
                addSensorConfiguration(fields, stationNumber);
            }
        }

        private void addSensorConfiguration(GridPane fields, int sensorNumber) {
            firstFrequency.setText(Integer.toString(100 + (sensorNumber - 1) * 100));
            secondFrequency.setText(Integer.toString(150 + (sensorNumber - 1) * 100));
            jammerMode.getItems().setAll(JammerMode.values());
            jammerMode.setConverter(new StringConverter<>() {
                @Override
                public String toString(JammerMode value) {
                    if (value == null) {
                        return "";
                    }
                    return value == JammerMode.AUTOMATIC ? "Automático" : "Manual";
                }

                @Override
                public JammerMode fromString(String value) {
                    return "Manual".equalsIgnoreCase(value) ? JammerMode.MANUAL : JammerMode.AUTOMATIC;
                }
            });
            jammerMode.setValue(JammerMode.AUTOMATIC);
            fields.addRow(3, new Label("Receptor RF 1, MHz"), firstFrequency);
            fields.addRow(4, new Label("Receptor RF 2, MHz"), secondFrequency);
            fields.addRow(5, new Label("Modo del jammer"), jammerMode);

            droneCount.getItems().setAll(
                    java.util.stream.IntStream.rangeClosed(0, SensorStation.MAX_DRONES)
                            .boxed()
                            .toList());
            droneCount.setValue(0);
            droneCount.setOnAction(event -> rebuildDroneForms());
            HBox droneSelector = new HBox(10,
                    new Label("Número de drones (0-" + SensorStation.MAX_DRONES + ")"), droneCount);
            getChildren().addAll(droneSelector, droneForms);
        }

        private void rebuildDroneForms() {
            droneForms.getChildren().clear();
            int amount = droneCount.getValue() == null ? 0 : droneCount.getValue();
            MapDefaults defaults = parsePositionOrDefault();
            for (int index = 0; index < amount; index++) {
                int droneX = adjacentX(defaults.x());
                int droneY = index == 0 ? defaults.y() : adjacentY(defaults.y());
                droneForms.getChildren().add(new DroneFormPane(index + 1, droneX, droneY));
            }
        }

        private MapDefaults parsePositionOrDefault() {
            try {
                return new MapDefaults(Integer.parseInt(x.getText().trim()),
                        Integer.parseInt(y.getText().trim()));
            } catch (NumberFormatException exception) {
                return new MapDefaults(0, 0);
            }
        }

        private int adjacentX(int positionX) {
            return positionX < WorldMap.DEFAULT_SIZE - 1 ? positionX + 1 : positionX - 1;
        }

        private int adjacentY(int positionY) {
            return positionY < WorldMap.DEFAULT_SIZE - 1 ? positionY + 1 : positionY - 1;
        }

        private MissionCreationController.StationForm toForm() {
            List<String> frequencies = type == StationType.SENSOR
                    ? List.of(firstFrequency.getText(), secondFrequency.getText())
                    : List.of();
            List<MissionCreationController.DroneForm> drones = droneForms.getChildren().stream()
                    .map(node -> ((DroneFormPane) node).toForm())
                    .toList();
            return new MissionCreationController.StationForm(
                    type,
                    name.getText(),
                    x.getText(),
                    y.getText(),
                    hierarchy.getText(),
                    frequencies,
                    type == StationType.SENSOR ? jammerMode.getValue() : null,
                    drones);
        }
    }

    private final class DroneFormPane extends VBox {
        private final TextField name = new TextField();
        private final TextField x = new TextField();
        private final TextField y = new TextField();
        private final ComboBox<DroneMode> mode = new ComboBox<>();

        private DroneFormPane(int number, int initialX, int initialY) {
            setSpacing(6);
            setPadding(new Insets(8));
            setStyle("-fx-background-color: #f5f7fa; -fx-border-color: #d9e0e8;");
            name.setText("Dron " + number);
            x.setText(Integer.toString(initialX));
            y.setText(Integer.toString(initialY));
            mode.getItems().setAll(DroneMode.values());
            mode.setConverter(new StringConverter<>() {
                @Override
                public String toString(DroneMode value) {
                    if (value == null) {
                        return "";
                    }
                    return value == DroneMode.ESCLAVO ? "Esclavo" : "Independiente";
                }

                @Override
                public DroneMode fromString(String value) {
                    return "Independiente".equalsIgnoreCase(value)
                            ? DroneMode.INDEPENDIENTE
                            : DroneMode.ESCLAVO;
                }
            });
            mode.setValue(DroneMode.ESCLAVO);
            GridPane fields = new GridPane();
            fields.setHgap(8);
            fields.setVgap(6);
            fields.addRow(0, new Label("Nombre"), name);
            fields.addRow(1, new Label("X"), x, new Label("Y"), y);
            fields.addRow(2, new Label("Modo"), mode);
            getChildren().addAll(section("Dron " + number), fields);
        }

        private MissionCreationController.DroneForm toForm() {
            return new MissionCreationController.DroneForm(
                    name.getText(), x.getText(), y.getText(), mode.getValue());
        }
    }

    private MapDefaults stationDefaults(int slot) {
        int linearPosition = slot * 3;
        return new MapDefaults(
                linearPosition % WorldMap.DEFAULT_SIZE,
                linearPosition / WorldMap.DEFAULT_SIZE);
    }

    private record MapDefaults(int x, int y) {
    }
}
