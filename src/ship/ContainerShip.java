package ship;

import ship.service.ShipPriority;

import java.util.EnumSet;
import java.util.Set;

public class ContainerShip extends Ship {

    private static final long serialVersionUID = 1L;
    private static final Set<ShipPriority> ALLOWED_ROLES = EnumSet.of(ShipPriority.COASTAL_GUARD);

    private int capacityTeu;

    public ContainerShip(String imo, String name, String engineNumber, String registrationNumber,
                          String photoPath, double speed, int capacityTeu) {
        super(imo, name, engineNumber, registrationNumber, photoPath, speed);
        this.capacityTeu = capacityTeu;
    }

    public int getCapacityTeu() {
        return capacityTeu;
    }

    public void setCapacityTeu(int capacityTeu) {
        this.capacityTeu = capacityTeu;
    }

    @Override
    public boolean isRoleAllowed(ShipPriority role) {
        return ALLOWED_ROLES.contains(role);
    }
}
