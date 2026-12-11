package kyucampusgrade.fault;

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
 * Client-side timeout + retry wrapper for remote calls.
 *
 * Usage (the request ID is created ONCE per logical operation, outside the lambda):
 * <pre>
 *   String requestId = UUID.randomUUID().toString();
 *   invoker.invoke("submitMark", requestId,
 *           () -> service.submitMark(requestId, "KYU001", "SPC2401", 78));
 * </pre>
 *
 * RMI has no per-call timeout, so each attempt runs on a helper thread and is abandoned
 * after {@code attemptTimeout}. An abandoned call may STILL complete on the server, which
 * is why every retry reuses the same request ID and the server de-duplicates.
 */
public final class RetryingRemoteInvoker implements AutoCloseable {

    @FunctionalInterface
    public interface RemoteCall<T> {
        T call() throws Exception;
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
    private final Runnable beforeRetry;      // e.g. re-lookup the stub from the Registry; may be null
    private final ExecutorService attemptExecutor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "rmi-invoker-" + THREAD_IDS.incrementAndGet());
        t.setDaemon(true);
        return t;
    });

    public RetryingRemoteInvoker(Config config, FaultHandler faultHandler) {
        this(config, faultHandler, null);
    }

    /** {@code beforeRetry} runs between attempts; use it to refresh a stale stub after a server restart. */
    public RetryingRemoteInvoker(Config config, FaultHandler faultHandler, Runnable beforeRetry) {
        this.config = Objects.requireNonNull(config, "config");
        this.faultHandler = Objects.requireNonNull(faultHandler, "faultHandler");
        this.beforeRetry = beforeRetry;
    }

    public <T> T invoke(String operation, String requestId, RemoteCall<T> call) throws Exception {
        Objects.requireNonNull(call, "call");
        long backoffMillis = config.initialBackoff().toMillis();
        Throwable last = null;

        for (int attempt = 1; attempt <= config.maxAttempts(); attempt++) {
            Callable<T> task = call::call;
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
                throw e;
            }

            FaultHandler.Classification c =
                    faultHandler.onClientFailure(operation, requestId, attempt, config.maxAttempts(), last);
            if (c.decision() == FaultHandler.Decision.FAIL) {
                throw asException(last);
            }
            if (attempt < config.maxAttempts()) {
                runBeforeRetry(operation, requestId);
                sleepWithJitter(backoffMillis);
                backoffMillis = Math.min(config.maxBackoff().toMillis(),
                        (long) Math.ceil(backoffMillis * config.backoffMultiplier()));
            }
        }

        faultHandler.onRetriesExhausted(operation, requestId, config.maxAttempts(), last);
        throw new RetriesExhaustedException(operation, requestId, config.maxAttempts(), last);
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
        long low = Math.max(1, backoffMillis / 2);
        Thread.sleep(ThreadLocalRandom.current().nextLong(low, backoffMillis + 1));
    }

    private static Exception asException(Throwable t) {
        if (t instanceof Exception e) {
            return e;
        }
        if (t instanceof Error err) {
            throw err;
        }
        return new Exception(t);
    }

    @Override
    public void close() {
        attemptExecutor.shutdownNow();
    }
}
