package ship.billing;

/**
 * Klasa za skaliranje vremena koje korisnik unosi
 */
public class TimeScale {

    public static final double DEFAULT_SIM_SECONDS_PER_HOUR = 10.0;

    private volatile double simSecondsPerHour = DEFAULT_SIM_SECONDS_PER_HOUR;

    public double getSimSecondsPerHour() {
        return simSecondsPerHour;
    }

    public void setSimSecondsPerHour(double simSecondsPerHour) {
        if (simSecondsPerHour <= 0) {
            throw new IllegalArgumentException("simSecondsPerHour mora biti pozitivan broj");
        }
        this.simSecondsPerHour = simSecondsPerHour;
    }

    public double scaleSecondsToHours(double realElapsedSeconds) {
        return realElapsedSeconds / simSecondsPerHour;
    }
}
