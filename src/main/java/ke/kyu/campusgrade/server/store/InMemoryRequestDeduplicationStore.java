package ke.kyu.campusgrade.server.store;

import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.model.ProcessedRequest;
import ke.kyu.campusgrade.common.model.SubmissionRequest;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.server.logging.FailureLogger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * In-memory RequestDeduplicationStore with optional retention-based expiry.
 * Note: Deduplication state is lost on server restart unless backed by persistent storage.
 */
public class InMemoryRequestDeduplicationStore implements RequestDeduplicationStore {

    public static final Duration DEFAULT_RETENTION = Duration.ofMinutes(15);

    private final Map<String, ProcessedRequest> processedRequests = new ConcurrentHashMap<>();
    private final Clock clock;
    private final Duration retention;
    private final FailureLogger logger;

    public InMemoryRequestDeduplicationStore() {
        this(Clock.systemUTC(), DEFAULT_RETENTION, null);
    }

    public InMemoryRequestDeduplicationStore(Clock clock, Duration retention, FailureLogger logger) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.retention = Objects.requireNonNull(retention, "retention must not be null");
        if (retention.isNegative() || retention.isZero()) {
            throw new IllegalArgumentException("retention must be positive");
        }
        this.logger = logger;
    }

    @Override
    public Optional<SubmissionResult> checkDuplicate(SubmissionRequest request)
            throws DuplicateRequestConflictException {
        Objects.requireNonNull(request, "request must not be null");
        ProcessedRequest existing = processedRequests.get(request.getRequestId());
        if (existing == null) {
            return Optional.empty();
        }
        if (!existing.getOriginalRequest().hasSamePayload(request)) {
            throw new DuplicateRequestConflictException(
                    "Conflicting payload for requestId=" + request.getRequestId());
        }
        if (logger != null) {
            logger.info("InMemoryRequestDeduplicationStore", "checkDuplicate", request.getRequestId(),
                    "duplicate request ID; returning recorded outcome without re-executing");
        }
        return Optional.of(existing.getResult());
    }

    @Override
    public ProcessedRequest recordProcessed(SubmissionRequest request, SubmissionResult result) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(result, "result must not be null");
        ProcessedRequest entry = new ProcessedRequest(
                request.getRequestId(),
                request,
                result,
                clock.instant());
        ProcessedRequest previous = processedRequests.putIfAbsent(request.getRequestId(), entry);
        return previous != null ? previous : entry;
    }

    public boolean contains(String requestId) {
        return requestId != null && processedRequests.containsKey(requestId);
    }

    public int size() {
        return processedRequests.size();
    }

    /** Drops completed entries older than the retention period. Returns how many were removed. */
    public int purgeExpired() {
        Instant cutoff = clock.instant().minus(retention);
        int[] removed = {0};
        processedRequests.entrySet().removeIf(e -> {
            boolean expired = !e.getValue().getRecordedAt().isAfter(cutoff);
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
                if (n > 0 && logger != null) {
                    logger.info("InMemoryRequestDeduplicationStore", "purge", null,
                            "removed " + n + " expired request IDs");
                }
            } catch (RuntimeException e) {
                if (logger != null) {
                    logger.failure("InMemoryRequestDeduplicationStore", "purge", null, "purge failed", e);
                }
            }
        }, interval.toMillis(), interval.toMillis(), TimeUnit.MILLISECONDS);
    }
}
