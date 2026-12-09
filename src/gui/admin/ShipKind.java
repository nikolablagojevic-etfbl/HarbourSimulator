package gui.admin;

import ship.ContainerShip;
import ship.Cruiser;
import ship.Ship;
import ship.Tanker;

/**
 * Enumeracija koja preslikava klase plovila u jednostavne nazive u enumeraciji. Kreira se prazno plovilo koje
 * ce se pomocu logike fomulara (vidjeti ShipFormController) popuniti i na odgovarajuc nacin sacuvati.
 */
public enum ShipKind {
    CONTAINER("Kontejnerski Brod"),
    CRUISER("Kruzer"),
    TANKER("Tanker");

    private final String displayName;

    ShipKind(String displayName) {
        this.displayName = displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    public static ShipKind of(Ship ship) {
        if (ship instanceof ContainerShip) return CONTAINER;
        if (ship instanceof Cruiser) return CRUISER;
        if (ship instanceof Tanker) return TANKER;
        throw new IllegalArgumentException("Unknown ship hull type: " + ship.getClass());
    }


    public Ship createBlank() {
        double speed = Ship.randomSpeed();
        return switch (this) {
            case CONTAINER -> new ContainerShip("", "", "", "", null, speed, 0);
            case CRUISER -> new Cruiser("", "", "", "", null, speed, 0);
            case TANKER -> new Tanker("", "", "", "", null, speed, 0);
        };
    }
}
