package harbour.incident;

import java.io.IOException;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;


public class IncidentBinaryStore {

    private static final Logger LOGGER = Logger.getLogger(IncidentBinaryStore.class.getName());
    private static final String SUBFOLDER = "harbour-incidents";

    private final Path directory;
    private final AtomicLong sequence = new AtomicLong();

    public IncidentBinaryStore() {
        this(Path.of(System.getProperty("user.home"), SUBFOLDER));
    }

    IncidentBinaryStore(Path directory) {
        this.directory = directory;
    }

    public String nextIncidentId() {
        return "incident-" + System.currentTimeMillis() + "-" + sequence.incrementAndGet();
    }

    public void save(IncidentReport report) {
        try {
            Files.createDirectories(directory);
            Path file = directory.resolve(report.getIncidentId() + ".dat");
            try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(file))) {
                out.writeObject(report);
            }
        } catch (IOException e) {
            LOGGER.log(Level.SEVERE, "Nespjesno pisanje izvjestaja " + report.getIncidentId(), e);
        }
    }

    public Path getDirectory() {
        return directory;
    }
}
