package ship;

import ship.service.ShipPriority;

import java.util.EnumSet;
import java.util.Set;

public class Cruiser extends Ship {

    private static final long serialVersionUID = 1L;
    private static final Set<ShipPriority> ALLOWED_ROLES =
            EnumSet.of(ShipPriority.COASTAL_GUARD, ShipPriority.CUSTOMS);

    private int passengerCapacity;

    public Cruiser(String imo, String name, String engineNumber, String registrationNumber,
                   String photoPath, double speed, int passengerCapacity) {
        super(imo, name, engineNumber, registrationNumber, photoPath, speed);
        this.passengerCapacity = passengerCapacity;
    }

    public int getPassengerCapacity() {
        return passengerCapacity;
    }

    public void setPassengerCapacity(int passengerCapacity) {
        this.passengerCapacity = passengerCapacity;
    }

    @Override
    public boolean isRoleAllowed(ShipPriority role) {
        return ALLOWED_ROLES.contains(role);
    }
}
