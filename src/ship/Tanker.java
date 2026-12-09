package ship;

import ship.service.ShipPriority;

import java.util.EnumSet;
import java.util.Set;

public class Tanker extends Ship {

    private static final long serialVersionUID = 1L;
    private static final Set<ShipPriority> ALLOWED_ROLES =
            EnumSet.of(ShipPriority.COASTAL_GUARD, ShipPriority.FIREFIGHTER, ShipPriority.CUSTOMS);

    private int barrelCapacity;

    public Tanker(String imo, String name, String engineNumber, String registrationNumber,
                  String photoPath, double speed, int barrelCapacity) {
        super(imo, name, engineNumber, registrationNumber, photoPath, speed);
        this.barrelCapacity = barrelCapacity;
    }

    public int getBarrelCapacity() {
        return barrelCapacity;
    }

    public void setBarrelCapacity(int barrelCapacity) {
        this.barrelCapacity = barrelCapacity;
    }

    @Override
    public boolean isRoleAllowed(ShipPriority role) {
        return ALLOWED_ROLES.contains(role);
    }
}
