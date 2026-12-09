package harbour.incident;

import harbour.cell.Cell;
import ship.Ship;

/**
 * Interfejs vezan za slanje drzavnog plovila na lice uvidjaja. Implementira ga DefaultMovementAgent klasa
 */
public interface ResponderDispatcher {


    void dispatchResponder(Ship ship, Cell parkingCell, Cell incidentAnchor);

    boolean hasArrived(Ship ship);

    void releaseResponder(Ship ship);

    void releaseCollider(Ship ship);
}
