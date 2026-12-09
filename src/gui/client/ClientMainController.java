package gui.client;

import gui.admin.ShipFormController;
import gui.admin.ShipKind;
import harbour.Harbour;
import harbour.SimulationController;
import harbour.incident.IncidentBinaryStore;
import harbour.incident.IncidentReport;
import ship.Ship;
import ship.billing.CSVBiller;
import ship.billing.FeeRecord;
import ship.service.WantedList;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.io.File;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * Klijentska aplikacija: prikaz svakog terminala (bilo svih naslaganih (default), ili
 * samo jednog terminala preko combo box-a, evidencija naplate u realnom vremenu, dodavanje brodova
 * u toku simulacije, i statistike o radu simulacije.
 */
public class ClientMainController {

    private static final Logger LOGGER = Logger.getLogger(ClientMainController.class.getName());

    @FXML private VBox terminalsContainer;
    @FXML private CheckBox showAllTerminalsCheck;
    @FXML private ComboBox<Integer> viewTerminalCombo;
    @FXML private ComboBox<ShipKind> addShipTypeCombo;
    @FXML private Button addShipButton;
    @FXML private Label addShipStatusLabel;
    @FXML private TableView<FeeRecord> billingTable;
    @FXML private TableColumn<FeeRecord, String> billingNameColumn;
    @FXML private TableColumn<FeeRecord, String> billingImoColumn;
    @FXML private TableColumn<FeeRecord, String> billingFeeColumn;
    @FXML private Label totalFeesLabel;
    @FXML private Label incidentSummaryLabel;
    @FXML private Label statusSummaryLabel;
    @FXML private Button finishButton;

    private Harbour harbour;
    private SimulationController simController;
    private WantedList wantedList;
    private Stage stage;
    private List<TerminalGridView> terminalViews;
    private final ObservableList<FeeRecord> billingItems = FXCollections.observableArrayList();
    private Timeline refreshTimeline;

    private final Path incidentDirectory = new IncidentBinaryStore().getDirectory();
    private final Set<String> incidentSeenFiles = new HashSet<>();
    private int collisionCount;
    private int pursuitCount;

    // -1 = simulacija nije zavrsila
    private long shutdownDetectedAtMillis = -1;

    public static void open(Harbour harbour, SimulationController simController, WantedList wantedList,
                             Runnable onReturn) {
        try {
            FXMLLoader loader = new FXMLLoader(ClientMainController.class.getResource("ClientMain.fxml"));
            Parent root = loader.load();
            ClientMainController controller = loader.getController();
            controller.harbour = harbour;
            controller.simController = simController;
            controller.wantedList = wantedList;

            Stage stage = new Stage();
            stage.setTitle("Luka -- Klijent simulacija");
            Scene scene = new Scene(root);
            scene.getStylesheets().add(ClientMainController.class.getResource("/gui/common/theme.css").toExternalForm());
            stage.setScene(scene);
            controller.stage = stage;

            controller.snapshotExistingIncidentFiles();
            controller.buildTerminalViews();
            controller.populateViewControls();
            controller.populateAddShipControls();
            controller.setupBillingTable();
            controller.startRefreshLoop();

            // Prozor se ne moze zatvoriti i stanje se ne moze sacuvati sve dok simulacija ne zavrsi
            stage.setOnCloseRequest(event -> {
                if (controller.finishButton.isDisable()) {
                    event.consume();
                }
            });
            stage.setOnHidden(event -> {
                controller.refreshTimeline.stop();
                onReturn.run();
            });

            stage.show();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load ClientMain.fxml", e);
        }
    }

    private void snapshotExistingIncidentFiles() {
        if (!Files.isDirectory(incidentDirectory)) {
            return;
        }
        try (Stream<Path> stream = Files.list(incidentDirectory)) {
            stream.filter(p -> p.toString().endsWith(".dat"))
                    .forEach(p -> incidentSeenFiles.add(p.getFileName().toString()));
        } catch (IOException e) {
            LOGGER.log(Level.WARNING, "Neuspjesan pregled incident fajlova", e);
        }
    }

    private void buildTerminalViews() {
        terminalViews = new ArrayList<>();
        int terminalCount = harbour.getTerminals().size();
        for (int i = 0; i < terminalCount; i++) {
            terminalViews.add(new TerminalGridView(harbour.getGrid(), i));
        }
    }

    private void populateViewControls() {
        ObservableList<Integer> terminals = FXCollections.observableArrayList();
        for (int i = 0; i < terminalViews.size(); i++) {
            terminals.add(i);
        }
        viewTerminalCombo.setItems(terminals);
        viewTerminalCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer index) {
                return index == null ? "" : "Terminal " + (index + 1);
            }

            @Override
            public Integer fromString(String string) {
                return null;
            }
        });
        viewTerminalCombo.getSelectionModel().select(0);

        showAllTerminalsCheck.selectedProperty().addListener((obs, old, val) -> refreshTerminalDisplay());
        viewTerminalCombo.valueProperty().addListener((obs, old, val) -> refreshTerminalDisplay());
        refreshTerminalDisplay();
    }

    private void refreshTerminalDisplay() {
        boolean showAll = showAllTerminalsCheck.isSelected();
        viewTerminalCombo.setDisable(showAll);

        terminalsContainer.getChildren().clear();
        if (showAll) {
            for (TerminalGridView view : terminalViews) {
                terminalsContainer.getChildren().add(view.getNode());
            }
        } else {
            Integer selected = viewTerminalCombo.getValue();
            int index = selected != null ? selected : 0;
            terminalsContainer.getChildren().add(terminalViews.get(index).getNode());
        }
    }

    private void populateAddShipControls() {
        addShipTypeCombo.setItems(FXCollections.observableArrayList(ShipKind.values()));
    }

    private void setupBillingTable() {
        billingNameColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getShipName()));
        billingImoColumn.setCellValueFactory(data -> new SimpleStringProperty(data.getValue().getImo()));
        billingFeeColumn.setCellValueFactory(data -> new SimpleStringProperty(String.format("%.2f", data.getValue().getPrice())));
        billingTable.setItems(billingItems);
    }

    private void startRefreshLoop() {
        refreshTimeline = new Timeline(new KeyFrame(Duration.millis(200), event -> tick()));
        refreshTimeline.setCycleCount(Timeline.INDEFINITE);
        refreshTimeline.play();
    }

    private void tick() {
        for (TerminalGridView view : terminalViews) {
            view.refresh();
        }

        List<FeeRecord> ledger = harbour.getBillingLedger().getRecords();
        if (ledger.size() != billingItems.size()) {
            billingItems.setAll(ledger);
        }
        totalFeesLabel.setText(String.format("Ukupan prihod: %.2f KM", harbour.getBillingLedger().getTotalRevenue()));

        refreshIncidentSummary();

        // postavlja se shutdown vrijeme
        //isShutdownComplete vraca true kad se svi threadovi terminiraju tako da se moze bezbjedno serijalozovati
        if (shutdownDetectedAtMillis < 0 && simController.isShutdownComplete()) {
            shutdownDetectedAtMillis = System.currentTimeMillis();
            addShipButton.setDisable(true);
            LOGGER.info("GUI detektovao shutdown (isShutdownComplete() true)");
        }

        if (finishButton.isDisable() && simController.isShutdownFinished()) {
            finishButton.setDisable(false);
            LOGGER.info("Finish dugme omoguceno - shutdown() potpuno kompletiran");
        }

        statusSummaryLabel.setText(harbour.getActiveShips().size() + " plovilo thread(ova) trenutno aktivno."
                + (finishButton.isDisable() ? "" : "\nSimulacija je završena -- kliknite \"Završi & sačuvaj\"."));
    }

    private void refreshIncidentSummary() {
        if (Files.isDirectory(incidentDirectory)) {
            try (Stream<Path> stream = Files.list(incidentDirectory)) {
                List<Path> datFiles = stream.filter(p -> p.toString().endsWith(".dat")).toList();
                for (Path file : datFiles) {
                    if (incidentSeenFiles.add(file.getFileName().toString())) {
                        IncidentReport report = readReport(file);
                        if (report != null) {
                            if (report.getType() == IncidentReport.Type.COLLISION) {
                                collisionCount++;
                            } else {
                                pursuitCount++;
                            }
                        }
                    }
                }
            } catch (IOException e) {
                LOGGER.log(Level.WARNING, "Neuspjesno ispisivanje incident direktorijuma " + incidentDirectory, e);
            }
        }
        int total = collisionCount + pursuitCount;
        incidentSummaryLabel.setText(String.format(
                "Broj incidenata: %d (%d sudar%s, %d potjer%s) -- crvena ćelija označava incident.",
                total, collisionCount, collisionCount == 1 ? "" : "a",
                pursuitCount, pursuitCount == 1 ? "a" : "e"));
    }

    private static IncidentReport readReport(Path file) {
        try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(file))) {
            return (IncidentReport) in.readObject();
        } catch (IOException | ClassNotFoundException e) {
            LOGGER.log(Level.WARNING, "Neuspjesno citanje izvjestaja " + file, e);
            return null;
        }
    }


    @FXML
    private void onAddShip() {
        ShipKind kind = addShipTypeCombo.getValue();
        if (kind == null) {
            addShipStatusLabel.setText("Prvo odaberi tip plovila.");
            return;
        }
        if (harbour.isFull()) {
            addShipStatusLabel.setText("Luka je puna -- svaki terminal je popunjen.");
            return;
        }

        ShipFormController.showForCreate(stage, kind, wantedList, harbour.getActiveShips())
                .ifPresent(ship -> {
                    if (simController.addShip(ship)) {
                        addShipStatusLabel.setText(ship.getName() + " ulazi u luku i traži slobodan dok.");
                    } else {
                        addShipStatusLabel.setText("Ulaz luke je trenutno zauzet -- pokušajte ponovo kasnije.");
                    }
                });
    }

    @FXML
    private void onExportCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Spremi CSV račun");
        chooser.setInitialFileName("racun.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        File file = chooser.showSaveDialog(stage);
        if (file == null) {
            return;
        }
        try {
            new CSVBiller().export(harbour.getBillingLedger().getRecords(), file.toPath());
            showAlert(Alert.AlertType.INFORMATION, "Račun spremljen kao " + file.getName() + ".");
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Neuspjesno spremanje CSV racuna " + file, e);
            showAlert(Alert.AlertType.ERROR, "Neuspješno spremanje CSV-a -- pogledajte error.log za više detalja.");
        }
    }

    @FXML
    private void onFinish() {
        stage.close();
    }

    private void showAlert(Alert.AlertType type, String message) {
        Alert alert = new Alert(type, message, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
