package harbour.terminal;

import harbour.cell.Cell;

import java.io.Serializable;
import java.util.Collections;
import java.util.List;

/**
 * Predstavlja strukturu za pracenje da li Terminal ima slobodnih mjesta ili ne, i da li je saobracaj
 * zaledjen zbog udesa.
 */
public class Terminal implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int index;
    private final List<Cell> docks;

    //da zaledi sve REGULAR brodove
    private volatile boolean blocked;

    public Terminal(int index, List<Cell> docks) {
        this.index = index;
        this.docks = Collections.unmodifiableList(docks);
    }

    public int getIndex() {
        return index;
    }

    public List<Cell> getDocks() {
        return docks;
    }

    public boolean isBlocked() {
        return blocked;
    }

    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }

    public boolean hasFreeDock() {
        for (Cell dock : docks) {
            if (dock.isFree()) {
                return true;
            }
        }
        return false;
    }

    public int freeDockCount() {
        int count = 0;
        for (Cell dock : docks) {
            if (dock.isFree()) {
                count++;
            }
        }
        return count;
    }

    public int occupiedDockCount() {
        return docks.size() - freeDockCount();
    }
}
