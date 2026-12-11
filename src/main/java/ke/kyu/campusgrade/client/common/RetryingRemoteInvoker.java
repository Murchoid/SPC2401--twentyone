package ke.kyu.campusgrade.client.common;

import ke.kyu.campusgrade.common.exception.CampusGradeException;
import ke.kyu.campusgrade.server.fault.FaultHandler;
import ke.kyu.campusgrade.server.logging.FailureLogger;

import java.rmi.RemoteException;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reusable client-side invoker that enforces per-attempt timeouts and retries transient
 * {@link RemoteException} / {@link TimeoutException} failures with exponential backoff and jitter,
 * while propagating domain {@link CampusGradeException} errors immediately without retry.
 *
 * Note: A RemoteException (for example, a lost reply after server execution) does not
 * guarantee the server did not execute the request. Callers must preserve the same
 * requestId across retries of submitMark so the server can deduplicate safely.
 */
public class RetryingRemoteInvoker implements AutoCloseable {

    @FunctionalInterface
    public interface RemoteCall<T> {
        T execute() throws RemoteException, CampusGradeException;
    }

    public record Config(int maxAttempts, Duration attemptTimeout, Duration initialBackoff,
                         Duration maxBackoff, double backoffMultiplier) {
        public Config {
            if (maxAttempts < 1) {
                throw new IllegalArgumentException("maxAttempts must be >= 1");
            }
            if (attemptTimeout.toMillis() < 1 || initialBackoff.toMillis() < 1 || maxBackoff.toMillis() < 1) {
                throw new IllegalArgumentException("durations must be at least 1 ms");
            }
            if (backoffMultiplier < 1.0) {
                throw new IllegalArgumentException("backoffMultiplier must be >= 1.0");
            }
        }

        public static Config defaults() {
            return new Config(4, Duration.ofSeconds(3), Duration.ofMillis(200), Duration.ofSeconds(2), 2.0);
        }
    }

    /** Thrown when every attempt failed with a retryable error; the server-side outcome is uncertain. */
    public static final class RetriesExhaustedException extends RemoteException {
        private static final long serialVersionUID = 1L;
        private final String operation;
        private final String requestId;
        private final int attempts;

        RetriesExhaustedException(String operation, String requestId, int attempts, Throwable cause) {
            super("Operation " + operation + " [requestId=" + requestId + "] failed after "
                    + attempts + " attempts; the server may or may not have applied it", cause);
            this.operation = operation;
            this.requestId = requestId;
            this.attempts = attempts;
        }

        public String getOperation() { return operation; }
        public String getRequestId() { return requestId; }
        public int getAttempts() { return attempts; }
    }

    private static final AtomicInteger THREAD_IDS = new AtomicInteger();

    private final Config config;
    private final FaultHandler faultHandler;
    private final Runnable beforeRetry;
    private final ExecutorService attemptExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "rmi-invoker-" + THREAD_IDS.incrementAndGet());
        t.setDaemon(true);
        return t;
    });

    public RetryingRemoteInvoker(RmiClientConfig clientConfig) {
        this(clientConfig, new FaultHandler(new FailureLogger()), null);
    }

    public RetryingRemoteInvoker(RmiClientConfig clientConfig, FaultHandler faultHandler, Runnable beforeRetry) {
        this(toConfig(clientConfig), faultHandler, beforeRetry);
    }

    public RetryingRemoteInvoker(Config config, FaultHandler faultHandler) {
        this(config, faultHandler, null);
    }

    /** {@code beforeRetry} runs between attempts; use it to refresh a stale stub after a server restart. */
    public RetryingRemoteInvoker(Config config, FaultHandler faultHandler, Runnable beforeRetry) {
        this.config = Objects.requireNonNull(config, "config must not be null");
        this.faultHandler = Objects.requireNonNull(faultHandler, "faultHandler must not be null");
        this.beforeRetry = beforeRetry;
    }

    private static Config toConfig(RmiClientConfig clientConfig) {
        Objects.requireNonNull(clientConfig, "config must not be null");
        int maxAttempts = 1 + Math.max(0, clientConfig.getRetryCount());
        long timeoutMs = Math.max(1L, clientConfig.getClientTimeoutMillis());
        long delayMs = Math.max(1L, clientConfig.getRetryDelayMillis());
        return new Config(
                maxAttempts,
                Duration.ofMillis(timeoutMs),
                Duration.ofMillis(delayMs),
                Duration.ofMillis(Math.max(delayMs, delayMs * 4L)),
                2.0);
    }

    public <T> T invoke(String operationName, RemoteCall<T> call)
            throws RemoteException, CampusGradeException {
        return invoke(operationName, null, call);
    }

    public <T> T invoke(String operationName, String requestId, RemoteCall<T> call)
            throws RemoteException, CampusGradeException {
        Objects.requireNonNull(call, "call must not be null");
        long backoffMillis = config.initialBackoff().toMillis();
        Throwable last = null;

        for (int attempt = 1; attempt <= config.maxAttempts(); attempt++) {
            Callable<T> task = call::execute;
            Future<T> future = attemptExecutor.submit(task);
            try {
                return future.get(config.attemptTimeout().toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException e) {
                future.cancel(true);
                last = e;
            } catch (ExecutionException e) {
                last = e.getCause() == null ? e : e.getCause();
            } catch (InterruptedException e) {
                future.cancel(true);
                Thread.currentThread().interrupt();
                throw new RemoteException("Interrupted while waiting for " + operationName, e);
            }

            FaultHandler.Classification classification =
                    faultHandler.onClientFailure(operationName, requestId, attempt, config.maxAttempts(), last);
            if (classification.decision() == FaultHandler.Decision.FAIL) {
                rethrowNonRetryable(last);
            }
            if (attempt < config.maxAttempts()) {
                runBeforeRetry(operationName, requestId);
                try {
                    sleepWithJitter(backoffMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new RemoteException("Retry backoff interrupted for " + operationName, e);
                }
                backoffMillis = Math.min(config.maxBackoff().toMillis(),
                        (long) Math.ceil(backoffMillis * config.backoffMultiplier()));
            }
        }

        faultHandler.onRetriesExhausted(operationName, requestId, config.maxAttempts(), last);
        throw new RetriesExhaustedException(operationName, requestId, config.maxAttempts(), last);
    }

    private void runBeforeRetry(String operation, String requestId) {
        if (beforeRetry == null) {
            return;
        }
        try {
            beforeRetry.run();
        } catch (RuntimeException e) {
            faultHandler.onReconnectFailure(operation, requestId, e);
        }
    }

    private static void sleepWithJitter(long backoffMillis) throws InterruptedException {
        long low = Math.max(1L, backoffMillis / 2L);
        Thread.sleep(ThreadLocalRandom.current().nextLong(low, backoffMillis + 1L));
    }

    private static void rethrowNonRetryable(Throwable t) throws RemoteException, CampusGradeException {
        if (t instanceof CampusGradeException cge) {
            throw cge;
        }
        if (t instanceof RemoteException re) {
            throw re;
        }
        if (t instanceof RuntimeException rte) {
            throw rte;
        }
        if (t instanceof Error err) {
            throw err;
        }
        throw new RemoteException("Non-retryable failure", t);
    }

    @Override
    public void close() {
        attemptExecutor.shutdownNow();
    }
}
