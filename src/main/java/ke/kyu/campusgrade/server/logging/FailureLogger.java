package ke.kyu.campusgrade.server.logging;

import java.time.Instant;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Centralized timestamped failure logger for server operations and remote callbacks.
 */
public class FailureLogger {

    private final Logger logger;

    public FailureLogger() {
        this(Logger.getLogger("ke.kyu.campusgrade.failure"));
    }

    public FailureLogger(Logger logger) {
        this.logger = logger;
    }

    public void logFailure(String component, String operation, String requestId, Throwable cause) {
        String req = (requestId == null || requestId.isBlank()) ? "-" : requestId;
        String detail = cause == null ? "unknown error" : cause.getClass().getSimpleName() + ": " + cause.getMessage();
        String message = String.format("[%s] component=%s operation=%s requestId=%s detail=%s",
                Instant.now(), component, operation, req, detail);
        logger.log(Level.WARNING, message, cause);
    }

    public void logInfo(String component, String operation, String message) {
        logger.log(Level.INFO, String.format("[%s] component=%s operation=%s message=%s",
                Instant.now(), component, operation, message));
    }
}
