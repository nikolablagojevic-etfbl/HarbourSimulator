package ship;

/**
 * Interface MovementEngine sluzi kao posrednik izmedju plovila i luke i njegove logike kretanja koja se
 * nalazi u klasi DefaultMovementEngine koja implementira ovaj interface.
 */
public interface MovementEngine {
    void tick(Ship ship) throws InterruptedException;

    double getTickScale();
}
