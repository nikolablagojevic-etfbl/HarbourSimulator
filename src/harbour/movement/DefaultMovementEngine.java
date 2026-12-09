package harbour.movement;

import harbour.cell.Cell;
import harbour.cell.CellType;
import harbour.grid.HarbourGrid;
import harbour.incident.IncidentManager;
import harbour.incident.ResponderDispatcher;
import harbour.terminal.Terminal;
import ship.Direction;
import ship.MovementEngine;
import ship.Ship;
import ship.ShipStatus;
import ship.Ticket;
import ship.billing.BillingLedger;
import ship.billing.FeeCalculator;
import ship.billing.FeeRecord;
import ship.billing.TimeScale;
import ship.service.CoastalGuard;
import ship.service.ServiceShip;
import ship.service.ServiceTickContext;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Metode kretanja po momentu: ocjenjivanje skretanja u terminal, nacin obilaska mape, trazenje slobodnog docka
 * preticanje, racunanje i iniciranje incidenta...
 */
public class DefaultMovementEngine implements MovementEngine, ServiceTickContext, ResponderDispatcher, SwapExecutor {

    private static final Logger LOGGER = Logger.getLogger(DefaultMovementEngine.class.getName());

    private final HarbourGrid grid;
    private final Map<Integer, Terminal> terminals;
    private final BillingLedger billingLedger;
    private final FeeCalculator feeCalculator = new FeeCalculator();
    private final TimeScale timeScale;
    private final SimulationEndListener endListener;
    private final List<Ship> activeShips;
    private volatile IncidentManager incidentManager;
    private volatile double incidentChancePercent;

    private final Map<Ship, Integer> overtakeCountdown = new ConcurrentHashMap<>();

    public DefaultMovementEngine(HarbourGrid grid, Map<Integer, Terminal> terminals,
                                  BillingLedger billingLedger, TimeScale timeScale,
                                  SimulationEndListener endListener, double incidentChancePercent,
                                  List<Ship> activeShips) {
        this.grid = grid;
        this.terminals = terminals;
        this.billingLedger = billingLedger;
        this.timeScale = timeScale;
        this.endListener = endListener;
        this.incidentChancePercent = incidentChancePercent;
        this.activeShips = activeShips;
    }

    public void setIncidentManager(IncidentManager incidentManager) {
        this.incidentManager = incidentManager;
    }

    public void setIncidentChancePercent(double incidentChancePercent) {
        this.incidentChancePercent = incidentChancePercent;
    }


    /**
     * ovo je samo okruzujuca metoda koja se poziva u run metodi plovila. Sve ostale metode su pomocne i indirektno
     * su pozvane ovom metodom. Posto run metoda sinhronizuje pristup HarbourGridu, sve metode ovdje bezbjedno
     * operisu nad matricom.
     */
    @Override
    public void tick(Ship ship) throws InterruptedException {
        try {
            doTick(ship);
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Tick metoda neuspjesna za plovilo " + ship.getImo(), e);
        }
    }

    private void doTick(Ship ship) {
        ShipStatus status = ship.getStatus();
        if (status == ShipStatus.EXITED || status == ShipStatus.INCIDENT) {
            return;
        }
        Cell current = ship.getCurrentCell();
        if (current == null) {
            return;
        }
        boolean privileged = isPrivileged(ship);
        Terminal terminal = terminals.get(grid.terminalIndexOf(current.getRow()));
        if (terminal != null && terminal.isBlocked() && !privileged && current.getCol() >= 2) {
            return; // terminal je zamrznut, vozilo nije servisno, ne krece se.
        }

        if (ship.getServiceRole() != null) {
            ship.getServiceRole().onServiceTick(this, ship);
            status = ship.getStatus();
            if (status == ShipStatus.INCIDENT) {
                return; // uhvaceno WANTED plovilo
            }
        }

        if (current.getType() == CellType.DOCK) {
            if (status == ShipStatus.DOCKED) {
                return; // status plovila je DOCKED, ne krece se
            }
            exitDock(ship, current);
            return;
        }

        //pretice
        if (ship.isOvertaking()) {
            advanceOvertaking(ship, current);
            return;
        }

        // poziva handleTurningPoint()
        if (current.getType() == CellType.TURNING_POINT) {
            handleTurningPoint(ship, current);
            return;
        }

        if (status == ShipStatus.RESPONDING) {
            ServiceShip role = ship.getServiceRole();
            Cell target = role != null ? role.getResponseTarget() : null;
            if (target != null) {
                advanceResponder(ship, current, target);
                return;
            }
        }

        if (status == ShipStatus.ENTERING && tryEnterAdjacentDock(ship, current)) {
            return;
        }

        advanceStraight(ship, current);
    }

    private boolean isPrivileged(Ship ship) {
        ServiceShip role = ship.getServiceRole();
        return role != null && role.isSiren();
    }


    private void handleTurningPoint(Ship ship, Cell current) {
        int row = current.getRow();
        int col = current.getCol();
        if (col == 1) {
            if (row == grid.getRows() - 1) {
                moveIfFree(ship, current, grid.getCell(row, 0), Direction.DOWN);
                return;
            }
            int terminalIndex = grid.terminalIndexOf(row);
            if (shouldEnterTerminal(ship, terminalIndex)) {
                moveIfFree(ship, current, grid.getCell(row, 2), Direction.RIGHT);
            } else if (ship.getStatus() == ShipStatus.RESPONDING) {
                ServiceShip role = ship.getServiceRole();
                Cell target = role != null ? role.getResponseTarget() : null;
                if (target != null) {
                    advanceResponderStep(ship, current, target);
                } else {
                    advanceStraight(ship, current);
                }
            } else {
                advanceStraight(ship, current);
            }
            return;
        }
        //preskakanje sa 4i+1 na 4i+2
        moveIfFree(ship, current, grid.getCell(row + 1, col), Direction.LEFT);
    }

    private boolean shouldEnterTerminal(Ship ship, int terminalIndex) {
        Terminal terminal = terminals.get(terminalIndex);
        if (terminal == null) {
            return false;
        }
        ShipStatus status = ship.getStatus();
        if (status == ShipStatus.RESPONDING) {
            ServiceShip responderRole = ship.getServiceRole();
            Cell target = responderRole != null ? responderRole.getResponseTarget() : null;
            return target != null && grid.terminalIndexOf(target.getRow()) == terminalIndex;
        }
        if (terminal.isBlocked()) {
            return false;
        }
        return switch (status) {
            case ENTERING -> terminal.hasFreeDock();
            case EXITING, ESCORTED -> true;
            default -> false;
        };
    }

    private boolean tryEnterAdjacentDock(Ship ship, Cell current) {
        Cell dock = adjacentDockOf(current);
        if (dock == null) {
            return false;
        }
        if (dock.isFree()) {
            moveShip(ship, current, dock);
            ship.setDirection(Direction.DOCKED);
            ship.setStatus(ShipStatus.DOCKED);
            if (endListener != null) {
                endListener.onShipDocked(ship);
            }
            return true;
        }
        return false;
    }

    private Cell adjacentDockOf(Cell laneCell) {
        if (laneCell.getCol() <= 1) {
            return null; // glavni kanal nema dockova
        }
        int rowInTerminal = laneCell.getRow() % HarbourGrid.ROWS_PER_TERMINAL;
        if (rowInTerminal == 1) {
            return grid.getCell(laneCell.getRow() - 1, laneCell.getCol());
        }
        if (rowInTerminal == 2) {
            return grid.getCell(laneCell.getRow() + 1, laneCell.getCol());
        }
        return null;
    }

    private void exitDock(Ship ship, Cell current) {
        int rowInTerminal = current.getRow() % HarbourGrid.ROWS_PER_TERMINAL;
        Cell laneCell;
        Direction dir;
        if (rowInTerminal == 0) {
            laneCell = grid.getCell(current.getRow() + 1, current.getCol());
            dir = Direction.RIGHT;
        } else {
            laneCell = grid.getCell(current.getRow() - 1, current.getCol());
            dir = Direction.LEFT;
        }
        if (laneCell.isFree()) {
            ship.setDirection(dir);
            moveShip(ship, current, laneCell);
        } else if (isPrivileged(ship)) {
            if (honkSwap(ship, current, laneCell)) {
                ship.setDirection(dir);
            }
        }
    }

    // kretnja + preticanje

    private void advanceStraight(Ship ship, Cell current) {
        Direction dir = ship.getDirection();
        if (dir == null || dir == Direction.DOCKED) {
            return;
        }
        Cell next = GridNavigation.nextCellInLane(grid, current, dir);
        if (next == null) {
            if (dir == Direction.DOWN && current.getRow() == 0 && current.getCol() == 0) {
                exitHarbour(ship, current);
            }
            return;
        }
        Ship blocker = next.getOccupant();
        if (blocker == null) {
            moveIfFree(ship, current, next, dir);
            return;
        }
        if (blocker.getStatus() == ShipStatus.INCIDENT) {
            return;
        }
        if (maybeTriggerIncident(ship, blocker, current)) {
            return;
        }
        attemptOvertake(ship, current, next, blocker);
    }


    private static final int PRIVILEGED_OVERTAKE_CELLS = 5;

    private void attemptOvertake(Ship ship, Cell current, Cell next, Ship blocker) {
        boolean privileged = isPrivileged(ship);
        Direction dir = ship.getDirection();
        //obican brod ne smije da pretice ako mu je smijer UP jer postoji mogucnost da promasi svaki terminal
        if (dir == Direction.UP && !privileged) {
            return;
        }
        int cellsNeeded;
        if (privileged) {
            cellsNeeded = PRIVILEGED_OVERTAKE_CELLS;
        } else {
            if (blocker.getDirection() != dir) {
                return;
            }
            cellsNeeded = ship.computeOvertakeCells(blocker);
            if (cellsNeeded == Integer.MAX_VALUE || !oppositeLaneClear(current, dir, cellsNeeded)) {
                return;
            }
        }
        if (!mergeColumnInBounds(current, dir, cellsNeeded)) {
            return;
        }
        Cell overtakeCell = GridNavigation.pairedLaneCell(grid, current);
        if (overtakeCell == null) {
            return;
        }
        if (overtakeCell.isFree()) {
            ship.setOvertaking(true);
            overtakeCountdown.put(ship, cellsNeeded);
            moveShip(ship, current, overtakeCell);
        } else if (privileged) {
            if (honkSwap(ship, current, overtakeCell)) {
                ship.setOvertaking(true);
                overtakeCountdown.put(ship, cellsNeeded);
            }
        }
    }


    private void advanceOvertaking(Ship ship, Cell current) {
        Direction dir = ship.getDirection();
        Cell next = GridNavigation.nextCellInLane(grid, current, dir);

        Cell home = GridNavigation.homeCellFor(grid, current, dir);

        if (next == null) {
            // nema vise celija. Ako je u maticnom kanalu onda je moguce da je dostigao kraj luke
            //ako ne mora da gleda da se vrati u maticni kanal
            if (home != null && home.equals(current)) {
                if (dir == Direction.DOWN && current.getRow() == 0 && current.getCol() == 0) {
                    exitHarbour(ship, current);
                }
                return;
            }
            tryMergeHome(ship, current, home);
            return;
        }

        int remaining = overtakeCountdown.getOrDefault(ship, 0);
        if (remaining > 0 && next.isFree()) {
            moveShip(ship, current, next);
            overtakeCountdown.put(ship, remaining - 1);
            return;
        }

        tryMergeHome(ship, current, home);
    }


    private void tryMergeHome(Ship ship, Cell current, Cell home) {
        if (home == null) {
            return;
        }
        if (home.equals(current)) {
            // vec u maticnom kanalu -> treba samo postaviti overtaking kao false;
            ship.setOvertaking(false);
            overtakeCountdown.remove(ship);
            return;
        }
        if (home.isFree()) {
            moveShip(ship, current, home);
            ship.setOvertaking(false);
            overtakeCountdown.remove(ship);
        } else if (isPrivileged(ship)) {
            Ship displaced = home.getOccupant();
            if (honkSwap(ship, current, home)) {
                ship.setOvertaking(false);
                overtakeCountdown.remove(ship);
                if (displaced != null) {
                    displaced.setOvertaking(true);
                    overtakeCountdown.put(displaced, PRIVILEGED_OVERTAKE_CELLS);
                }
            }
        }
    }


     //Nece preticati u terminalu ako je target celija van kolone sa indeksom 16 ili sa indeksom 2.
    private static boolean mergeColumnInBounds(Cell current, Direction dir, int cellsNeeded) {
        if (dir == Direction.RIGHT) {
            return current.getCol() + cellsNeeded <= 15;
        }
        if (dir == Direction.LEFT) {
            return current.getCol() - cellsNeeded >= 2;
        }
        return true;
    }

    private boolean oppositeLaneClear(Cell current, Direction dir, int cellsNeeded) {
        Cell probe = current;
        for (int i = 0; i < cellsNeeded; i++) {
            probe = GridNavigation.nextCellInLane(grid, probe, dir);
            if (probe == null || (dir == Direction.LEFT && probe.getCol() < 2)) {
                return false;
            }
            Cell paired = GridNavigation.pairedLaneCell(grid, probe);
            if (paired == null || !paired.isFree()) {
                return false;
            }
        }
        return true;
    }


    //logika kretanja drzavnog plovila koji treba da dodje na mjesto incidenta
    //krece se kao normalan brod sa prioritetom, koristi honk metodu da zamjeni polozaje sa borodom ukoliko mu blokira
    //put. Kada dodje do terminala sa incidentom, odmah teleportuje na celiju koja mu je odredjena kao target
    //stim da koristi honk ako se tu nalazi vec neko plovilo.
    private void advanceResponder(Ship ship, Cell current, Cell target) {
        if (current.equals(target)) {
            return;
        }
        if (grid.terminalIndexOf(current.getRow()) == grid.terminalIndexOf(target.getRow())) {
            honkSwap(ship, current, target);
            return;
        }
        if (current.getType() == CellType.TURNING_POINT) {
            handleTurningPoint(ship, current);
            return;
        }
        advanceResponderStep(ship, current, target);
    }

    private void advanceResponderStep(Ship ship, Cell current, Cell target) {
        Direction dir = ship.getDirection();
        if (dir == null || dir == Direction.DOCKED) {
            return;
        }
        if (current.getCol() <= 1) {
            // ne odbacujemo plovila koja imaju smijer suprotan od mjesta incidenta, zato su potrebne ove
            //dvije varijable natural i required
            Direction natural = current.getCol() == 1 ? Direction.UP : Direction.DOWN;
            Direction required = target.getRow() > current.getRow() ? Direction.UP : Direction.DOWN;
            if (natural != required) {
                Cell otherColumn = grid.getCell(current.getRow(), current.getCol() == 1 ? 0 : 1);
                if (honkSwap(ship, current, otherColumn)) {
                    ship.setDirection(required);
                }
                return;
            }
            ship.setDirection(required);
            dir = required;
        }
        Cell next = GridNavigation.nextCellInLane(grid, current, dir);
        if (next == null) {
            return;
        }
        if (next.isFree()) {
            moveShip(ship, current, next);
        } else {
            honkSwap(ship, current, next);
        }
    }

    @Override
    public void dispatchResponder(Ship ship, Cell parkingCell, Cell incidentAnchor) {
        synchronized (grid) {
            ship.setStatus(ShipStatus.RESPONDING);
            ship.setOvertaking(false);
            overtakeCountdown.remove(ship);
            ServiceShip role = ship.getServiceRole();
            if (role != null) {
                role.sirenOn();
                role.setResponseTarget(parkingCell);
                role.setIncidentAnchor(incidentAnchor);
            }
            Cell current = ship.getCurrentCell();
            if (ship.getDirection() == Direction.DOCKED && current != null) {
                exitDock(ship, current);
            }
        }
    }

    @Override
    public boolean hasArrived(Ship ship) {
        synchronized (grid) {
            ServiceShip role = ship.getServiceRole();
            Cell target = role != null ? role.getResponseTarget() : null;
            Cell current = ship.getCurrentCell();
            return target != null && target.equals(current);
        }
    }

    @Override
    public void releaseResponder(Ship ship) {
        synchronized (grid) {
            ServiceShip role = ship.getServiceRole();
            if (role != null) {
                role.setResponseTarget(null);
                role.setIncidentAnchor(null);
                role.sirenOff();
            }
            //ako je imao EXITING prije RESPONDING onda se to stanje vraca
            ship.setStatus(ship.isMarkedToLeave() ? ShipStatus.EXITING : ShipStatus.ENTERING);
            ship.setOvertaking(false);
            overtakeCountdown.remove(ship);
            Cell current = ship.getCurrentCell();
            if (current != null) {
                syncDirectionToLane(ship, current);
            }
        }
    }

    @Override
    public void releaseCollider(Ship ship) {
        synchronized (grid) {
            ship.setStatus(ShipStatus.EXITING);
        }
    }


    @Override
    public Ship shipToTheRight(Ship self) {
        synchronized (grid) {
            return neighbor(self, relativeDirection(self, 1));
        }
    }

    @Override
    public Ship shipAhead(Ship self) {
        synchronized (grid) {
            Cell current = self.getCurrentCell();
            if (current == null) {
                return null;
            }
            if (self.getDirection() == Direction.DOCKED) {
                Cell dock = current;
                int rowInTerminal = dock.getRow() % HarbourGrid.ROWS_PER_TERMINAL;
                Cell laneCell = rowInTerminal == 0
                        ? grid.getCell(dock.getRow() + 1, dock.getCol())
                        : grid.getCell(dock.getRow() - 1, dock.getCol());
                return laneCell.getOccupant();
            }
            Cell ahead = GridNavigation.nextCellInLane(grid, current, self.getDirection());
            return ahead == null ? null : ahead.getOccupant();
        }
    }

    @Override
    public Ship shipToTheLeft(Ship self) {
        synchronized (grid) {
            return neighbor(self, relativeDirection(self, -1));
        }
    }

    //odredjuje koja je desna,lijeva strana u odnosu na trenutni polozaj
    private Direction relativeDirection(Ship self, int turn) {
        Direction dir = self.getDirection();
        if (dir == null || dir == Direction.DOCKED) {
            return null;
        }
        Direction[] clockwise = {Direction.UP, Direction.RIGHT, Direction.DOWN, Direction.LEFT};
        int index = -1;
        for (int i = 0; i < clockwise.length; i++) {
            if (clockwise[i] == dir) {
                index = i;
                break;
            }
        }
        return clockwise[Math.floorMod(index + turn, clockwise.length)];
    }

    private Ship neighbor(Ship self, Direction relative) {
        if (relative == null) {
            return null;
        }
        Cell current = self.getCurrentCell();
        if (current == null) {
            return null;
        }
        Cell neighborCell = GridNavigation.nextCellInLane(grid, current, relative);
        return neighborCell == null ? null : neighborCell.getOccupant();
    }


    @Override
    public void beginPursuit(Ship guard, Ship wanted) {
        int terminalIndex;
        synchronized (grid) {
            if (wanted.getStatus() == ShipStatus.INCIDENT || wanted.getStatus() == ShipStatus.ESCORTED) {
                return;
            }
            wanted.setStatus(ShipStatus.INCIDENT);
            guard.setStatus(ShipStatus.INCIDENT);
            if (endListener != null) {

                endListener.registerPendingDeparture(wanted);
            }
            ServiceShip guardRole = guard.getServiceRole();
            if (guardRole != null) {
                guardRole.sirenOn();
            }
            if (guardRole instanceof CoastalGuard coastalGuard) {
                coastalGuard.getWantedList().markCaught(wanted.getImo());
            }
            Cell guardCell = guard.getCurrentCell();
            terminalIndex = guardCell != null ? grid.terminalIndexOf(guardCell.getRow()) : -1;
        }
        if (incidentManager != null) {
            incidentManager.recordPursuitCompletion(guard, wanted, terminalIndex);
        }
    }


    private void moveIfFree(Ship ship, Cell from, Cell to, Direction newDirection) {
        if (to.isFree()) {
            ship.setDirection(newDirection);
            moveShip(ship, from, to);
        }
    }

    // ova metoda se poziva u DeadlockWatchdog klasi. Mijenja pozicije 2 broda kada se susretnu iz suprotnih smjerova
    //i kad se kao takvi zaglave.
    @Override
    public void forceSwap(Ship a, Cell aCell, Ship b, Cell bCell) {

        synchronized (grid) {
            aCell.setOccupant(b);
            bCell.setOccupant(a);
            a.setCurrentCell(bCell);
            b.setCurrentCell(aCell);
            a.setOvertaking(true);
            b.setOvertaking(true);
            a.setStuck(false);
            b.setStuck(false);
            overtakeCountdown.put(a, PRIVILEGED_OVERTAKE_CELLS);
            overtakeCountdown.put(b, PRIVILEGED_OVERTAKE_CELLS);
        }
    }

    private boolean honkSwap(Ship mover, Cell from, Cell to) {
        Ship displaced = to.getOccupant();
        if (displaced != null && !canHonk(mover, displaced)) {
            return false;
        }
        if (displaced == null) {
            to.setOccupant(mover);
            mover.setCurrentCell(to);
            from.setOccupant(null);
            return true;
        }
        to.setOccupant(mover);
        mover.setCurrentCell(to);
        from.setOccupant(displaced);
        displaced.setCurrentCell(from);
        return true;
    }

    /**
     * Nema efekta kada drzavno plovilo sa manjim prioritetom svira na drzavno plovilo sa vecim prioritetom.
     * Jedina iznimka jeste kada dodju na mjesto incidenta, ako plovlo sa manjim prioritetom svirne na vozilo sa vecim,
     * zamjenice target celije, tako da ovo sa manjim prioritetom ne ostane da visi i da se u tom stanju incident
     * ne moze razrijesiti.
     */
    private boolean canHonk(Ship mover, Ship displaced) {
        if (displaced.getStatus() == ShipStatus.INCIDENT) {
            return true;
        }
        if (!isPrivileged(displaced)) {
            return true;
        }
        int moverRank = mover.getEffectivePriority().getRank();
        int displacedRank = displaced.getEffectivePriority().getRank();
        boolean moverWins = moverRank != displacedRank
                ? moverRank > displacedRank
                : mover.getImo().compareTo(displaced.getImo()) > 0;
        if (moverWins) {
            return true;
        }
        if (mover.getStatus() == ShipStatus.RESPONDING && displaced.getStatus() == ShipStatus.RESPONDING) {
            ServiceShip moverRole = mover.getServiceRole();
            ServiceShip displacedRole = displaced.getServiceRole();
            if (moverRole != null && displacedRole != null
                    && moverRole.getIncidentAnchor() != null
                    && moverRole.getIncidentAnchor().equals(displacedRole.getIncidentAnchor())) {
                Cell moverTarget = moverRole.getResponseTarget();
                moverRole.setResponseTarget(displacedRole.getResponseTarget());
                displacedRole.setResponseTarget(moverTarget);
            }
        }
        return false;
    }

    private void moveShip(Ship ship, Cell from, Cell to) {
        from.setOccupant(null);
        to.setOccupant(ship);
        ship.setCurrentCell(to);
        syncDirectionToLane(ship, to);
    }


    private void syncDirectionToLane(Ship ship, Cell cell) {
        if (ship.isOvertaking()) {
            return;
        }
        Direction inferred = GridNavigation.directionFor(cell.getType());
        if (inferred != null) {
            ship.setDirection(inferred);
        }
    }

    /**
     * Sansa za incidentom se racuna svaki put kada plovilo pokusa da se pomjeri na celiju koja vec ima plovilo u sebi
     * Vrava true ili false vrijednost
     */
    private boolean maybeTriggerIncident(Ship ship, Ship blocker, Cell shipCell) {
        if (ship.getServiceRole() != null || blocker.getServiceRole() != null) {
            return false;
        }
        if (blocker.getStatus() == ShipStatus.EXITED) {
            return false;
        }
        if (incidentManager == null) {
            return false;
        }
        int roll = ThreadLocalRandom.current().nextInt(1, 101);
        if (roll <= incidentChancePercent) {
            incidentManager.triggerCollision(ship, blocker, shipCell);
            return true;
        }
        return false;
    }

    private void exitHarbour(Ship ship, Cell current) {
        ServiceShip role = ship.getServiceRole();
        boolean sirenOn = role != null && role.isSiren();
        ShipStatus status = ship.getStatus();
        //EXITING I EXCORTED se ponasaju isto u smislu odlaska iz luke
        boolean leaving = status == ShipStatus.EXITING || status == ShipStatus.ESCORTED;

        if (!leaving) {
            if (sirenOn) {
                role.sirenOff();
            }
            teleportToEntry(ship, current);
            return;
        }


        if (sirenOn) {
            role.sirenOff();
        }

        current.setOccupant(null);
        ship.setCurrentCell(null);
        ship.setDirection(Direction.DOCKED);
        ship.setStatus(ShipStatus.EXITED);

        activeShips.remove(ship);

        if (ship.getServiceRole() == null) {
            Ticket ticket = ship.getTicket();
            if (ticket != null) {
                ticket.setExitTime(Instant.now());
                double price = feeCalculator.calculatePrice(ticket, timeScale);
                double hours = feeCalculator.billedHours(ticket, timeScale);
                billingLedger.add(new FeeRecord(ship.getName(), ship.getImo(), ticket.getEntryTime(),
                        ticket.getExitTime(), hours, price));
            }
        }
        if (endListener != null) {
            endListener.onShipExited(ship);
        }
    }

    // ako slucajno dodje brod na kraju a da mu status nije EXITING ili EXCORTED onda ce se ova metoda pozvati
    private void teleportToEntry(Ship ship, Cell current) {
        Cell entry = grid.getCell(0, 1);
        if (entry.isFree()) {
            current.setOccupant(null);
            entry.setOccupant(ship);
            ship.setCurrentCell(entry);
            ship.setDirection(Direction.UP);
        }
    }

    @Override
    public double getTickScale() {
        return Math.max((timeScale.getSimSecondsPerHour() / TimeScale.DEFAULT_SIM_SECONDS_PER_HOUR), 0.4);
    }
}
