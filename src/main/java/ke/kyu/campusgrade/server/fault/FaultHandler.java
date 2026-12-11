package ke.kyu.campusgrade.server.fault;

import ke.kyu.campusgrade.common.exception.CampusGradeException;
import ke.kyu.campusgrade.server.logging.FailureLogger;

import java.rmi.AccessException;
import java.rmi.NoSuchObjectException;
import java.rmi.RemoteException;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

/**
 * Centralized fault handling boundary that classifies exceptions, logs them with
 * timestamps through {@link FailureLogger}, and advises callers whether to retry.
 *
 * Key rule: a {@link RemoteException} does not prove the server did nothing. Retries
 * therefore always reuse the same request ID so the server-side
 * {@code RequestDeduplicationStore} can recognize them.
 */
public class FaultHandler {

    public enum Decision { RETRY, FAIL }

    /** What we can safely conclude about the server's state after the failure. */
    public enum ServerOutcome { NOT_EXECUTED, UNKNOWN, REJECTED }

    public record Classification(Decision decision, ServerOutcome serverOutcome, String reason) { }

    private final FailureLogger failureLogger;
    private final Predicate<Throwable> businessRejection;

    public FaultHandler(FailureLogger failureLogger) {
        this(failureLogger, t -> t instanceof CampusGradeException || t instanceof IllegalArgumentException);
    }

    /** {@code businessRejection} marks exceptions that mean "invalid request" (never retried). */
    public FaultHandler(FailureLogger failureLogger, Predicate<Throwable> businessRejection) {
        this.failureLogger = Objects.requireNonNull(failureLogger, "failureLogger must not be null");
        this.businessRejection = Objects.requireNonNull(businessRejection, "businessRejection must not be null");
    }

    public FailureLogger logger() {
        return failureLogger;
    }

    public void recordFailure(String component, String operation, String requestId, Throwable cause) {
        failureLogger.logFailure(component, operation, requestId, cause);
    }

    public Classification classify(Throwable t) {
        if (t instanceof TimeoutException) {
            return new Classification(Decision.RETRY, ServerOutcome.UNKNOWN,
                    "attempt timed out; the server may still have executed it");
        }
        if (t instanceof AccessException) {
            return new Classification(Decision.FAIL, ServerOutcome.NOT_EXECUTED,
                    "access denied by RMI; retrying cannot help");
        }
        if (t instanceof java.rmi.ConnectException
                || t instanceof NoSuchObjectException
                || t instanceof java.rmi.UnknownHostException) {
            return new Classification(Decision.RETRY, ServerOutcome.NOT_EXECUTED,
                    "server unreachable or remote object gone; request was not executed");
        }
        if (t instanceof RemoteException) {
            return new Classification(Decision.RETRY, ServerOutcome.UNKNOWN,
                    "communication failure; outcome uncertain, retry with the SAME request ID");
        }
        if (businessRejection.test(t)) {
            return new Classification(Decision.FAIL, ServerOutcome.REJECTED,
                    "rejected by application validation; retrying cannot help");
        }
        return new Classification(Decision.FAIL, ServerOutcome.UNKNOWN,
                "non-communication failure; not retrying");
    }

    public Classification onClientFailure(String operation, String requestId, int attempt,
                                          int maxAttempts, Throwable error) {
        Classification c = classify(error);
        failureLogger.failure("client", operation, requestId,
                String.format("attempt %d/%d failed; decision=%s; serverOutcome=%s; %s",
                        attempt, maxAttempts, c.decision(), c.serverOutcome(), c.reason()),
                error);
        return c;
    }

    public void onRetriesExhausted(String operation, String requestId, int attempts, Throwable lastError) {
        failureLogger.failure("client", operation, requestId,
                "giving up after " + attempts + " attempts; outcome on server is UNCERTAIN", lastError);
    }

    public void onReconnectFailure(String operation, String requestId, Throwable error) {
        failureLogger.failure("client", operation, requestId, "re-lookup before retry failed", error);
    }

    /**
     * Records a failed student callback. Returns {@code true} if the subscription should be
     * removed so an unreachable or misbehaving listener never slows later publications.
     */
    public boolean onCallbackFailure(String studentId, String unitCode, Throwable error) {
        Classification c = classify(error);
        failureLogger.failure("notification", "markPublished", null,
                "callback to student " + studentId + " for unit " + unitCode
                        + " failed; subscription removed; " + c.reason(),
                error);
        return true;
    }
}
