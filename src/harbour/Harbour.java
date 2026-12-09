package harbour;

import harbour.cell.Cell;
import harbour.grid.HarbourGrid;
import harbour.incident.IncidentBinaryStore;
import harbour.incident.IncidentManager;
import harbour.movement.DeadlockWatchdog;
import harbour.movement.DefaultMovementEngine;
import harbour.movement.SimulationEndListener;
import harbour.terminal.Terminal;
import ship.Direction;
import ship.Ship;
import ship.ShipStatus;
import ship.Ticket;
import ship.billing.BillingLedger;
import ship.billing.TimeScale;
import ship.service.CoastalGuard;
import ship.service.WantedList;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ova klasa logicki predstavlja luku i objedinjuje sve na jednom mjestu, no po funkcionalnosti ovo je najosnovniji
 * nivo apstrakcije. Ovu klasu nije potrebno serijalizovati
 */
public class Harbour {

    private static final Logger LOGGER = Logger.getLogger(Harbour.class.getName());

    /** brodovi po indeksu terminala -> ovo su brodovi koje korisnik kreira u Admin panelu */
    private final Map<Integer, List<Ship>> terminalRoster;

    private HarbourGrid grid;
    private Map<Integer, Terminal> terminals;
    private List<Ship> activeShips = new CopyOnWriteArrayList<>();
    private BillingLedger billingLedger;
    private TimeScale timeScale;
    private WantedList wantedList;
    private DefaultMovementEngine movementEngine;
    private IncidentManager incidentManager;
    private DeadlockWatchdog watchdog;

    public Harbour() {
        this(new LinkedHashMap<>());
    }

    public Harbour(Map<Integer, List<Ship>> terminalRoster) {
        this.terminalRoster = terminalRoster;
    }

    // dodaje brod na odredjen terminal

    public void addShipToTerminal(int terminalIndex, Ship ship) {
        terminalRoster.computeIfAbsent(terminalIndex, k -> new ArrayList<>()).add(ship);
    }

    //ukida brod sa terminala
    public boolean removeShipFromTerminal(int terminalIndex, Ship ship) {
        List<Ship> ships = terminalRoster.get(terminalIndex);
        return ships != null && ships.remove(ship);
    }

    public List<Ship> getRoster(int terminalIndex) {
        return terminalRoster.getOrDefault(terminalIndex, List.of());
    }

    public Map<Integer, List<Ship>> getTerminalRoster() {
        return terminalRoster;
    }

    //vraca plovila koja ostaju suvicna nakon smanjenja broja terminala u harbour.properties
    public List<Ship> rosterShipsOutOfBounds(int newTerminalCount) {
        List<Ship> displaced = new ArrayList<>();
        for (Map.Entry<Integer, List<Ship>> entry : terminalRoster.entrySet()) {
            if (entry.getKey() >= newTerminalCount) {
                displaced.addAll(entry.getValue());
            }
        }
        return displaced;
    }

    public void dropTerminalsAtOrAbove(int newTerminalCount) {
        terminalRoster.keySet().removeIf(i -> i >= newTerminalCount);
    }



    /**
     * Kreira mapu, inicijalizuje sva polja. Poziva se u gui dijelu.
     */
    public void startSession(HarbourProperties props, int minShipsPerTerminal, double simSecondsPerHour,
                              double incidentChancePercent, ShipSpawner spawner, SimulationEndListener endListener) {
        this.wantedList = new WantedList(props.getWantedListPath());
        this.grid = new HarbourGrid(props.getTerminalCount());
        this.terminals = grid.buildTerminals();
        this.billingLedger = new BillingLedger();
        this.timeScale = new TimeScale();
        this.timeScale.setSimSecondsPerHour(simSecondsPerHour);
        this.activeShips = new CopyOnWriteArrayList<>();

        this.movementEngine = new DefaultMovementEngine(grid, terminals, billingLedger, timeScale,
                endListener, incidentChancePercent, activeShips);
        this.incidentManager = new IncidentManager(grid, terminals, () -> activeShips, movementEngine,
                new IncidentBinaryStore());
        this.movementEngine.setIncidentManager(incidentManager);
        this.watchdog = new DeadlockWatchdog(grid, () -> activeShips, movementEngine);

        for (int i = 0; i < props.getTerminalCount(); i++) {
            placeTerminalShips(i, minShipsPerTerminal, spawner);
        }
    }

    private void placeTerminalShips(int terminalIndex, int minShipsPerTerminal, ShipSpawner spawner) {
        List<Ship> ships = new ArrayList<>(getRoster(terminalIndex));
        while (ships.size() < minShipsPerTerminal) {
            ships.add(spawner.spawnRandomShip());
        }
        Terminal terminal = terminals.get(terminalIndex);
        List<Cell> freeDocks = new ArrayList<>();
        for (Cell dock : terminal.getDocks()) {
            if (dock.isFree()) {
                freeDocks.add(dock);
            }
        }
        Collections.shuffle(freeDocks);
        Collections.shuffle(ships);

        int placed = 0;
        for (Ship ship : ships) {
            if (placed >= freeDocks.size()) {
                LOGGER.log(Level.WARNING, "Terminal {0} ima vise plovila ({1}) nego slobodnih dokova ({2}); "
                        + "visak ostaje nerasporedjen.", new Object[]{terminalIndex, ships.size(), freeDocks.size()});
                break;
            }
            placeShip(ship, freeDocks.get(placed++));
        }
    }

    private void placeShip(Ship ship, Cell dock) {
        dock.setOccupant(ship);
        ship.setCurrentCell(dock);
        ship.setStatus(ShipStatus.DOCKED);
        ship.setDirection(Direction.DOCKED);
        ship.setTicket(new Ticket(Instant.now()));
        ship.setMovementEngine(movementEngine);
        ship.setGrid(grid);
        if (ship.getServiceRole() instanceof CoastalGuard guard) {
            guard.setWantedList(wantedList);
        }
        activeShips.add(ship);
    }

    //dodaje brod na [0][1] -> ulaz
    public boolean addShipAtEntry(Ship ship) {
        synchronized (grid) {
            Cell entry = grid.getCell(0, 1);
            if (!entry.isFree()) {
                return false;
            }
            entry.setOccupant(ship);
            ship.setCurrentCell(entry);
            ship.setDirection(Direction.UP);
            ship.setStatus(ShipStatus.ENTERING);
            ship.setTicket(new Ticket(Instant.now()));
            ship.setMovementEngine(movementEngine);
            ship.setGrid(grid);
            if (ship.getServiceRole() instanceof CoastalGuard guard) {
                guard.setWantedList(wantedList);
            }
            activeShips.add(ship);
            return true;
        }
    }

    // ponovni updejt stanja terminala na kraju simulacije.
    public void rebuildRosterFromGrid() {
        terminalRoster.clear();
        for (Ship ship : activeShips) {
            Cell cell = ship.getCurrentCell();
            if (cell != null && ship.getStatus() == ShipStatus.DOCKED) {
                addShipToTerminal(grid.terminalIndexOf(cell.getRow()), ship);
            }
        }
    }

    //gleda da li je luka puna -> nijedan terminal nema slobodnih mijesta
    public boolean isFull() {
        synchronized (grid) {
            return terminals.values().stream().noneMatch(Terminal::hasFreeDock);
        }
    }

    public Ship shipAt(int row, int col) {
        return grid.inBounds(row, col) ? grid.getCell(row, col).getOccupant() : null;
    }

    public HarbourGrid getGrid() {
        return grid;
    }

    public Map<Integer, Terminal> getTerminals() {
        return terminals;
    }

    public List<Ship> getActiveShips() {
        return activeShips;
    }

    public BillingLedger getBillingLedger() {
        return billingLedger;
    }

    public TimeScale getTimeScale() {
        return timeScale;
    }

    public DefaultMovementEngine getMovementEngine() {
        return movementEngine;
    }

    public IncidentManager getIncidentManager() {
        return incidentManager;
    }

    public DeadlockWatchdog getWatchdog() {
        return watchdog;
    }
}
