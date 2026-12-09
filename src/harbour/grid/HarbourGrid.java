package harbour.grid;

import harbour.cell.Cell;
import harbour.cell.CellType;
import harbour.terminal.Terminal;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Sadrzi matricu celija, i ono je zaduzeno za njenu potpunu izgradnju. To ukljucuje i odredjivanje tipa celija
 * na sljedeci nacin:
 * <ul>
 *   <li>col 0 - tip DOWN (glavni kanal, povratni smijer).</li>
 *   <li>col 1 - tip UP (glavni kanal, smijer vodi ka unutrasnjost luke) </li>
 *   <li>col 1 row 4i+1- tip TURNING_POINT (glavni kanal, na ovoj celiji brod gleda hoce li skrenuti u
 *   terminal ili ne.) </li>
 *   <li>col 2..16, row 4i i 4i+3 - DOCK.</li>
 *   <li>col 2..16, row 4i+1 - RIGHT </li>
 *   <li>col 16, row 4i+1 - TURNING POINT (brod prelazi iz reda 4i+1 u red 4i+2 i mijenja pravac </li>
 *   <li>col 2..16, row 4i+2 - LEFT.</li>
 * </ul>
 */
public class HarbourGrid implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int COLUMNS = Cell.GRID_COLUMNS;
    public static final int ROWS_PER_TERMINAL = 4;

    private Cell[][] cells;
    private int terminalCount;

    public HarbourGrid(int terminalCount) {
        build(terminalCount);
    }

    //kreira novu matricu celija na osnovu broja terminala (dimenzije [4*broj terminala][17]
    private void build(int newTerminalCount) {
        if (newTerminalCount < 1) {
            throw new IllegalArgumentException("terminalCount must be >= 1");
        }
        this.terminalCount = newTerminalCount;
        int rows = ROWS_PER_TERMINAL * newTerminalCount;
        this.cells = new Cell[rows][COLUMNS];
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < COLUMNS; col++) {
                cells[row][col] = new Cell(row, col, classify(row, col, rows));
            }
        }
    }

    //pomocna metoda koja se koristi za klasifikovanje tipa celije na osnovu koordinata
    private static CellType classify(int row, int col, int totalRows) {
        int rowInTerminal = row % ROWS_PER_TERMINAL;
        if (col == 0) {
            return CellType.DOWN;
        }
        if (col == 1) {
            if (rowInTerminal == 1 || row == totalRows - 1) {
                return CellType.TURNING_POINT;
            }
            return CellType.UP;
        }
        switch (rowInTerminal) {
            case 0:
            case 3:
                return CellType.DOCK;
            case 1:
                return (col == COLUMNS - 1) ? CellType.TURNING_POINT : CellType.RIGHT;
            case 2:
                return CellType.LEFT;
            default:
                throw new IllegalStateException("unreachable rowInTerminal=" + rowInTerminal);
        }
    }

    public Cell getCell(int row, int col) {
        return cells[row][col];
    }

    public boolean inBounds(int row, int col) {
        return row >= 0 && row < cells.length && col >= 0 && col < COLUMNS;
    }

    public int getRows() {
        return cells.length;
    }

    public int getTerminalCount() {
        return terminalCount;
    }


    public int terminalIndexOf(int row) {
        return row / ROWS_PER_TERMINAL;
    }

    public int topDockRow(int terminalIndex) {
        return ROWS_PER_TERMINAL * terminalIndex;
    }

    public int rightLaneRow(int terminalIndex) {
        return ROWS_PER_TERMINAL * terminalIndex + 1;
    }

    public int leftLaneRow(int terminalIndex) {
        return ROWS_PER_TERMINAL * terminalIndex + 2;
    }

    public int bottomDockRow(int terminalIndex) {
        return ROWS_PER_TERMINAL * terminalIndex + 3;
    }

    //Na osnovu matrice celija kreira terminale. Ova metoda se poziva u startSession metodu u klasi Harbour
    public Map<Integer, Terminal> buildTerminals() {
        Map<Integer, Terminal> terminals = new LinkedHashMap<>();
        for (int i = 0; i < terminalCount; i++) {
            List<Cell> docks = new ArrayList<>();
            int top = topDockRow(i);
            int bottom = bottomDockRow(i);
            for (int col = 2; col < COLUMNS; col++) {
                docks.add(cells[top][col]);
                docks.add(cells[bottom][col]);
            }
            terminals.put(i, new Terminal(i, docks));
        }
        return terminals;
    }
}
