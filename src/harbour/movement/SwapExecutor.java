package harbour.movement;

import harbour.cell.Cell;
import ship.Ship;

/**
 * Interfejs za zamjenu pozicije 2 plovila kada se zaglave bez da im se promjeni originalni smijer.
 * Implementira ga DefaultMovementEngine a metodu forceSwap koristi DeadlockWatchdog
 */
public interface SwapExecutor {

    //zamjeni poziciju a i b. Ne mijenja im smijer.
    void forceSwap(Ship a, Cell aCell, Ship b, Cell bCell);
}
