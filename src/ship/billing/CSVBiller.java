package ship.billing;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * eksportuje racun u CSV formatu. Koristi listu FeeRecord-a kako bi to ostvario.
 */
public class CSVBiller {

    private static final String HEADER = "Naziv plovila,IMO,Ulazno vrijeme,Izlazno vrijeme,Provedeno sati,Tarifa";

    public void export(List<FeeRecord> records, Path destination) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(destination, StandardCharsets.UTF_8)) {
            writer.write(HEADER);
            writer.newLine();
            for (FeeRecord record : records) {
                writer.write(String.join(",",
                        escape(record.getShipName()),
                        escape(record.getImo()),
                        String.valueOf(record.getEntryTime()),
                        String.valueOf(record.getExitTime()),
                        String.format("%.2f", record.getBilledHours()),
                        String.format("%.2f", record.getPrice())));
                writer.newLine();
            }
        }
    }

    private String escape(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"")) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }
}
