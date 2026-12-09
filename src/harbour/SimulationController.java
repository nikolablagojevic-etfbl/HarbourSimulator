package harbour;

import ship.Ship;
import ship.billing.CSVBiller;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ova klasa kontrolise simulaciju. Pokrece niti plovila zatim kontorlise i zaustavljanje
 */
public class SimulationController {

    private static final Logger LOGGER = Logger.getLogger(SimulationController.class.getName());
    private static final Path CSV_FILE = Path.of("bill.csv");

    private final Harbour harbour;
    private final SimulationEndTracker endTracker;
    private final HarbourSerializer serializer = new HarbourSerializer();
    private final Map<String, Thread> shipThreads = new ConcurrentHashMap<>();
    private volatile boolean shutdownStarted;
    private volatile boolean shutdownFinished;

    public SimulationController(Harbour harbour, SimulationEndTracker endTracker) {
        this.harbour = harbour;
        this.endTracker = endTracker;
        endTracker.setOnComplete(this::shutdown);
    }

    //startuje svako plovilo
    public void start(Collection<Ship> chosenToLeave) {
        harbour.getWatchdog().start();
        for (Ship ship : harbour.getActiveShips()) {
            startShipThread(ship);
        }
        endTracker.registerChosenToLeave(chosenToLeave);
    }

    private void startShipThread(Ship ship) {
        Thread thread = new Thread(ship, "Ship-" + ship.getImo());
        shipThreads.put(ship.getImo(), thread);
        thread.start();
    }

    //za dodavanje novog plovila tokom simulacije
    public boolean addShip(Ship ship) {
        boolean added = harbour.addShipAtEntry(ship);
        if (added) {
            endTracker.registerPendingArrival(ship);
            startShipThread(ship);
        }
        return added;
    }

    public synchronized void shutdown() {
        if (shutdownStarted) {
            return;
        }
        shutdownStarted = true;
        LOGGER.info("shutdown() pocinje");
        try {
            harbour.getWatchdog().interrupt();
            for (Thread thread : shipThreads.values()) {
                thread.interrupt();
            }
            for (Thread thread : shipThreads.values()) {
                thread.join(TimeUnit.SECONDS.toMillis(5));
                if (thread.isAlive()) {
                    LOGGER.log(Level.WARNING, "{0} nije terminisao na vrijeme",
                            thread.getName());
                }
            }
            LOGGER.info("Svi ship niti interrupted/joined");

            harbour.getIncidentManager().shutdown();
            harbour.getWatchdog().join(TimeUnit.SECONDS.toMillis(2));
            LOGGER.info("Incident manager i watchdog shutdown");

            harbour.rebuildRosterFromGrid();
            serializer.save(harbour);
            LOGGER.info("Stanje luke serijalizovano u luka.ser");
            exportCsv();
            LOGGER.info("shutdown() zavrseno");
            shutdownFinished = true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOGGER.log(Level.SEVERE, "Simulation shutdown bio je prekinut prije nego sto je okoncao", e);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Neuspjesni shutdown simulacije", e);
        } finally {
            endTracker.shutdownExecutor();
        }
    }

    private void exportCsv() {
        try {
            new CSVBiller().export(harbour.getBillingLedger().getRecords(), CSV_FILE);
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Neuspjesno eksportovanje CSV racuna " + CSV_FILE, e);
        }
    }

    public boolean isShutdownComplete() {
        return shutdownStarted;
    }

    /**
     * kontrolise da li se simulacija zapravo ugasila. Gleda da li se sve serijalizovalo, da li su se sve
     * niti joinovale
     */
    public boolean isShutdownFinished() {
        return shutdownFinished;
    }
}
