package ke.kyu.campusgrade.server.fault;

import ke.kyu.campusgrade.server.logging.FailureLogger;

import java.util.Objects;

/**
 * Server-side fault handling boundary for logging and classifying unexpected failures.
 */
public class FaultHandler {

    private final FailureLogger failureLogger;

    public FaultHandler(FailureLogger failureLogger) {
        this.failureLogger = Objects.requireNonNull(failureLogger, "failureLogger must not be null");
    }

    public void recordFailure(String component, String operation, String requestId, Throwable cause) {
        failureLogger.logFailure(component, operation, requestId, cause);
    }
}
