package gui.client;

import harbour.Harbour;
import harbour.HarbourProperties;
import harbour.SimulationController;
import harbour.SimulationEndTracker;
import harbour.ShipSpawner;
import harbour.cell.Cell;
import harbour.terminal.Terminal;
import ship.Ship;
import ship.ShipStatus;
import ship.billing.TimeScale;
import ship.service.WantedList;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Pop-up prozor koji izadje kada pokrenemo klijent simulaciju koja trazi unos polja:
 * minimum brodova po terminalu
 * sekundi po simuliranom satu
 * sansa za incidentom
 */
public class ClientSetupController {

    @FXML private TextField minPerTerminalField;
    @FXML private TextField secondsPerHourField;
    @FXML private TextField collisionChanceField;
    @FXML private Label errorLabel;

    private Stage stage;
    private Harbour harbour;
    private HarbourProperties properties;
    private WantedList wantedList;
    private SimulationController result;

    public static Optional<SimulationController> showAndStart(Window owner, Harbour harbour,
                                                                HarbourProperties properties, WantedList wantedList) {
        ClientSetupController controller = load(owner);
        controller.harbour = harbour;
        controller.properties = properties;
        controller.wantedList = wantedList;
        controller.stage.showAndWait();
        return Optional.ofNullable(controller.result);
    }

    private static ClientSetupController load(Window owner) {
        try {
            FXMLLoader loader = new FXMLLoader(ClientSetupController.class.getResource("ClientSetup.fxml"));
            Parent root = loader.load();
            ClientSetupController controller = loader.getController();

            Stage stage = new Stage();
            stage.setTitle("Započni klijent simulaciju");
            stage.initOwner(owner);
            stage.initModality(Modality.APPLICATION_MODAL);
            Scene scene = new Scene(root);
            scene.getStylesheets().add(ClientSetupController.class.getResource("/gui/common/theme.css").toExternalForm());
            stage.setScene(scene);

            controller.stage = stage;
            return controller;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load ClientSetup.fxml", e);
        }
    }

    @FXML
    private void initialize() {
        secondsPerHourField.setText(String.valueOf((int) TimeScale.DEFAULT_SIM_SECONDS_PER_HOUR));
        collisionChanceField.setText("2");
    }

    @FXML
    private void onCancel() {
        result = null;
        stage.close();
    }

    @FXML
    private void onStart() {
        int minPerTerminal;
        double secondsPerHour;
        double incidentChancePercent;
        try {
            minPerTerminal = Integer.parseInt(minPerTerminalField.getText().trim());
            if (minPerTerminal < 0) {
                errorLabel.setText("Minimalan broj plovila po terminalu ne može biti negativan.");
                return;
            }
        } catch (NumberFormatException e) {
            errorLabel.setText("Minimalan broj plovila po terminalu mora biti cio broj.");
            return;
        }
        try {
            secondsPerHour = Double.parseDouble(secondsPerHourField.getText().trim());
            if (secondsPerHour <= 0) {
                errorLabel.setText("Broj sekundi po simuliranom satu mora biti pozitivan.");
                return;
            }
        } catch (NumberFormatException e) {
            errorLabel.setText("Broj sekundi po simuliranom satu mora biti broj.");
            return;
        }
        try {
            incidentChancePercent = Double.parseDouble(collisionChanceField.getText().trim());
            if (incidentChancePercent < 0 || incidentChancePercent > 100) {
                errorLabel.setText("Šansa za incidentom mora biti između 0 i 100.");
                return;
            }
        } catch (NumberFormatException e) {
            errorLabel.setText("Šansa za incidentom mora biti broj.");
            return;
        }

        SimulationEndTracker tracker = new SimulationEndTracker(harbour::getActiveShips);
        ShipSpawner spawner = new ShipSpawner(wantedList);
        harbour.startSession(properties, minPerTerminal, secondsPerHour, incidentChancePercent, spawner, tracker);

        Set<Ship> chosenToLeave = selectShipsToLeave(harbour);

        for (Ship ship : chosenToLeave) {
            ship.setStatus(ShipStatus.EXITING);
            /** sluzi da bi ServiceShip (drzavno plovilo) koje je imalo status EXITING, pa RESPONDING (zbog incidenta),
            da se ne setuje na defaultni ENTERING nego ponovo na EXITING
             */
            ship.setMarkedToLeave(true);
        }

        SimulationController simController = new SimulationController(harbour, tracker);
        // start metoda poziva metodu koja ce u objektu simController da sacuva listu odabranih brodova
        simController.start(chosenToLeave);

        result = simController;
        stage.close();
    }

    /** Bira 15% brodova po terminalu koji moraju napustiti luku. Vraca listu izabranih brodova. */
    private static Set<Ship> selectShipsToLeave(Harbour harbour) {
        Set<Ship> chosen = new HashSet<>();
        Random random = new Random();
        for (Terminal terminal : harbour.getTerminals().values()) {
            List<Ship> docked = new ArrayList<>();
            for (Cell dock : terminal.getDocks()) {
                Ship occupant = dock.getOccupant();
                if (occupant != null) {
                    docked.add(occupant);
                }
            }
            Collections.shuffle(docked, random);
            int count = (int) Math.round(docked.size() * 0.15);
            chosen.addAll(docked.subList(0, Math.min(count, docked.size())));
        }
        return chosen;
    }
}
