package ship;

import java.io.Serializable;
import java.time.Instant;

/**
 * Klasa ticket jeste karta plovila. Pamti kad je usao i izasao radi naplacivanja tarife.
 * Ovi podaci i klasa se ne serijalizuju.
 * Ova klasa se kreira kada plovilo ulazi u luku ili za vec postojeca plovila iz admin panela kada pocne simulacija.
 */
public class Ticket implements Serializable {

    private static final long serialVersionUID = 1L;

    private final Instant entryTime;
    private Instant exitTime;

    public Ticket(Instant entryTime) {
        this.entryTime = entryTime;
    }

    public Instant getEntryTime() {
        return entryTime;
    }

    public Instant getExitTime() {
        return exitTime;
    }

    public void setExitTime(Instant exitTime) {
        this.exitTime = exitTime;
    }

    public boolean isClosed() {
        return exitTime != null;
    }
}
