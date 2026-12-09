package harbour.movement;

import harbour.cell.Cell;
import harbour.cell.CellType;
import harbour.grid.HarbourGrid;
import ship.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Klasa sa metodama koja se bave pravilima navigacije na mapi.
 */
public final class GridNavigation {

    private GridNavigation() {
    }

    /**
     * Ovisno o pravcu  koji je proslijedjen (direction), odredjuje se koji ce se parametar (row ili col)
     * inkrementovati
     */
    public static Cell nextCellInLane(HarbourGrid grid, Cell current, Direction direction) {
        int row = current.getRow();
        int col = current.getCol();
        switch (direction) {
            case UP -> row++;
            case DOWN -> row--;
            case RIGHT -> col++;
            case LEFT -> col--;
            case DOCKED -> {
                return null;
            }
        }
        return grid.inBounds(row, col) ? grid.getCell(row, col) : null;
    }


    public static Cell previousCellInLane(HarbourGrid grid, Cell current, Direction direction) {
        return nextCellInLane(grid, current, opposite(direction));
    }


    public static Direction opposite(Direction direction) {
        return switch (direction) {
            case UP -> Direction.DOWN;
            case DOWN -> Direction.UP;
            case LEFT -> Direction.RIGHT;
            case RIGHT -> Direction.LEFT;
            case DOCKED -> Direction.DOCKED;
        };
    }

    //odredjuje komsijsku celiju koja je dozvoljena za kretnju. Bice korisno za preticanje.
    public static Cell pairedLaneCell(HarbourGrid grid, Cell cell) {
        int row = cell.getRow();
        int col = cell.getCol();
        if (col == 0) {
            return grid.getCell(row, 1);
        }
        if (col == 1) {
            return grid.getCell(row, 0);
        }
        int rowInTerminal = row % HarbourGrid.ROWS_PER_TERMINAL;
        if (rowInTerminal == 1) {
            return grid.getCell(row + 1, col);
        }
        if (rowInTerminal == 2) {
            return grid.getCell(row - 1, col);
        }
        return null;
    }


    public static Cell homeCellFor(HarbourGrid grid, Cell cell, Direction direction) {
        int row = cell.getRow();
        int col = cell.getCol();
        return switch (direction) {
            case UP -> grid.getCell(row, 1);
            case DOWN -> grid.getCell(row, 0);
            case RIGHT -> grid.getCell(grid.rightLaneRow(grid.terminalIndexOf(row)), col);
            case LEFT -> grid.getCell(grid.leftLaneRow(grid.terminalIndexOf(row)), col);
            case DOCKED -> null;
        };
    }


    public static Direction directionFor(CellType type) {
        return switch (type) {
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
            case RIGHT -> Direction.RIGHT;
            case LEFT -> Direction.LEFT;
            case DOCK, TURNING_POINT -> null;
        };
    }

    //koristi se u IncidetnManager klasi
    public static double distance(Cell a, Cell b) {
        double dr = a.getRow() - b.getRow();
        double dc = a.getCol() - b.getCol();
        return Math.sqrt(dr * dr + dc * dc);
    }

    //pronalazenje susjednih celija nekoj celiji (kad imamo incident pa da odredimo gdje drzavna plovila mogu stati
    public static List<Cell> neighbors(HarbourGrid grid, Cell cell) {
        List<Cell> out = new ArrayList<>(4);
        int row = cell.getRow();
        int col = cell.getCol();
        int[][] offsets = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] off : offsets) {
            int r = row + off[0];
            int c = col + off[1];
            if (grid.inBounds(r, c)) {
                out.add(grid.getCell(r, c));
            }
        }
        return out;
    }
}
