package ship.billing;

import java.time.Instant;

/** Predstavlja stavku racuna, tj. tarifu za jedan brod. */
public class FeeRecord {

    private final String shipName;
    private final String imo;
    private final Instant entryTime;
    private final Instant exitTime;
    private final double billedHours;
    private final double price;

    public FeeRecord(String shipName, String imo, Instant entryTime, Instant exitTime,
                      double billedHours, double price) {
        this.shipName = shipName;
        this.imo = imo;
        this.entryTime = entryTime;
        this.exitTime = exitTime;
        this.billedHours = billedHours;
        this.price = price;
    }

    //geteri i seteri

    public String getShipName() {
        return shipName;
    }

    public String getImo() {
        return imo;
    }

    public Instant getEntryTime() {
        return entryTime;
    }

    public Instant getExitTime() {
        return exitTime;
    }

    public double getBilledHours() {
        return billedHours;
    }

    public double getPrice() {
        return price;
    }
}
