package harbour;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Ova klasa je zaduzena za ucitavanje broja terminala i ime wanted fajla.
 */
public class HarbourProperties {

    private static final Logger LOGGER = Logger.getLogger(HarbourProperties.class.getName());
    private static final Path DEFAULT_FILE = Path.of("harbour.properties");

    private final int terminalCount;
    private final String wantedListPath;

    private HarbourProperties(int terminalCount, String wantedListPath) {
        this.terminalCount = terminalCount;
        this.wantedListPath = wantedListPath;
    }

    public static HarbourProperties loadDefault() {
        return loadFrom(DEFAULT_FILE);
    }

    public static HarbourProperties loadFrom(Path file) {
        Properties props = new Properties();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                LOGGER.log(Level.SEVERE, "Neuspjesno ucitavanje fajla: " + file, e);
            }
        } else {
            LOGGER.log(Level.WARNING, "{0} nije pronadjen; koristi se default", file);
        }
        return fromProperties(props);
    }

    private static HarbourProperties fromProperties(Properties props) {
        int terminalCount = parseTerminalCount(props.getProperty("terminalCount"));
        String wantedListPath = props.getProperty("wantedListPath", "wantedlist.txt");
        return new HarbourProperties(terminalCount, wantedListPath);
    }

    private static int parseTerminalCount(String raw) {
        if (raw == null) {
            return 4;
        }
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1) {
                LOGGER.log(Level.WARNING, "terminalCount={0} nije validan (mora biti >= 1); koristi se defaultnih 4", value);
                return 4;
            }
            return value;
        } catch (NumberFormatException e) {
            LOGGER.log(Level.WARNING, "terminalCount=\"" + raw + "\" nije validan broj; koristi se defaultnih 4", e);
            return 4;
        }
    }

    public int getTerminalCount() {
        return terminalCount;
    }

    public String getWantedListPath() {
        return wantedListPath;
    }
}
