package util;

import java.io.IOException;
import java.util.logging.FileHandler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

public final class LoggingConfig {

    private static volatile boolean initialized = false;

    private LoggingConfig() {
    }

    public static synchronized void init() {
        if (initialized) {
            return;
        }
        try {
            FileHandler fileHandler = new FileHandler("error.log", true);
            fileHandler.setFormatter(new SimpleFormatter());
            fileHandler.setLevel(Level.ALL);


            /**
             * Postavlja handler rootLoggera da bude fileHandler. To znaci da ce se error log ispisivati u fajlu
             * error.log.
             */
            Logger rootLogger = Logger.getLogger("");
            rootLogger.addHandler(fileHandler);
            rootLogger.setLevel(Level.INFO);

            initialized = true;
        } catch (IOException e) {
            // Greska u kreiranju error.log fajla
            System.err.println("Greska u inicijalizovanju error.log hendlera: " + e.getMessage());
        }
    }
}
