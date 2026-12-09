package ship.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * WantedLista predstavlja klasu koja ucitava listu wanted IMO brojeva iz txt fajla i sacuva ga u set (tako nema
 * duplikata). Zatim se ista instansa koristi kod svih brodova obalse straze te se koristi contains metoda da se
 * vidi da li je brod zaista wanted.
 */
public class WantedList {

    private static final Logger LOGGER = Logger.getLogger(WantedList.class.getName());

    private final String filePath;
    private final Set<String> wantedImo = ConcurrentHashMap.newKeySet();
    private final Set<String> caughtImo = ConcurrentHashMap.newKeySet();

    public WantedList(String filePath) {
        this.filePath = filePath;
        if (filePath != null) {
            load(filePath);
        }
    }

    private void load(String path) {
        Path file = Path.of(path);
        if (!Files.exists(file)) {
            LOGGER.log(Level.WARNING, "Wantedlist nije pronadjen: {0}", path);
            return;
        }
        try (BufferedReader reader = Files.newBufferedReader(file)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String imo = line.trim();
                if (!imo.isEmpty()) {
                    wantedImo.add(imo);
                }
            }
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Greska u citanju wanted list fajla: " + path, e);
        }
    }

    public boolean isWanted(String imo) {
        return imo != null && wantedImo.contains(imo);
    }

    /** Uklanja uhvacen brod iz wantedIMO seta i ubacuje ga u caught IMO. Razlog - da druga obalska straza ne
     * uhvati isti brod
     */
    public void markCaught(String imo) {
        if (imo != null && wantedImo.remove(imo)) {
            caughtImo.add(imo);
        }
    }

    public boolean isCaught(String imo) {
        return imo != null && caughtImo.contains(imo);
    }

    public String getFilePath() {
        return filePath;
    }

    /** Broj wanted plovila. */
    public int size() {
        return wantedImo.size();
    }
}
