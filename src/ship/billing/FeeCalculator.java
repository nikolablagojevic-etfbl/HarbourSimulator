package ship.billing;

import ship.Ticket;

import java.time.Duration;

/**
 * Fiksne tarife, kao karta u sustini. 3 sata != 300KM vec 1000 itd.
 */
public class FeeCalculator {

    public static final double TIER1_KM = 100.0;
    public static final double TIER2_KM = 1000.0;
    public static final double TIER3_KM = 2000.0;

    public double billedHours(Ticket ticket, TimeScale timeScale) {
        if (ticket == null || ticket.getExitTime() == null) {
            throw new IllegalArgumentException("Ticket mora da ima definisano vrijeme izlaska");
        }
        double realSeconds = Duration.between(ticket.getEntryTime(), ticket.getExitTime()).toMillis() / 1000.0;
        return timeScale.scaleSecondsToHours(Math.max(0, realSeconds));
    }

    public double calculatePrice(Ticket ticket, TimeScale timeScale) {
        double billedHours = billedHours(ticket, timeScale);

        if (billedHours <= 1.0) {
            return TIER1_KM;
        } else if (billedHours <= 12.0) {
            return TIER2_KM;
        } else {
            return TIER3_KM;
        }
    }
}
