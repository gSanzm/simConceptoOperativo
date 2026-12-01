package com.sigedes.simconceptooperativo.ui;

import com.sigedes.simconceptooperativo.application.MissionService;
import com.sigedes.simconceptooperativo.domain.model.DeploymentValidator;
import com.sigedes.simconceptooperativo.domain.model.WorldMap;
import com.sigedes.simconceptooperativo.infrastructure.persistence.sqlite.SqliteDatabase;
import com.sigedes.simconceptooperativo.infrastructure.persistence.sqlite.SqliteMissionRepository;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.nio.file.Path;

public final class SimulatorApplication extends Application {
    @Override
    public void start(Stage stage) throws Exception {
        Path databasePath = Path.of(System.getProperty("user.home"),
                ".simconceptooperativo", "simulator.db");
        SqliteDatabase database = new SqliteDatabase(databasePath);
        database.initialize();

        SqliteMissionRepository deploymentRepository = new SqliteMissionRepository(database);
        WorldMap map = WorldMap.createDefault();
        MissionService deploymentService = new MissionService(
                map, new DeploymentValidator(), deploymentRepository);

        stage.setTitle("Simulador de Concepto Operativo");
        stage.setScene(new Scene(createHome(stage, map, deploymentService), 1120, 760));
        stage.show();
    }

    private HomeView createHome(
            Stage stage,
            WorldMap map,
            MissionService deploymentService) {
        return new HomeView(() -> stage.getScene().setRoot(new MissionCreationView(
                new MissionCreationController(deploymentService),
                deployment -> stage.getScene().setRoot(new MissionMapView(
                        map, deployment, deploymentService,
                        () -> stage.getScene().setRoot(createHome(stage, map, deploymentService)))),
                () -> stage.getScene().setRoot(createHome(stage, map, deploymentService)))));
    }

    public static void main(String[] args) {
        launch(args);
    }
}
