package ship.service;

/**
 * Prioritet pri preticanju.
 */
public enum ShipPriority {
    REGULAR(0),
    CUSTOMS(1),
    COASTAL_GUARD(2),
    FIREFIGHTER(3);

    private final int rank;

    ShipPriority(int rank) {
        this.rank = rank;
    }

    public int getRank() {
        return rank;
    }
}
