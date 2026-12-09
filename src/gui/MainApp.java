package gui;

import gui.admin.AdminMainController;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import util.LoggingConfig;

import java.io.IOException;

public class MainApp extends Application {

    @Override
    public void start(Stage primaryStage) throws IOException {
        LoggingConfig.init();

        FXMLLoader loader = new FXMLLoader(AdminMainController.class.getResource("AdminMain.fxml"));
        Parent root = loader.load();

        Scene scene = new Scene(root);
        scene.getStylesheets().add(AdminMainController.class.getResource("/gui/common/theme.css").toExternalForm());

        primaryStage.setTitle("Luka -- Admin panel");
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
