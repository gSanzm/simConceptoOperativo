package com.sigedes.simconceptooperativo.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.VBox;

public final class HomeView extends BorderPane {
    public HomeView(Runnable beginMissionAction) {
        setStyle("-fx-font-family: 'Segoe UI'; -fx-background-color: #f5f7fa;");
        Label title = new Label("Simulador de Concepto Operativo");
        title.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        Label description = new Label("Organiza estaciones, equipos y drones sobre el mapa.");
        description.setStyle("-fx-font-size: 14px; -fx-text-fill: #596579;");
        Button beginButton = new Button("Comenzar");
        beginButton.setDefaultButton(true);
        beginButton.setPrefWidth(180);
        beginButton.setOnAction(event -> beginMissionAction.run());

        VBox content = new VBox(16, title, description, beginButton);
        content.setAlignment(Pos.CENTER);
        content.setPadding(new Insets(24));
        setCenter(content);
    }
}
