package harbour.cell;

import ship.Ship;

import java.io.Serializable;

/**
 * Klasa Cell predstavlja jednu celiju u matrici (grid-u). Ona sadrzi informacije o svojoj koordinati, tipu/ulozi,
 * i plovilu koje ju okupira (null ako nema plovila)
 */
public class Cell implements Serializable {

    private static final long serialVersionUID = 1L;


    public static final int GRID_COLUMNS = 17;

    private final int row;
    private final int col;
    private final CellType type;
    private volatile Ship occupant;

    public Cell(int row, int col, CellType type) {
        this.row = row;
        this.col = col;
        this.type = type;
    }

    public int getRow() {
        return row;
    }

    public int getCol() {
        return col;
    }

    public CellType getType() {
        return type;
    }

    public Ship getOccupant() {
        return occupant;
    }

    public void setOccupant(Ship occupant) {
        this.occupant = occupant;
    }

    public boolean isFree() {
        return occupant == null;
    }

    @Override
    public String toString() {
        return "Cell[" + row + "][" + col + "]=" + type;
    }
}
