package harbour.movement;

import ship.Ship;

/**
 * Interfejs koji implementira SimulationEndTracker. Metode pomazu za odredjivanje kraja simulacije.
 */
public interface SimulationEndListener {

    void onShipExited(Ship ship);

    void onShipDocked(Ship ship);

    //za uhvacen brod se koristi ova metoda da i njega registruje kao broda koji mora napustiti luku
    //tako se simulacija nece prijevremeno zavrsiti
    void registerPendingDeparture(Ship ship);
}
