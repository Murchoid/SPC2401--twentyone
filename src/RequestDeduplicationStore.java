package kyucampusgrade.fault;

import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/**
 * Server-side at-most-once guard.
 *
 * The first call with a given request ID runs the operation and records its outcome.
 * Any later call with the same ID (a client retry) gets the recorded outcome and does
 * NOT run the operation again. A duplicate that arrives while the first is still running
 * waits for it and shares its outcome, so concurrent retries cannot double-apply either.
 *
 * Outcomes recorded: successful results and "replayable" failures (default: validation
 * rejections such as IllegalArgumentException). Any other failure is NOT recorded, so a
 * retry may execute the operation again.
 */
public final class RequestDeduplicationStore {

    @FunctionalInterface
    public interface Operation<T> {
        T run() throws Exception;
    }

    public static final Duration DEFAULT_RETENTION = Duration.ofMinutes(15);

    private record Outcome(Object value, Throwable failure) { }

    private static final class Entry {
        final CompletableFuture<Outcome> result = new CompletableFuture<>();
        volatile long completedAtMillis = -1L;   // -1 while still in flight
    }

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
    private final FailureLogger logger;
    private final Clock clock;
    private final Duration retention;
    private final Predicate<Throwable> replayableFailure;

    public RequestDeduplicationStore(FailureLogger logger) {
        this(logger, Clock.systemUTC(), DEFAULT_RETENTION, t -> t instanceof IllegalArgumentException);
    }

    public RequestDeduplicationStore(FailureLogger logger, Clock clock, Duration retention,
                                     Predicate<Throwable> replayableFailure) {
        this.logger = Objects.requireNonNull(logger, "logger");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.retention = Objects.requireNonNull(retention, "retention");
        this.replayableFailure = Objects.requireNonNull(replayableFailure, "replayableFailure");
        if (retention.isNegative() || retention.isZero()) {
            throw new IllegalArgumentException("retention must be positive");
        }
    }

    /** Runs {@code operation} at most once per {@code requestId}. */
    @SuppressWarnings("unchecked")
    public <T> T execute(String requestId, Operation<T> operation) throws Exception {
        Objects.requireNonNull(operation, "operation");
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("requestId must not be blank");
        }

        Entry mine = new Entry();
        Entry existing = entries.putIfAbsent(requestId, mine);
        if (existing != null) {
            logger.info("RequestDeduplicationStore", "execute", requestId,
                    "duplicate request ID; returning recorded or in-flight outcome without re-executing");
            return (T) await(existing);
        }

        try {
            T value = operation.run();
            mine.completedAtMillis = clock.millis();
            mine.result.complete(new Outcome(value, null));
            return value;
        } catch (Throwable t) {
            if (replayableFailure.test(t)) {
                mine.completedAtMillis = clock.millis();
                mine.result.complete(new Outcome(null, t));
            } else {
                entries.remove(requestId, mine);          // allow a later retry to run again
                mine.result.completeExceptionally(t);     // release any waiting duplicates
            }
            throw t;
        }
    }

    public boolean contains(String requestId) {
        return requestId != null && entries.containsKey(requestId);
    }

    public int size() {
        return entries.size();
    }

    /** Drops completed entries older than the retention period. Returns how many were removed. */
    public int purgeExpired() {
        long cutoff = clock.millis() - retention.toMillis();
        int[] removed = {0};
        entries.entrySet().removeIf(e -> {
            long done = e.getValue().completedAtMillis;
            boolean expired = done >= 0 && done <= cutoff;
            if (expired) {
                removed[0]++;
            }
            return expired;
        });
        return removed[0];
    }

    /** Runs {@link #purgeExpired()} periodically on the caller's scheduler. */
    public ScheduledFuture<?> schedulePurge(ScheduledExecutorService scheduler, Duration interval) {
        return scheduler.scheduleWithFixedDelay(() -> {
            try {
                int n = purgeExpired();
                if (n > 0) {
                    logger.info("RequestDeduplicationStore", "purge", null, "removed " + n + " expired request IDs");
                }
            } catch (RuntimeException e) {
                logger.failure("RequestDeduplicationStore", "purge", null, "purge failed", e);
            }
        }, interval.toMillis(), interval.toMillis(), TimeUnit.MILLISECONDS);
    }

    private static Object await(Entry entry) throws Exception {
        Outcome outcome;
        try {
            outcome = entry.result.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        } catch (ExecutionException e) {
            throw asException(e.getCause() == null ? e : e.getCause());
        }
        if (outcome.failure() != null) {
            throw asException(outcome.failure());
        }
        return outcome.value();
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
}
