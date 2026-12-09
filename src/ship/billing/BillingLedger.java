package ship.billing;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Klasa koja sluzi kao sredstvo za GUI prikaz racuna.
 */
public class BillingLedger {

    private final List<FeeRecord> records = new CopyOnWriteArrayList<>();

    public void add(FeeRecord record) {
        records.add(record);
    }

    public List<FeeRecord> getRecords() {
        return records;
    }

    public double getTotalRevenue() {
        double total = 0;
        for (FeeRecord record : records) {
            total += record.getPrice();
        }
        return total;
    }

    public int size() {
        return records.size();
    }
}
