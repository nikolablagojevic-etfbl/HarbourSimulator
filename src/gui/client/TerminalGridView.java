package gui.client;

import harbour.cell.Cell;
import harbour.cell.CellType;
import harbour.grid.HarbourGrid;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import ship.ContainerShip;
import ship.Cruiser;
import ship.Ship;
import ship.ShipStatus;
import ship.Tanker;
import ship.service.CoastalGuard;
import ship.service.Customs;
import ship.service.Firefighter;
import ship.service.ServiceShip;

/**
 * Ova klasa je zaduzena za prikaz terminala. Uzima grid iz Habour-a i prikazuje odgovarajuci dio te matrice
 * gdje se nalazi taj terminal.
 */
public class TerminalGridView {

    private static final int ROWS = 4;
    private static final int COLS = HarbourGrid.COLUMNS;
    private static final double CELL_SIZE = 26;

    private final VBox root;
    private final StackPane[][] cellPanes = new StackPane[ROWS][COLS];
    private final Label[][] cellLabels = new Label[ROWS][COLS];
    private final Tooltip[][] cellTooltips = new Tooltip[ROWS][COLS];
    private final Cell[][] backingCells = new Cell[ROWS][COLS];
    private final String[][] emptySymbols = new String[ROWS][COLS];

    public TerminalGridView(HarbourGrid grid, int terminalIndex) {
        GridPane gridPane = new GridPane();
        gridPane.setHgap(2);
        gridPane.setVgap(2);

        int baseRow = terminalIndex * ROWS;
        for (int localRow = 0; localRow < ROWS; localRow++) {
            for (int col = 0; col < COLS; col++) {
                Cell backing = grid.getCell(baseRow + localRow, col);
                backingCells[localRow][col] = backing;
                emptySymbols[localRow][col] = emptySymbolFor(backing.getType(), col);

                Label label = new Label();
                label.setStyle("-fx-font-size: 9px; -fx-font-weight: bold;");
                StackPane pane = new StackPane(label);
                pane.setPrefSize(CELL_SIZE, CELL_SIZE);
                pane.setMinSize(CELL_SIZE, CELL_SIZE);
                pane.setMaxSize(CELL_SIZE, CELL_SIZE);
                Tooltip tooltip = new Tooltip();
                Tooltip.install(pane, tooltip);

                cellPanes[localRow][col] = pane;
                cellLabels[localRow][col] = label;
                cellTooltips[localRow][col] = tooltip;

                applyBaseStyle(pane, backing.getType());
                gridPane.add(pane, col, localRow);
            }
        }

        Label header = new Label("Terminal " + (terminalIndex + 1));
        header.getStyleClass().add("section-label");
        root = new VBox(6, header, gridPane);
        root.setPadding(new Insets(4, 0, 4, 0));
    }

    public Node getNode() {
        return root;
    }

    /** Updejtuje prikaz plovila u terminalu/gridu */
    public void refresh() {
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                Cell backing = backingCells[row][col];
                Ship occupant = backing.getOccupant();
                StackPane pane = cellPanes[row][col];
                Label label = cellLabels[row][col];
                Tooltip tooltip = cellTooltips[row][col];

                pane.getStyleClass().removeAll("harbour-cell-regular", "harbour-cell-service",
                        "harbour-cell-siren", "harbour-cell-incident", "harbour-cell-caught");
                if (occupant == null) {
                    label.setText(emptySymbols[row][col]);
                    tooltip.setText(backing.getType() == CellType.DOCK ? "Prazan dok" : "");
                } else {
                    label.setText(abbreviate(occupant));
                    tooltip.setText(describe(occupant));
                    ServiceShip role = occupant.getServiceRole();
                    if (occupant.getStatus() == ShipStatus.INCIDENT) {
                        pane.getStyleClass().add("harbour-cell-incident");
                    } else if (occupant.getStatus() == ShipStatus.ESCORTED) {
                        pane.getStyleClass().add("harbour-cell-caught");
                    } else if (role != null && role.isSiren()) {
                        pane.getStyleClass().add("harbour-cell-siren");
                    } else if (role != null) {
                        pane.getStyleClass().add("harbour-cell-service");
                    } else {
                        pane.getStyleClass().add("harbour-cell-regular");
                    }
                }
            }
        }
    }

    /** Metoda emptySymbolFor dodjeljuje svakoj celiji odgovarajuci sibol. Koristi enum CellType kako bi odredila.
     * Up ima strelicu dolje a down strelicu gore jer su terminali poredjani tako da je prvi terminal na vrhu ekrana,
     * te brod kako prolazi dalje kroz luku efektivno ide dolje, iako je rijec up zamisljena da reprezentuje dalje
     * a down nazad.
     */
    private static String emptySymbolFor(CellType type, int col) {
        return switch (type) {
            case DOCK -> "*";
            case UP -> "▼";
            case DOWN -> "▲";
            case RIGHT -> "▶";
            case LEFT -> "◀";
            case TURNING_POINT -> col == 1 ? "▼" : "▶";
        };
    }

    private void applyBaseStyle(StackPane pane, CellType type) {
        pane.getStyleClass().add("harbour-cell");
        switch (type) {
            case DOCK -> pane.getStyleClass().add("harbour-cell-dock");
            case TURNING_POINT -> pane.getStyleClass().add("harbour-cell-turning");
            case UP, DOWN, LEFT, RIGHT -> pane.getStyleClass().add("harbour-cell-lane");
        }
    }

    /**
     * Drzavna plovila - prikazi samo vrstu drzavnog plovila + R za rotaciju
     * Obicna plovila - prikazi skracenicu tipa plovila.
     */
    private static String abbreviate(Ship ship) {
        ServiceShip role = ship.getServiceRole();
        String label;
        if (role instanceof Firefighter) {
            label = "V";
        } else if (role instanceof CoastalGuard) {
            label = "OS";
        } else if (role instanceof Customs) {
            label = "C";
        } else if (ship instanceof Tanker) {
            label = "T";
        } else if (ship instanceof ContainerShip) {
            label = "KB";
        } else if (ship instanceof Cruiser) {
            label = "K";
        } else {
            label = "?";
        }
        if (role != null && role.isSiren()) {
            label += "R";
        }
        return label;
    }

    private static String describe(Ship ship) {
        StringBuilder sb = new StringBuilder();
        sb.append(ship.getName()).append(" (IMO ").append(ship.getImo()).append(")\n");
        sb.append("Stanje: ").append(stateLabel(ship.getStatus())).append("\n");
        sb.append(String.format("Brzina: %.2f", ship.getSpeed())).append("\n");
        sb.append("Smjer: ").append(ship.getDirection()).append("\n");
        sb.append("Preticanje (overtaking): ").append(ship.isOvertaking()).append("\n");
        sb.append("Zaglavljen (stuck): ").append(ship.isStuck());
        ServiceShip role = ship.getServiceRole();
        if (role != null) {
            sb.append("\nUloga: ").append(role.getClass().getSimpleName());
            if (role.isSiren()) {
                sb.append(" (sirena uključena)");
            }
        }
        return sb.toString();
    }

    /**
     * prebacuje ShipStatus enum u stringove koji su prevodi na srpskom. Ovo ce se prikazati u pop-up kutiji
     * kada misom hoverujemo preko odredjenog plovila (describe metoda).
     */

    private static String stateLabel(ShipStatus status) {
        return switch (status) {
            case ENTERING -> "Ulazi u luku";
            case DOCKED -> "Privezan";
            case EXITING -> "Napušta luku";
            case ESCORTED -> "Uhvaćeno (traženo plovilo)";
            case INCIDENT -> "Nezgoda -- čeka uviđaj";
            case RESPONDING -> "Ide ka mjestu nezgode";
            case EXITED -> "Izašao iz luke";
        };
    }
}
