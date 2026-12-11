package kyucampusgrade.fault;

import java.rmi.AccessException;
import java.rmi.NoSuchObjectException;
import java.rmi.RemoteException;
import java.util.Objects;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;

/**
 * One place that decides what a failure MEANS, on the client, on the server and in
 * notification callbacks. It classifies exceptions, logs them with timestamps through
 * {@link FailureLogger}, and tells callers whether to retry.
 *
 * Key rule: a RemoteException does not prove the server did nothing. Retries therefore
 * always reuse the same request ID so the server-side {@link RequestDeduplicationStore}
 * can recognise them.
 */
public final class FaultHandler {

    public enum Decision { RETRY, FAIL }

    /** What we can safely conclude about the server's state after the failure. */
    public enum ServerOutcome { NOT_EXECUTED, UNKNOWN, REJECTED }

    public record Classification(Decision decision, ServerOutcome serverOutcome, String reason) { }

    private final FailureLogger logger;
    private final Predicate<Throwable> businessRejection;

    public FaultHandler(FailureLogger logger) {
        this(logger, t -> t instanceof IllegalArgumentException);
    }

    /** {@code businessRejection} marks exceptions that mean "invalid request" (never retried). */
    public FaultHandler(FailureLogger logger, Predicate<Throwable> businessRejection) {
        this.logger = Objects.requireNonNull(logger, "logger");
        this.businessRejection = Objects.requireNonNull(businessRejection, "businessRejection");
    }

    public FailureLogger logger() {
        return logger;
    }

    // ---------------------------------------------------------------- classification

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

    // ---------------------------------------------------------------- client side

    public Classification onClientFailure(String operation, String requestId, int attempt,
                                          int maxAttempts, Throwable error) {
        Classification c = classify(error);
        logger.failure("client", operation, requestId,
                String.format("attempt %d/%d failed; decision=%s; serverOutcome=%s; %s",
                        attempt, maxAttempts, c.decision(), c.serverOutcome(), c.reason()),
                error);
        return c;
    }

    public void onRetriesExhausted(String operation, String requestId, int attempts, Throwable lastError) {
        logger.failure("client", operation, requestId,
                "giving up after " + attempts + " attempts; outcome on server is UNCERTAIN", lastError);
    }

    public void onReconnectFailure(String operation, String requestId, Throwable error) {
        logger.failure("client", operation, requestId, "re-lookup before retry failed", error);
    }

    // ---------------------------------------------------------------- server side

    /**
     * Wraps a server-side operation: de-duplicates by request ID (when {@code store} is
     * non-null), lets validation errors through unchanged, and converts unexpected failures
     * into a RemoteException without leaking internals to the client.
     *
     * Use {@code store == null} for reads such as getMark().
     */
    public <T> T runOnServer(String operation, String requestId, RequestDeduplicationStore store,
                             RequestDeduplicationStore.Operation<T> op) throws RemoteException {
        try {
            return store != null ? store.execute(requestId, op) : op.run();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.failure("server", operation, requestId, "request thread interrupted", e);
            throw new RemoteException("Request interrupted while processing " + operation);
        } catch (Exception e) {
            if (e instanceof RemoteException remote) {
                logger.failure("server", operation, requestId, "remote failure", remote);
                throw remote;
            }
            if (e instanceof RuntimeException runtime && businessRejection.test(runtime)) {
                logger.info("server", operation, requestId, "request rejected: " + runtime.getMessage());
                throw runtime;
            }
            logger.failure("server", operation, requestId, "unexpected server failure", e);
            throw new RemoteException("Internal server error while processing " + operation
                    + (requestId == null ? "" : " [requestId=" + requestId + "]"));
        }
    }

    // ---------------------------------------------------------------- callbacks

    /**
     * Records a failed student callback. Returns {@code true} if the subscription should be
     * removed (always, for now: an unreachable or misbehaving listener is dropped so it can
     * never slow later publications; the student can simply subscribe again).
     */
    public boolean onCallbackFailure(String studentId, String unitCode, Throwable error) {
        Classification c = classify(error);
        logger.failure("notification", "markPublished", null,
                "callback to student " + studentId + " for unit " + unitCode
                        + " failed; subscription removed; " + c.reason(),
                error);
        return true;
    }
}
