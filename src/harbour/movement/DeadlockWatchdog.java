package harbour.movement;

import harbour.cell.Cell;
import harbour.grid.HarbourGrid;
import ship.Direction;
import ship.Ship;
import ship.ShipStatus;
import ship.service.ServiceShip;

import java.util.List;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Razrjesava sve slucajeve kada se plovila zaglave (gridlock tj susretnu se iz suprotnih pravaca a ne mogu se zaobici,
 * i ako se brod greskom nadje, zbog preticanja, u nekom kanalu, npr. nultom a nije mu direction srodan tom kanalu npr. left)
 */
public class DeadlockWatchdog extends Thread {

    private static final Logger LOGGER = Logger.getLogger(DeadlockWatchdog.class.getName());
    private static final long SWEEP_INTERVAL_MS = 300;

    private final HarbourGrid grid;
    private final Supplier<List<Ship>> activeShipsSupplier;
    private final SwapExecutor swapExecutor;

    public DeadlockWatchdog(HarbourGrid grid, Supplier<List<Ship>> activeShipsSupplier,
                             SwapExecutor swapExecutor) {
        super("DeadlockWatchdog");
        this.grid = grid;
        this.activeShipsSupplier = activeShipsSupplier;
        this.swapExecutor = swapExecutor;
        setDaemon(true);
    }

    @Override
    public void run() {
        while (!isInterrupted()) {
            try {
                Thread.sleep(SWEEP_INTERVAL_MS);
                synchronized (grid) {
                    sweep();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                LOGGER.log(Level.SEVERE, "DeadlockWatchdog neuspjesno skeniranje", e);
            }
        }
    }

    private void sweep() {
        List<Ship> ships = activeShipsSupplier.get();
        for (Ship ship : ships) {
            detect(ship);
        }
        for (Ship ship : ships) {
            if (ship.isStuck()) {
                resolve(ship);
            }
        }
        resolveHeadOnFaceOffs(ships);
        for (Ship ship : ships) {
            fixColumn16Reversal(ship);
            fixLastRowColumn0Reversal(ship);
            forbidNonPrivilegedUpOvertake(ship);
            fixInvalidDockedShip(ship);
            fixColumnZeroDirection(ship);
            fixTerminalBodyDirection(ship);
        }
        fixHarbourMouthJam();
    }

    //Ispravlja gresku ako se brod nalazi u nultoj koloni a ima direction LEFT/RIGHT
    private void fixColumnZeroDirection(Ship ship) {
        Cell cell = ship.getCurrentCell();
        if (cell == null || cell.getCol() != 0) {
            return;
        }
        Direction dir = ship.getDirection();
        if (dir == Direction.LEFT || dir == Direction.RIGHT) {
            Direction inferred = GridNavigation.directionFor(cell.getType());
            if (inferred != null) {
                ship.setDirection(inferred);
            }
        }
    }


    private void fixTerminalBodyDirection(Ship ship) {
        Cell cell = ship.getCurrentCell();
        if (cell == null || cell.getCol() < 2 || cell.getCol() > HarbourGrid.COLUMNS - 1) {
            return;
        }
        Direction dir = ship.getDirection();
        if (dir == Direction.UP || dir == Direction.DOWN) {
            Direction inferred = GridNavigation.directionFor(cell.getType());
            if (inferred != null) {
                ship.setDirection(inferred);
            }
        }
    }

    // ENTERING se nalazi na izlazu a EXITING na ulazu. Da nema ove metode ova 2 plovila bi se trajno zaglavila na ulazu
    //i tako bi simulacija tekla u beskonacnost.
    private void fixHarbourMouthJam() {
        Cell mouth = grid.getCell(0, 0);
        Cell entry = grid.getCell(0, 1);
        Ship atMouth = mouth.getOccupant();
        Ship atEntry = entry.getOccupant();
        if (atMouth == null || atEntry == null || atMouth.getStatus() != ShipStatus.ENTERING) {
            return;
        }
        ShipStatus entryStatus = atEntry.getStatus();
        if (entryStatus != ShipStatus.EXITING && entryStatus != ShipStatus.ESCORTED) {
            return;
        }
        mouth.setOccupant(atEntry);
        entry.setOccupant(atMouth);
        atMouth.setCurrentCell(entry);
        atEntry.setCurrentCell(mouth);
        atMouth.setDirection(Direction.UP);
        atEntry.setDirection(Direction.DOWN);
    }


     //Ako se brod priveze tamo gdje ne treba
    private void fixInvalidDockedShip(Ship ship) {
        if (ship.getStatus() != ShipStatus.DOCKED) {
            return;
        }
        Cell cell = ship.getCurrentCell();
        if (cell == null) {
            return;
        }
        int rowInTerminal = cell.getRow() % HarbourGrid.ROWS_PER_TERMINAL;
        if (cell.getCol() <= 1 || rowInTerminal == 1 || rowInTerminal == 2) {
            ship.setStatus(ShipStatus.ENTERING);
            Direction inferred = GridNavigation.directionFor(cell.getType());
            ship.setDirection(inferred != null ? inferred : Direction.UP);
        }
    }


    private void fixColumn16Reversal(Ship ship) {
        Cell cell = ship.getCurrentCell();
        if (cell == null) {
            return;
        }
        boolean atColumn16 = cell.getCol() == HarbourGrid.COLUMNS - 1;
        boolean atLeftLaneRow = cell.getRow() % HarbourGrid.ROWS_PER_TERMINAL == 2;
        if (atColumn16 && atLeftLaneRow && ship.getDirection() == Direction.RIGHT) {
            ship.setDirection(Direction.LEFT);
            ship.setOvertaking(false);
        }
    }


    private void fixLastRowColumn0Reversal(Ship ship) {
        Cell cell = ship.getCurrentCell();
        if (cell == null) {
            return;
        }
        if (cell.getRow() == grid.getRows() - 1 && cell.getCol() == 0
                && ship.getDirection() == Direction.UP) {
            ship.setDirection(Direction.DOWN);
            ship.setOvertaking(false);
        }
    }


    private void forbidNonPrivilegedUpOvertake(Ship ship) {
        if (!ship.isOvertaking() || ship.getDirection() != Direction.UP) {
            return;
        }
        ServiceShip role = ship.getServiceRole();
        boolean privileged = role != null && role.isSiren();
        if (!privileged) {
            ship.setOvertaking(false);
        }
    }


    private void resolveHeadOnFaceOffs(List<Ship> ships) {
        for (Ship a : ships) {
            if (!isInTransit(a)) {
                continue;
            }
            Cell aCell = a.getCurrentCell();
            Direction aDir = a.getDirection();
            if (aCell == null || aDir == null || aDir == Direction.DOCKED) {
                continue;
            }
            Cell bCell = GridNavigation.nextCellInLane(grid, aCell, aDir);
            if (bCell == null) {
                continue;
            }
            Ship b = bCell.getOccupant();
            if (b == null || b.getImo().compareTo(a.getImo()) <= 0) {
                continue;
            }
            if (!isInTransit(b)) {
                continue;
            }
            Direction bDir = b.getDirection();
            if (bDir == null || bDir == Direction.DOCKED) {
                continue;
            }
            Cell bNext = GridNavigation.nextCellInLane(grid, bCell, bDir);
            if (!aCell.equals(bNext)) {
                continue;
            }
            aCell.setOccupant(b);
            bCell.setOccupant(a);
            a.setCurrentCell(bCell);
            b.setCurrentCell(aCell);
        }
    }


    private boolean isInTransit(Ship ship) {
        ShipStatus status = ship.getStatus();
        return status == ShipStatus.ENTERING || status == ShipStatus.EXITING
                || status == ShipStatus.ESCORTED;
    }

    private void detect(Ship ship) {
        if (!isInTransit(ship)) {
            ship.setStuck(false);
            return;
        }
        Cell current = ship.getCurrentCell();
        Direction dir = ship.getDirection();
        if (current == null || dir == null || dir == Direction.DOCKED) {
            ship.setStuck(false);
            return;
        }
        Cell next = GridNavigation.nextCellInLane(grid, current, dir);
        Cell home = GridNavigation.pairedLaneCell(grid, current);
        boolean nextOccupied = next != null && !next.isFree();
        boolean homeOccupied = home != null && !home.isFree();
        ship.setStuck(nextOccupied && homeOccupied);
    }

    private void resolve(Ship stuckShip) {
        Cell current = stuckShip.getCurrentCell();
        if (current == null) {
            stuckShip.setStuck(false);
            return;
        }
        Cell home = GridNavigation.pairedLaneCell(grid, current);
        if (home == null) {
            stuckShip.setStuck(false);
            return;
        }
        Ship occupant = home.getOccupant();
        if (occupant == null) {
            stuckShip.setStuck(false);
            return;
        }

        ShipStatus occupantStatus = occupant.getStatus();
        if (occupantStatus == ShipStatus.RESPONDING || occupantStatus == ShipStatus.INCIDENT) {
            return;
        }
        Direction occupantDir = occupant.getDirection();
        if (occupantDir == null || occupantDir == Direction.DOCKED) {
            return;
        }
        Cell occupantNext = GridNavigation.nextCellInLane(grid, home, occupantDir);
        boolean occupantCanAdvance = occupantNext != null && occupantNext.isFree();
        if (occupantCanAdvance) {
            return;
        }
        swapExecutor.forceSwap(stuckShip, current, occupant, home);
    }
}
