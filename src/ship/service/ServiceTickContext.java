package ship.service;

import ship.Ship;

/**
 * Interfejs vezan za ponasanje obalske straze, tj. njeno osmatranje za wanted plovilom.
 */
public interface ServiceTickContext {

    /** Vraca brod/null u celiji desno, ravno i lijevo od self. Implementirane u Default movement engine*/
    Ship shipToTheRight(Ship self);
    Ship shipAhead(Ship self);
    Ship shipToTheLeft(Ship self);

    /** obalska straza koja ga je uhvatila i wanted broj dobijaju prvo status INCIDENT. Zatim pauza za izvjestaj
     * pa wanted ship dobija status EXCORTED. Implementiran u DefaultMovementEngine */
    void beginPursuit(Ship guard, Ship wanted);
}
