package harbour;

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

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Kreira random brod sa pravilom 90/10
 */
public class ShipSpawner {

    private static final String[] NAME_PREFIXES = {"SS", "MS", "MV"};
    private static final String[] NAME_ROOTS = {
            "Endeavour", "Atlas", "Solstice", "Voyager", "Pacific", "Neptune", "Aurora", "Meridian",
            "Horizon", "Odyssey", "Zephyr", "Beacon"
    };

    private final WantedList wantedList;
    private final AtomicInteger imoSequence = new AtomicInteger(9_000_000);

    public ShipSpawner(WantedList wantedList) {
        this.wantedList = wantedList;
    }


    public Ship spawnRandomShip() {
        Ship ship = createRandomHull();
        maybeAssignServiceRole(ship);
        return ship;
    }

    private Ship createRandomHull() {
        Random random = new Random();
        int photoSelect = random.nextInt(3)+1;
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String imo = nextImo();
        String name = randomName();
        String engineNumber = "ENG-" + rng.nextInt(1000, 9999);
        String registrationNumber = "REG-" + rng.nextInt(100000, 999999);
        double speed = Ship.randomSpeed();
        return switch (rng.nextInt(3)) {
            case 0 -> new ContainerShip(imo, name, engineNumber, registrationNumber, "container_ship/" + photoSelect +".jpg", speed,
                    rng.nextInt(500, 20000));
            case 1 -> new Cruiser(imo, name, engineNumber, registrationNumber, "cruiser/" + photoSelect +".jpg", speed,
                    rng.nextInt(100, 3000));
            default -> new Tanker(imo, name, engineNumber, registrationNumber, "tanker/" + photoSelect +".jpg", speed,
                    rng.nextInt(1000, 150000));
        };
    }

    private void maybeAssignServiceRole(Ship ship) {
        if (ThreadLocalRandom.current().nextInt(1, 101) > 10) {
            return; //90% su obicni
        }
        List<ShipPriority> allowedRoles = new ArrayList<>();
        for (ShipPriority priority : ShipPriority.values()) {
            if (priority != ShipPriority.REGULAR && ship.isRoleAllowed(priority)) {
                allowedRoles.add(priority);
            }
        }
        if (allowedRoles.isEmpty()) {
            return;
        }
        ShipPriority role = allowedRoles.get(ThreadLocalRandom.current().nextInt(allowedRoles.size()));
        ship.setServiceRole(createServiceRole(role));
    }

    private ServiceShip createServiceRole(ShipPriority role) {
        return switch (role) {
            case FIREFIGHTER -> new Firefighter();
            case CUSTOMS -> new Customs();
            case COASTAL_GUARD -> new CoastalGuard(wantedList);
            case REGULAR -> throw new IllegalArgumentException("REGULAR is not a service role");
        };
    }

    private String nextImo() {
        return String.valueOf(imoSequence.getAndIncrement());
    }

    private String randomName() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        String prefix = NAME_PREFIXES[rng.nextInt(NAME_PREFIXES.length)];
        String root = NAME_ROOTS[rng.nextInt(NAME_ROOTS.length)];
        return prefix + " " + root;
    }
}
