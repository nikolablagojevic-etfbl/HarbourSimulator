package gui.admin;

import gui.client.ClientMainController;
import gui.client.ClientSetupController;
import harbour.Harbour;
import harbour.HarbourProperties;
import harbour.HarbourSerializer;
import ship.ContainerShip;
import ship.Cruiser;
import ship.Ship;
import ship.Tanker;
import ship.service.ServiceShip;
import ship.service.ShipPriority;
import ship.service.WantedList;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * JavaFx kod za admin panel. Implementirane funkcionalnosti:
 * Admin ima pregled plovila na svakom terminalu putem tabele. Odabiranjem plovila moze da vidi sliku.
 * Admin moze da doda plovilo na bilo kojem terminalu
 * Dugme za otpocinjanje klijentske simulacije pri kojem se serijalizuje trenutno stanje.
 */
public class AdminMainController {

    @FXML private ComboBox<Integer> terminalCombo;
    @FXML private ComboBox<ShipKind> shipTypeCombo;
    @FXML private TableView<Ship> shipTable;
    @FXML private TableColumn<Ship, String> nameColumn;
    @FXML private TableColumn<Ship, String> imoColumn;
    @FXML private TableColumn<Ship, String> hullTypeColumn;
    @FXML private TableColumn<Ship, String> attributeColumn;
    @FXML private TableColumn<Ship, String> engineColumn;
    @FXML private TableColumn<Ship, String> registrationColumn;
    @FXML private TableColumn<Ship, String> roleColumn;
    @FXML private TableColumn<Ship, String> sirenColumn;
    @FXML private Button addButton;
    @FXML private Button editButton;
    @FXML private Button deleteButton;
    @FXML private Button startClientButton;
    @FXML private Label statusLabel;
    @FXML private VBox photoCard;
    @FXML private ImageView photoPreview;
    @FXML private Label photoPreviewLabel;

    private Harbour harbour;
    private HarbourProperties properties;
    private WantedList wantedList;

    @FXML
    private void initialize() {
        properties = HarbourProperties.loadDefault();
        wantedList = new WantedList(properties.getWantedListPath());
        harbour = loadHarbourWithBoundsCheck();

        terminalCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer index) {
                return index == null ? "" : "Terminal " + (index + 1);
            }

            @Override
            public Integer fromString(String string) {
                return null;
            }
        });
        terminalCombo.valueProperty().addListener((obs, old, val) -> refreshTable());
        populateTerminalCombo();

        photoPreview.fitWidthProperty().bind(photoCard.widthProperty().subtract(20));

        shipTypeCombo.setItems(FXCollections.observableArrayList(ShipKind.values()));

        nameColumn.setCellValueFactory(new PropertyValueFactory<>("name"));
        imoColumn.setCellValueFactory(new PropertyValueFactory<>("imo"));
        engineColumn.setCellValueFactory(new PropertyValueFactory<>("engineNumber"));
        registrationColumn.setCellValueFactory(new PropertyValueFactory<>("registrationNumber"));
        hullTypeColumn.setCellValueFactory(data -> new SimpleStringProperty(ShipKind.of(data.getValue()).toString()));
        attributeColumn.setCellValueFactory(data -> new SimpleStringProperty(attributeOf(data.getValue())));
        roleColumn.setCellValueFactory(data -> {
            ServiceShip role = data.getValue().getServiceRole();
            return new SimpleStringProperty(role == null ? "—" : roleLabel(role.getPriority()));
        });
        sirenColumn.setCellValueFactory(data -> {
            ServiceShip role = data.getValue().getServiceRole();
            return new SimpleStringProperty(role == null ? "—" : (role.isSiren() ? "Da" : "Ne"));
        });

        shipTable.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            boolean hasSelection = selected != null;
            editButton.setDisable(!hasSelection);
            deleteButton.setDisable(!hasSelection);
            updatePhotoPreview(selected);
        });

        refreshTable();
    }

    static String roleLabel(ShipPriority priority) {
        return switch (priority) {
            case COASTAL_GUARD -> "Obalska straža";
            case CUSTOMS -> "Carina";
            case FIREFIGHTER -> "Vatrogasci";
            case REGULAR -> "—";
        };
    }

    private static String attributeOf(Ship ship) {
        if (ship instanceof ContainerShip cs) return cs.getCapacityTeu() + " TEU";
        if (ship instanceof Cruiser cr) return cr.getPassengerCapacity() + " putnika";
        if (ship instanceof Tanker tk) return tk.getBarrelCapacity() + " barela";
        return "";
    }

    private void populateTerminalCombo() {
        ObservableList<Integer> items = FXCollections.observableArrayList();
        for (int i = 0; i < properties.getTerminalCount(); i++) {
            items.add(i);
        }
        terminalCombo.setItems(items);
        terminalCombo.getSelectionModel().select(0);
    }

    private void updatePhotoPreview(Ship ship) {
        if (ship == null) {
            photoPreview.setImage(null);
            photoPreviewLabel.setText("Nema odabranog plovila");
            return;
        }
        String path = ship.getPhotoPath();
        File photoFile = (path == null) ? null : new File(path);
        if (photoFile == null || !photoFile.isFile()) {
            photoPreview.setImage(null);
            photoPreviewLabel.setText(path == null ? "Nema slike" : "Putanja nije pronađena");
            return;
        }
        try {
            photoPreview.setImage(new Image(photoFile.toURI().toString()));
            photoPreviewLabel.setText(ship.getName());
        } catch (Exception e) {
            photoPreview.setImage(null);
            photoPreviewLabel.setText("Neuspješno učitavanje slike");
        }
    }

    /**
     * Ova metoda izbacuje prozor za potvrdu ukoliko se broj terminala smanjuje.
     * Trazi da se korisnik usaglasi da izbrise sav visak brodova.
     */
    private Harbour loadHarbourWithBoundsCheck() {
        //ucitava sa luka.ser fajla
        Harbour loaded = new HarbourSerializer().load();
        List<Ship> outOfBounds = loaded.rosterShipsOutOfBounds(properties.getTerminalCount());
        if (!outOfBounds.isEmpty()) {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    "Broj terminala u harbour.properties je smanjen na " + properties.getTerminalCount()
                            + ". " + outOfBounds.size() + " plovilo/a sa terminala izvan novog opsega će biti "
                            + "obrisano. Nastaviti?",
                    ButtonType.YES, ButtonType.NO);
            confirm.setHeaderText(null);
            confirm.showAndWait();
            if (confirm.getResult() == ButtonType.YES) {
                loaded.dropTerminalsAtOrAbove(properties.getTerminalCount());
            } else {
                Alert info = new Alert(Alert.AlertType.INFORMATION,
                        "Pogledajte harbour.properties. Aplikacija se zatvara.", ButtonType.OK);
                info.setHeaderText(null);
                info.showAndWait();
                System.exit(0);
            }
        }
        return loaded;
    }

    private void refreshTable() {
        Integer selected = terminalCombo.getValue();
        List<Ship> ships = selected == null ? List.of() : harbour.getRoster(selected);
        shipTable.setItems(FXCollections.observableArrayList(ships));
        statusLabel.setText(ships.size() + " plovilo/a na ovom terminalu");
    }

    @FXML
    private void onAdd() {
        ShipKind kind = shipTypeCombo.getValue();
        if (kind == null) {
            showAlert(Alert.AlertType.WARNING, "Prvo odaberite tip plovila.");
            return;
        }
        ShipFormController.showForCreate(shipTable.getScene().getWindow(), kind, wantedList, allRosterShips())
                .ifPresent(ship -> {
                    harbour.addShipToTerminal(terminalCombo.getValue(), ship);
                    refreshTable();
                });
    }

    @FXML
    private void onEdit() {
        Ship selected = shipTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (ShipFormController.showForEdit(shipTable.getScene().getWindow(), selected, wantedList, allRosterShips())) {
            refreshTable();
        }
    }

    @FXML
    private void onDelete() {
        Ship selected = shipTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Da li ste sigurni da uklanjate " + selected.getName() + " sa ovog terminala?", ButtonType.YES, ButtonType.NO);
        confirm.setHeaderText(null);
        confirm.showAndWait().ifPresent(button -> {
            if (button == ButtonType.YES) {
                harbour.removeShipFromTerminal(terminalCombo.getValue(), selected);
                refreshTable();
            }
        });
    }

    private List<Ship> allRosterShips() {
        List<Ship> all = new ArrayList<>();
        for (List<Ship> ships : harbour.getTerminalRoster().values()) {
            all.addAll(ships);
        }
        return all;
    }


    @FXML
    private void onStartClient() {
        //serijalizuje unose sa admin dijela prije pokretanja klijent dijela
        new HarbourSerializer().save(harbour);

        Stage adminStage = (Stage) shipTable.getScene().getWindow();
        ClientSetupController.showAndStart(adminStage, harbour, properties, wantedList)
                .ifPresent(simController -> {
                    adminStage.hide();
                    ClientMainController.open(harbour, simController, wantedList, () -> {
                        harbour = loadHarbourWithBoundsCheck();
                        populateTerminalCombo();
                        refreshTable();
                        adminStage.show();
                    });
                });
    }

    private void showAlert(Alert.AlertType type, String message) {
        Alert alert = new Alert(type, message, ButtonType.OK);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
