package harbour.incident;

import harbour.cell.Cell;
import harbour.cell.CellType;
import harbour.grid.HarbourGrid;
import harbour.movement.GridNavigation;
import harbour.terminal.Terminal;
import ship.Ship;
import ship.ShipStatus;
import ship.service.CoastalGuard;
import ship.service.Customs;
import ship.service.Firefighter;
import ship.service.ServiceShip;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public class IncidentManager {

    private static final Logger LOGGER = Logger.getLogger(IncidentManager.class.getName());

    private final HarbourGrid grid;
    private final Map<Integer, Terminal> terminals;
    private final Supplier<List<Ship>> activeShipsSupplier;
    private final ResponderDispatcher dispatcher;
    private final IncidentBinaryStore store;
    private final ExecutorService incidentExecutor = Executors.newFixedThreadPool(4,
            r -> new Thread(r, "Incident-Worker"));

    public IncidentManager(HarbourGrid grid, Map<Integer, Terminal> terminals,
                            Supplier<List<Ship>> activeShipsSupplier, ResponderDispatcher dispatcher,
                            IncidentBinaryStore store) {
        this.grid = grid;
        this.terminals = terminals;
        this.activeShipsSupplier = activeShipsSupplier;
        this.dispatcher = dispatcher;
        this.store = store;
    }

    public void triggerCollision(Ship a, Ship b, Cell aCell) {

        Cell bCell;
        synchronized (grid) {
            if (a.getStatus() == ShipStatus.INCIDENT || b.getStatus() == ShipStatus.INCIDENT) {
                return;
            }
            a.setStatus(ShipStatus.INCIDENT);
            b.setStatus(ShipStatus.INCIDENT);
            bCell = b.getCurrentCell();
        }
        if (bCell == null) {
            return;
        }
        int terminalIndex = grid.terminalIndexOf(aCell.getRow());
        Terminal terminal = terminals.get(terminalIndex);
        if (terminal != null) {
            terminal.setBlocked(true);
        }
        incidentExecutor.submit(() -> runCollisionInvestigation(a, b, aCell, bCell, terminalIndex, terminal));
    }

    private static final long DISPATCH_RETRY_MS = 300;
    private static final long DISPATCH_TIMEOUT_MS = TimeUnit.SECONDS.toMillis(60);
    private static final List<Class<? extends ServiceShip>> RESPONDER_ROLES =
            List.of(Firefighter.class, CoastalGuard.class, Customs.class);

    private void runCollisionInvestigation(Ship a, Ship b, Cell aCell, Cell bCell, int terminalIndex,
                                            Terminal terminal) {
        Map<Class<? extends ServiceShip>, Ship> responderByRole = new LinkedHashMap<>();
        try {
            List<Cell> spots = parkingSpotsFor(aCell, bCell);
            long dispatchDeadline = System.currentTimeMillis() + DISPATCH_TIMEOUT_MS;
            while (responderByRole.size() < RESPONDER_ROLES.size()) {
                synchronized (grid) {
                    for (Class<? extends ServiceShip> role : RESPONDER_ROLES) {
                        if (responderByRole.containsKey(role)) {
                            continue;
                        }
                        Ship dispatched = tryDispatch(role, aCell, spots);
                        if (dispatched != null) {
                            responderByRole.put(role, dispatched);
                        }
                    }
                }
                if (responderByRole.size() == RESPONDER_ROLES.size()) {
                    break;
                }

                if (System.currentTimeMillis() > dispatchDeadline) {
                    LOGGER.log(Level.WARNING,
                            "Incident u terminalu {0} nije mogao pronaci sva 3 drzavna plovila u roku 60s; "
                                    + "nastavlja se sa {1}/3",
                            new Object[]{terminalIndex, responderByRole.size()});
                    break;
                }
                Thread.sleep(DISPATCH_RETRY_MS);
            }

            List<Ship> responders = new ArrayList<>(responderByRole.values());
            awaitArrival(responders);

            long durationMs = ThreadLocalRandom.current().nextInt(3000, 10001);
            Thread.sleep(durationMs);

            List<Ship> participants = new ArrayList<>();
            participants.add(a);
            participants.add(b);
            participants.addAll(responders);
            IncidentReport report = new IncidentReport(store.nextIncidentId(), IncidentReport.Type.COLLISION,
                    terminalIndex, participants.toArray(new Ship[0]));
            store.save(report);

            dispatcher.releaseCollider(a);
            dispatcher.releaseCollider(b);
            for (Ship responder : responders) {
                dispatcher.releaseResponder(responder);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Neuspjesno razrjesavanje incidenta na terminalu " + terminalIndex, e);
        } finally {
            if (terminal != null) {
                terminal.setBlocked(false);
            }
        }
    }

    //pauza od 5 sekundi kada se uvidjaj pravi za Wanted plovilo
    private static final long PURSUIT_PAUSE_MS = 5000;

    public void recordPursuitCompletion(Ship guard, Ship wanted, int terminalIndex) {
        incidentExecutor.submit(() -> {
            try {
                Thread.sleep(PURSUIT_PAUSE_MS);

                synchronized (grid) {
                    wanted.setStatus(ShipStatus.ESCORTED);
                    ServiceShip guardRole = guard.getServiceRole();
                    if (guardRole != null) {
                        guardRole.sirenOff();
                    }
                    guard.setStatus(guard.isMarkedToLeave() ? ShipStatus.EXITING : ShipStatus.ENTERING);
                }

                IncidentReport report = new IncidentReport(store.nextIncidentId(), IncidentReport.Type.PURSUIT,
                        terminalIndex, guard, wanted);
                store.save(report);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                LOGGER.log(Level.SEVERE, "Neuspjesan wanted uvidjaj za drzavno plovilo " + guard.getImo(), e);
            }
        });
    }

    //potencijalna parking mjesta za respondere
    private List<Cell> parkingSpotsFor(Cell aCell, Cell bCell) {
        List<Cell> spots = new ArrayList<>();
        addUsableNeighbors(aCell, spots);
        addUsableNeighbors(bCell, spots);
        List<Cell> deduped = new ArrayList<>();
        for (Cell c : spots) {
            if (!deduped.contains(c)) {
                deduped.add(c);
            }
        }
        return deduped;
    }

    private void addUsableNeighbors(Cell cell, List<Cell> out) {
        for (Cell neighbor : GridNavigation.neighbors(grid, cell)) {
            if (neighbor.getType() == CellType.DOCK) {
                continue;
            }
            Ship occupant = neighbor.getOccupant();
            if (occupant != null && occupant.getStatus() == ShipStatus.INCIDENT) {
                continue;
            }
            out.add(neighbor);
        }
    }

    private Ship tryDispatch(Class<? extends ServiceShip> role, Cell incidentCell, List<Cell> spots) {
        if (spots.isEmpty()) {
            return null;
        }
        Ship nearest = findNearestAvailable(role, incidentCell);
        if (nearest == null) {
            return null;
        }
        Cell spot = spots.remove(0);
        dispatcher.dispatchResponder(nearest, spot, incidentCell);
        return nearest;
    }

    //trazenje najblizeg slobodnog drzavnog plovila mjestu incidenta. Ona plovila u istom terminalu mjestu incidenta imaju prednost
    private Ship findNearestAvailable(Class<? extends ServiceShip> role, Cell incidentCell) {
        int incidentTerminal = grid.terminalIndexOf(incidentCell.getRow());
        Ship nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        boolean nearestInTerminal = false;
        for (Ship candidate : activeShipsSupplier.get()) {
            if (!role.isInstance(candidate.getServiceRole())) {
                continue;
            }
            ShipStatus status = candidate.getStatus();
            if (status == ShipStatus.RESPONDING || status == ShipStatus.EXITING
                    || status == ShipStatus.INCIDENT || status == ShipStatus.EXITED
                    || candidate.getCurrentCell() == null) {
                continue;
            }
            Cell candidateCell = candidate.getCurrentCell();
            boolean inTerminal = grid.terminalIndexOf(candidateCell.getRow()) == incidentTerminal;
            double distance = GridNavigation.distance(candidateCell, incidentCell);
            if (nearest == null
                    || (inTerminal && !nearestInTerminal)
                    || (inTerminal == nearestInTerminal && distance < nearestDistance)) {
                nearest = candidate;
                nearestDistance = distance;
                nearestInTerminal = inTerminal;
            }
        }
        return nearest;
    }

    private void awaitArrival(List<Ship> responders) throws InterruptedException {
        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(60);
        for (Ship responder : responders) {
            while (!dispatcher.hasArrived(responder)) {
                if (System.currentTimeMillis() > deadline) {
                    LOGGER.log(Level.WARNING, "Responder {0} nije dosao do incidenta na vrijeme; nastavlja se simulacija",
                            responder.getImo());
                    return;
                }
                Thread.sleep(150);
            }
        }
    }

    public void shutdown() {
        incidentExecutor.shutdownNow();
        try {
            incidentExecutor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
