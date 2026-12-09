package harbour;

import harbour.movement.SimulationEndListener;
import ship.Direction;
import ship.Ship;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.logging.Logger;

/**
 * Detektuje kraj simulacije. Kraj je kada svi rendom izabrani brodovi napuste luku.
 */
public class SimulationEndTracker implements SimulationEndListener {

    private static final Logger LOGGER = Logger.getLogger(SimulationEndTracker.class.getName());

    private final Set<Ship> pendingDepartures = ConcurrentHashMap.newKeySet();
    private final Set<Ship> pendingArrivals = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean primed = new AtomicBoolean(false);
    private final AtomicBoolean completedOnce = new AtomicBoolean(false);
    private final AtomicBoolean anyRealActivity = new AtomicBoolean(false);
    private final Supplier<List<Ship>> activeShipsSupplier;
    private final ExecutorService shutdownExecutor =
            Executors.newSingleThreadExecutor(r -> new Thread(r, "SimulationEndTracker-Shutdown"));

    private volatile Runnable onComplete;

    public SimulationEndTracker(Supplier<List<Ship>> activeShipsSupplier) {
        this.activeShipsSupplier = activeShipsSupplier;
    }

    public void setOnComplete(Runnable onComplete) {
        this.onComplete = onComplete;
    }

    public void registerChosenToLeave(Collection<Ship> ships) {
        pendingDepartures.addAll(ships);
        primed.set(true);
        checkComplete();
    }


    public void registerPendingArrival(Ship ship) {
        pendingArrivals.add(ship);
    }

    @Override
    public void registerPendingDeparture(Ship ship) {
        pendingDepartures.add(ship);
    }

    @Override
    public void onShipExited(Ship ship) {
        pendingDepartures.remove(ship);
        anyRealActivity.set(true);
        checkComplete();
    }

    @Override
    public void onShipDocked(Ship ship) {
        pendingArrivals.remove(ship);
        anyRealActivity.set(true);
        checkComplete();
    }

    public boolean isComplete() {
        if (!primed.get()) {
            return false;
        }
        //
        // if (pendingDepartures.isEmpty() && pendingArrivals.isEmpty()) {
        //     return true;
        // }
        if (!anyRealActivity.get()) {
            return false;
        }
        List<Ship> ships = activeShipsSupplier.get();
        for (Ship ship : ships) {
            if (ship.getDirection() != Direction.DOCKED) {
                return false;
            }
        }
        return true;
    }

    private void checkComplete() {
        if (isComplete() && completedOnce.compareAndSet(false, true)) {
            LOGGER.info("Uslov za kraj simulacije ispinjen - otpocinjanje shutdown operacije");
            Runnable callback = onComplete;
            if (callback != null) {
                shutdownExecutor.submit(callback);
            }
        }
    }

    public void shutdownExecutor() {
        shutdownExecutor.shutdownNow();
    }
}
