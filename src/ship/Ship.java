package ship;

import harbour.cell.Cell;
import harbour.grid.HarbourGrid;
import ship.service.ServiceShip;
import ship.service.ShipPriority;

import java.io.Serializable;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.logging.Level;
import java.util.logging.Logger;

/**

 * Roditeljska apstraktna klasa za plovilo. Svako plovilo predstavlja zasebnu nit. Ovdje je definisana run metoda.
 * Run metoda ove klase delegira logiku kretanja klasi DefaultMovementEngine.
 * Podklase su odredjene po vrsti plovila,
 * a drzavna plovila su rijesena kompozicijom u promjenljivo serviceShip.
 */
public abstract class Ship implements Runnable, Serializable {

    private static final long serialVersionUID = 1L;
    private static final Logger LOGGER = Logger.getLogger(Ship.class.getName());


    private static final long BASE_TICK_MS = 800;
    public static final double MIN_SPEED = 0.5;
    public static final double MAX_SPEED = 2.0;

    private String imo;
    private String name;
    private String engineNumber;
    private String registrationNumber;
    private String photoPath;
    private final double speed;

    /**
     *  Moze biti null - tada nije drzavno plovilo. Ako != null onda jeste.
     *  Kompozicija + polimorfisticko ponasanje.
     */
    private ServiceShip serviceRole;

    /**
     *  Tranzientne promjenljive - ne treba se ovo serijaloyovati. Ovo samo ukazuje na stanje plovila tokom
     *  njegovog kretanja po luci.
     */
    private transient volatile Direction direction = Direction.UP;
    private transient volatile boolean overtaking;
    private transient volatile boolean stuck;
    private transient volatile ShipStatus status;
    private transient Ticket ticket;
    private transient volatile Cell currentCell;
    private transient MovementEngine movementEngine;

    /**
     * Svaki brod sadrzi referensu na matricu na kojoj se krece. Ovoj matrici ce se sinhronizovano
     * pristupati u run metodi. Tako samo jedno plovilo ima u momentu monitor da obavi tick
     * (metoda iz DefaultMovementEngine).
     */
    private transient HarbourGrid grid;

    /**
     * Promjenljiva koja postaje true ako je jedna od odabranih plovila da napusti luku.
     * Razlog ubacivanja ove promjenljive jeste ako je plovilo drzavno i ono bude odabrano da dodje na mjesto
     * incidenta, po defaultnoj logici svako drzavno plovilo nakon RESPONDING/INCIDENT dobija status entering.
     * Ovo moze da natjera simulaciju da se neprekidno izvrsava, te ova promjnljiva sluzi da se umjesto na
     * defaultni ENTERING, brod koji je imao EXITING vrati na EXITING stanje.
     */
    private transient volatile boolean markedToLeave;

    protected Ship(String imo, String name, String engineNumber, String registrationNumber,
                    String photoPath, double speed) {
        this.imo = Objects.requireNonNull(imo, "imo");
        this.name = Objects.requireNonNull(name, "name");
        this.engineNumber = Objects.requireNonNull(engineNumber, "engineNumber");
        this.registrationNumber = Objects.requireNonNull(registrationNumber, "registrationNumber");
        this.photoPath = photoPath;
        this.speed = speed;
    }

    /** ova funkcija generise nasumicnu brzinu */
    public static double randomSpeed() {
        return ThreadLocalRandom.current().nextDouble(MIN_SPEED, MAX_SPEED);
    }

    /**
     * Apstraktna metoda koja ce biti redefinisana u Tanker, Cruiser i ContainerShip klasi.
     * Odredjuje da li je odredjeno drzavno plovilo dozvoljeno za taj tip plovila.
     */
    public abstract boolean isRoleAllowed(ShipPriority role);

    /**
     * Da se dobije prioritet broda
     */

    public ShipPriority getEffectivePriority() {
        return serviceRole != null ? serviceRole.getPriority() : ShipPriority.REGULAR;
    }

    /**
     * computeOvertakeCells racuna koliko treba celija u suprotnoj traki da bi brod mogao preteci drugi brod.
     * Ako je brzina plovila iza manja od plovila ispred vratice se MAX_VALUE konstanta,
     * sto efektivno znaci da ne moze preteci. Potreban broj celija se dobija formulom
     * potrebna distanca / relativna brzina. Potreba distanca je 2*brzina broda koji pretice.
     */
    public int computeOvertakeCells(Ship ahead) {
        double relativeSpeed = this.speed - ahead.speed;
        if (relativeSpeed <= 0) {
            return Integer.MAX_VALUE;
        }
        double cellsNeeded = (2.0 * this.speed) / relativeSpeed;
        return Math.max(1, (int) Math.ceil(cellsNeeded));
    }


    //racuna koliko ce thread spavati ovisno od vremenskog skaliranja i brzine broda
    private long computeSleepMillis() {
        double scale = movementEngine != null ? movementEngine.getTickScale() : 1.0;
        long ms = Math.round(BASE_TICK_MS / speed * scale);
        return ms;
    }

    @Override
    public void run() {
        try {
            while (status != ShipStatus.EXITED && !Thread.currentThread().isInterrupted()) {
                if (movementEngine != null && grid != null) {
                    synchronized (grid) {
                        movementEngine.tick(this);
                    }
                }
                Thread.sleep(computeSleepMillis());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            LOGGER.log(Level.SEVERE, "Plovilo " + imo + " nit je naglo terminirana", e);
        }
    }

    // geteri i seteri

    public String getImo() {
        return imo;
    }

    public void setImo(String imo) {
        this.imo = Objects.requireNonNull(imo, "imo");
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    public String getEngineNumber() {
        return engineNumber;
    }

    public void setEngineNumber(String engineNumber) {
        this.engineNumber = Objects.requireNonNull(engineNumber, "engineNumber");
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public void setRegistrationNumber(String registrationNumber) {
        this.registrationNumber = Objects.requireNonNull(registrationNumber, "registrationNumber");
    }


    public String getPhotoPath() {
        return photoPath;
    }

    public void setPhotoPath(String photoPath) {
        this.photoPath = photoPath;
    }

    public double getSpeed() {
        return speed;
    }

    public ServiceShip getServiceRole() {
        return serviceRole;
    }

    public void setServiceRole(ServiceShip serviceRole) {
        this.serviceRole = serviceRole;
    }

    public boolean isServiceShip() {
        return serviceRole != null;
    }

    public Direction getDirection() {
        return direction;
    }

    public void setDirection(Direction direction) {
        this.direction = direction;
    }

    public boolean isOvertaking() {
        return overtaking;
    }

    public void setOvertaking(boolean overtaking) {
        this.overtaking = overtaking;
    }

    public boolean isStuck() {
        return stuck;
    }

    public void setStuck(boolean stuck) {
        this.stuck = stuck;
    }

    public ShipStatus getStatus() {
        return status;
    }

    public void setStatus(ShipStatus status) {
        this.status = status;
    }

    public boolean isMarkedToLeave() {
        return markedToLeave;
    }

    public void setMarkedToLeave(boolean markedToLeave) {
        this.markedToLeave = markedToLeave;
    }

    public Ticket getTicket() {
        return ticket;
    }

    public void setTicket(Ticket ticket) {
        this.ticket = ticket;
    }

    public Cell getCurrentCell() {
        return currentCell;
    }

    public void setCurrentCell(Cell currentCell) {
        this.currentCell = currentCell;
    }

    public void setMovementEngine(MovementEngine movementEngine) {
        this.movementEngine = movementEngine;
    }

    public HarbourGrid getGrid() {
        return grid;
    }

    public void setGrid(HarbourGrid grid) {
        this.grid = grid;
    }

    @Override
    public String toString() {
        return name + " (" + imo + ")";
    }
}
