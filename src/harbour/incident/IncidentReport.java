package harbour.incident;

import ship.Ship;

import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.Logger;

public class IncidentReport implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(IncidentReport.class.getName());

    public enum Type {
        COLLISION,
        PURSUIT
    }

    public static class ShipSnapshot implements Serializable {
        private static final long serialVersionUID = 1L;

        private final String imo;
        private final String name;
        private final byte[] photoBytes;

        public ShipSnapshot(Ship ship) {
            this.imo = ship.getImo();
            this.name = ship.getName();
            this.photoBytes = readPhotoBytes(ship.getPhotoPath());
        }

        private static byte[] readPhotoBytes(String photoPath) {
            if (photoPath == null || photoPath.isBlank()) {
                return null;
            }
            try {
                return Files.readAllBytes(Path.of(photoPath));
            } catch (Exception e) {
                LOGGER.log(Level.WARNING, "Neuspjesan zapis slike za uvidjaj: " + photoPath, e);
                return null;
            }
        }

        public String getImo() {
            return imo;
        }

        public String getName() {
            return name;
        }

        public byte[] getPhotoBytes() {
            return photoBytes;
        }
    }

    private final String incidentId;
    private final Type type;
    private final Instant timestamp;
    private final int terminalIndex;
    private final ShipSnapshot[] ships;

    public IncidentReport(String incidentId, Type type, int terminalIndex, Ship... involved) {
        this.incidentId = incidentId;
        this.type = type;
        this.timestamp = Instant.now();
        this.terminalIndex = terminalIndex;
        this.ships = new ShipSnapshot[involved.length];
        for (int i = 0; i < involved.length; i++) {
            this.ships[i] = new ShipSnapshot(involved[i]);
        }
    }

    public String getIncidentId() {
        return incidentId;
    }

    public Type getType() {
        return type;
    }

    public Instant getTimestamp() {
        return timestamp;
    }

    public int getTerminalIndex() {
        return terminalIndex;
    }

    public ShipSnapshot[] getShips() {
        return ships;
    }
}
