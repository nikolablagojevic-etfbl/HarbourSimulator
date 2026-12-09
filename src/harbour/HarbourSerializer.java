package harbour;

import ship.Ship;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Serijalizuje i deserijalizuje stanje luke, tj. samo terminalRoster (listu plovila po svakom terminalu)
 */
public class HarbourSerializer {

    private static final Logger LOGGER = Logger.getLogger(HarbourSerializer.class.getName());
    private static final Path DEFAULT_FILE = Path.of("luka.ser");

    public void save(Harbour harbour) {
        save(harbour, DEFAULT_FILE);
    }

    public void save(Harbour harbour, Path file) {
        try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file))) {
            out.writeObject(new LinkedHashMap<>(harbour.getTerminalRoster()));
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Neuspjesno serijalizovanje stanja luke na fajlu: " + file, e);
        }
    }

    public Harbour load() {
        return load(DEFAULT_FILE);
    }

    @SuppressWarnings("unchecked")
    public Harbour load(Path file) {
        if (!Files.exists(file)) {
            return new Harbour();
        }
        try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(file))) {
            Map<Integer, List<Ship>> roster = (Map<Integer, List<Ship>>) in.readObject();
            return new Harbour(roster);
        } catch (IOException | ClassNotFoundException e) {
            LOGGER.log(Level.SEVERE, "Neuspjesno deserijalizovanje stanja luke sa " + file + "; starting empty", e);
            return new Harbour();
        }
    }
}
