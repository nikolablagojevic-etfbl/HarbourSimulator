package gui.admin;

import ship.ContainerShip;
import ship.Cruiser;
import ship.Ship;
import ship.Tanker;
import ship.service.CoastalGuard;
import ship.service.Customs;
import ship.service.Firefighter;
import ship.service.ServiceShip;
import ship.service.ShipPriority;
import ship.service.WantedList;

import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ovo je logika za pop-up prozor za popunjavanje informacija o plovilo prilikom dodavanja.
 * Odredjena polja se prilagodjavaju tipu broda odabranog u kombo boksu u admin panelu.
 */
public class ShipFormController {

    @FXML private Label titleLabel;
    @FXML private TextField nameField;
    @FXML private TextField imoField;
    @FXML private TextField engineField;
    @FXML private TextField registrationField;
    @FXML private Label photoPathLabel;
    @FXML private VBox teuRow;
    @FXML private TextField teuField;
    @FXML private VBox passengersRow;
    @FXML private TextField passengersField;
    @FXML private VBox barrelsRow;
    @FXML private TextField barrelsField;
    @FXML private CheckBox governmentCheck;
    @FXML private VBox roleRow;
    @FXML private ComboBox<ShipPriority> roleCombo;
    @FXML private CheckBox sirenCheck;
    @FXML private Label errorLabel;

    private Stage stage;
    private ShipKind kind;
    private WantedList wantedList;
    private List<Ship> existingShips;
    private Ship editingShip;
    private Ship result;
    private String photoPath;

    @FXML
    private void initialize() {
        governmentCheck.selectedProperty().addListener((obs, was, isNow) -> {
            roleRow.setVisible(isNow);
            roleRow.setManaged(isNow);
            if (!isNow) {
                roleCombo.getSelectionModel().clearSelection();
                sirenCheck.setSelected(false);
            }
        });
        roleCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(ShipPriority priority) {
                return priority == null ? "" : roleLabel(priority);
            }

            @Override
            public ShipPriority fromString(String string) {
                return null;
            }
        });
    }

    public static Optional<Ship> showForCreate(Window owner, ShipKind kind, WantedList wantedList,
                                                List<Ship> existingShips) {
        ShipFormController controller = load(owner, "Dodaj plovilo");
        controller.kind = kind;
        controller.wantedList = wantedList;
        controller.existingShips = existingShips;
        controller.editingShip = null;
        controller.applyKindVisibility();
        controller.populateRoleOptions();
        controller.stage.showAndWait();
        return Optional.ofNullable(controller.result);
    }

    public static boolean showForEdit(Window owner, Ship ship, WantedList wantedList,
                                       List<Ship> existingShips) {
        ShipFormController controller = load(owner, "Izmijeni plovilo");
        controller.kind = ShipKind.of(ship);
        controller.wantedList = wantedList;
        controller.existingShips = existingShips;
        controller.editingShip = ship;
        controller.applyKindVisibility();
        controller.populateRoleOptions();
        controller.populateFieldsFrom(ship);
        controller.stage.showAndWait();
        return controller.result != null;
    }

    private static ShipFormController load(Window owner, String title) {
        try {
            FXMLLoader loader = new FXMLLoader(ShipFormController.class.getResource("ShipForm.fxml"));
            Parent root = loader.load();
            ShipFormController controller = loader.getController();

            Stage stage = new Stage();
            stage.setTitle(title);
            stage.initOwner(owner);
            stage.initModality(Modality.APPLICATION_MODAL);
            Scene scene = new Scene(root);
            scene.getStylesheets().add(ShipFormController.class.getResource("/gui/common/theme.css").toExternalForm());
            stage.setScene(scene);

            controller.stage = stage;
            controller.titleLabel.setText(title);
            return controller;
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load ShipForm.fxml", e);
        }
    }

    private static String roleLabel(ShipPriority priority) {
        return switch (priority) {
            case COASTAL_GUARD -> "Obalska straža";
            case CUSTOMS -> "Carina";
            case FIREFIGHTER -> "Vatrogasci";
            case REGULAR -> "—";
        };
    }

    private void applyKindVisibility() {
        teuRow.setVisible(kind == ShipKind.CONTAINER);
        teuRow.setManaged(kind == ShipKind.CONTAINER);
        passengersRow.setVisible(kind == ShipKind.CRUISER);
        passengersRow.setManaged(kind == ShipKind.CRUISER);
        barrelsRow.setVisible(kind == ShipKind.TANKER);
        barrelsRow.setManaged(kind == ShipKind.TANKER);
    }

    /**
     * Ova funkcija odredjuje opcije u kombo boksu za odabiranje tipa drzavnog plovila po tipu plovila odabranog
     * u kombo bosku u admin dijelu.
     */
    private void populateRoleOptions() {
        Ship probe = kind.createBlank();
        List<ShipPriority> allowed = new ArrayList<>();
        for (ShipPriority priority : ShipPriority.values()) {
            if (priority != ShipPriority.REGULAR && probe.isRoleAllowed(priority)) {
                allowed.add(priority);
            }
        }
        roleCombo.setItems(FXCollections.observableArrayList(allowed));
    }

    private void populateFieldsFrom(Ship ship) {
        nameField.setText(ship.getName());
        imoField.setText(ship.getImo());
        engineField.setText(ship.getEngineNumber());
        registrationField.setText(ship.getRegistrationNumber());
        photoPath = ship.getPhotoPath();
        photoPathLabel.setText(photoPath == null ? "Nema odabrane slike" : photoPath);

        if (ship instanceof ContainerShip cs) {
            teuField.setText(String.valueOf(cs.getCapacityTeu()));
        } else if (ship instanceof Cruiser cr) {
            passengersField.setText(String.valueOf(cr.getPassengerCapacity()));
        } else if (ship instanceof Tanker tk) {
            barrelsField.setText(String.valueOf(tk.getBarrelCapacity()));
        }

        ServiceShip role = ship.getServiceRole();
        if (role != null) {
            governmentCheck.setSelected(true);
            roleCombo.setValue(role.getPriority());
            sirenCheck.setSelected(role.isSiren());
        }
    }

    @FXML
    private void onChoosePhoto() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Odaberi sliku plovila");
        chooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("Slike", "*.png", "*.jpg", "*.jpeg", "*.gif", "*.bmp"));
        File chosen = chooser.showOpenDialog(stage);
        if (chosen != null) {
            photoPath = chosen.getAbsolutePath();
            photoPathLabel.setText(chosen.getName());
        }
    }

    @FXML
    private void onCancel() {
        result = null;
        stage.close();
    }

    @FXML
    private void onSave() {
        String error = validate();
        if (error != null) {
            errorLabel.setText(error);
            return;
        }
        if (editingShip == null) {
            result = buildNewShip();
        } else {
            applyToExisting(editingShip);
            result = editingShip;
        }
        stage.close();
    }

    /**
     * Provjerava da li su sva polja popunjena na odgovarajuci nacin. Ako ne vraca povratnu poruku.
     */
    private String validate() {
        if (isBlank(nameField) || isBlank(imoField) || isBlank(engineField) || isBlank(registrationField)) {
            return "Naziv, IMO, broj motora i registracioni broj su obavezni.";
        }
        String imo = imoField.getText().trim();
        if (imoConflicts(imo)) {
            return "Drugo plovilo već koristi IMO " + imo + ".";
        }

        try {
            switch (kind) {
                case CONTAINER -> {
                    if (Integer.parseInt(teuField.getText().trim()) <= 0) {
                        return "TEU kapacitet mora biti pozitivan cio broj.";
                    }
                }
                case CRUISER -> {
                    if (Integer.parseInt(passengersField.getText().trim()) <= 0) {
                        return "Broj putnika mora biti pozitivan cio broj.";
                    }
                }
                case TANKER -> {
                    if (Integer.parseInt(barrelsField.getText().trim()) <= 0) {
                        return "Broj barela mora biti pozitivan cio broj.";
                    }
                }
            }
        } catch (NumberFormatException e) {
            return "Polje kapaciteta mora biti cio broj.";
        }

        if (governmentCheck.isSelected() && roleCombo.getValue() == null) {
            return "Odaberite ulogu, ili isključite \"Državno plovilo\".";
        }
        return null;
    }

    private static boolean isBlank(TextField field) {
        return field.getText() == null || field.getText().isBlank();
    }

    private boolean imoConflicts(String imo) {
        if (existingShips == null) {
            return false;
        }
        for (Ship ship : existingShips) {
            if (ship != editingShip && imo.equals(ship.getImo())) {
                return true;
            }
        }
        return false;
    }

    private Ship buildNewShip() {
        String name = nameField.getText().trim();
        String imo = imoField.getText().trim();
        String engine = engineField.getText().trim();
        String registration = registrationField.getText().trim();
        double speed = Ship.randomSpeed();

        Ship ship = switch (kind) {
            case CONTAINER -> new ContainerShip(imo, name, engine, registration, photoPath, speed,
                    Integer.parseInt(teuField.getText().trim()));
            case CRUISER -> new Cruiser(imo, name, engine, registration, photoPath, speed,
                    Integer.parseInt(passengersField.getText().trim()));
            case TANKER -> new Tanker(imo, name, engine, registration, photoPath, speed,
                    Integer.parseInt(barrelsField.getText().trim()));
        };
        applyGovernmentRole(ship);
        return ship;
    }

    private void applyToExisting(Ship ship) {
        ship.setName(nameField.getText().trim());
        ship.setImo(imoField.getText().trim());
        ship.setEngineNumber(engineField.getText().trim());
        ship.setRegistrationNumber(registrationField.getText().trim());
        ship.setPhotoPath(photoPath);

        if (ship instanceof ContainerShip cs) {
            cs.setCapacityTeu(Integer.parseInt(teuField.getText().trim()));
        } else if (ship instanceof Cruiser cr) {
            cr.setPassengerCapacity(Integer.parseInt(passengersField.getText().trim()));
        } else if (ship instanceof Tanker tk) {
            tk.setBarrelCapacity(Integer.parseInt(barrelsField.getText().trim()));
        }

        applyGovernmentRole(ship);
    }

    private void applyGovernmentRole(Ship ship) {
        if (!governmentCheck.isSelected()) {
            ship.setServiceRole(null);
            return;
        }
        ShipPriority priority = roleCombo.getValue();
        ServiceShip role = switch (priority) {
            case FIREFIGHTER -> new Firefighter();
            case CUSTOMS -> new Customs();
            case COASTAL_GUARD -> new CoastalGuard(wantedList);
            case REGULAR -> throw new IllegalStateException("REGULAR is not a selectable role");
        };
        if (sirenCheck.isSelected()) {
            role.sirenOn();
        }
        ship.setServiceRole(role);
    }
}
