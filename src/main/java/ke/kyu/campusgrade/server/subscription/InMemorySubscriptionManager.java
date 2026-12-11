package ke.kyu.campusgrade.server.subscription;

import ke.kyu.campusgrade.common.model.MarkKey;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.StudentListener;
import ke.kyu.campusgrade.server.logging.FailureLogger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Thread-safe in-memory SubscriptionManager with lease expiry and unreachable listener cleanup.
 *
 * Locking rule: no lock is ever held while a remote callback runs;
 * {@link #getActiveSubscribersSnapshot(String)} returns an immutable snapshot.
 */
public class InMemorySubscriptionManager implements SubscriptionManager, AutoCloseable {

    private final Map<MarkKey, SubscriptionRecord> subscriptions = new ConcurrentHashMap<>();
    private final Clock clock;
    private final FailureLogger logger;
    private ScheduledExecutorService cleaner;

    public InMemorySubscriptionManager() {
        this(Clock.systemUTC(), null);
    }

    public InMemorySubscriptionManager(Clock clock, FailureLogger logger) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.logger = logger;
    }

    @Override
    public SubscriptionRecord subscribe(
            String studentId,
            String unitCode,
            StudentListener listener,
            Duration leaseDuration) {
        requireText(studentId, "studentId");
        requireText(unitCode, "unitCode");
        Objects.requireNonNull(listener, "listener must not be null");
        requirePositive(leaseDuration);

        Instant expiresAt = clock.instant().plus(leaseDuration);
        SubscriptionRecord record = new SubscriptionRecord(studentId, unitCode, listener, expiresAt);
        subscriptions.put(new MarkKey(studentId, unitCode), record);
        return record;
    }

    /** Extends a live lease. Empty if there is no active subscription (client should subscribe again). */
    public Optional<SubscriptionRecord> renew(String studentId, String unitCode, Duration leaseDuration) {
        requireText(studentId, "studentId");
        requireText(unitCode, "unitCode");
        requirePositive(leaseDuration);

        Instant now = clock.instant();
        MarkKey key = new MarkKey(studentId, unitCode);
        SubscriptionRecord updated = subscriptions.computeIfPresent(key, (k, current) -> {
            if (current.isExpired(now)) {
                return null;
            }
            return new SubscriptionRecord(studentId, unitCode, current.getListener(), now.plus(leaseDuration));
        });
        return Optional.ofNullable(updated);
    }

    @Override
    public void unsubscribe(String studentId, String unitCode) {
        requireText(studentId, "studentId");
        requireText(unitCode, "unitCode");
        subscriptions.remove(new MarkKey(studentId, unitCode));
    }

    @Override
    public void unsubscribeAll(String studentId) {
        requireText(studentId, "studentId");
        subscriptions.keySet().removeIf(key -> key.getStudentId().equals(studentId));
    }

    @Override
    public List<SubscriptionRecord> getActiveSubscribersSnapshot(String unitCode) {
        requireText(unitCode, "unitCode");
        Instant now = clock.instant();
        List<SubscriptionRecord> active = new ArrayList<>();
        for (SubscriptionRecord record : subscriptions.values()) {
            if (record.getUnitCode().equals(unitCode) && !record.isExpired(now)) {
                active.add(record);
            }
        }
        return List.copyOf(active);
    }

    @Override
    public int purgeExpired() {
        Instant now = clock.instant();
        AtomicInteger removed = new AtomicInteger();
        subscriptions.entrySet().removeIf(entry -> {
            if (entry.getValue().isExpired(now)) {
                removed.incrementAndGet();
                return true;
            }
            return false;
        });
        int count = removed.get();
        if (count > 0 && logger != null) {
            logger.info("InMemorySubscriptionManager", "purgeExpired", null,
                    "removed " + count + " expired subscriptions");
        }
        return count;
    }

    @Override
    public void removeUnreachable(String studentId, String unitCode, StudentListener listener) {
        if (studentId == null || unitCode == null || listener == null) {
            return;
        }
        MarkKey key = new MarkKey(studentId, unitCode);
        subscriptions.computeIfPresent(key, (k, current) ->
                Objects.equals(current.getListener(), listener) ? null : current);
    }

    /** Starts the background lease cleaner (idempotent). */
    public synchronized void startCleanup(Duration interval) {
        requirePositive(interval);
        if (cleaner != null) {
            return;
        }
        cleaner = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "lease-cleaner");
            t.setDaemon(true);
            return t;
        });
        cleaner.scheduleWithFixedDelay(() -> {
            try {
                purgeExpired();
            } catch (Throwable t) {
                if (logger != null) {
                    logger.failure("InMemorySubscriptionManager", "cleanup", null, "lease cleanup failed", t);
                }
            }
        }, interval.toMillis(), interval.toMillis(), TimeUnit.MILLISECONDS);
    }

    @Override
    public synchronized void close() {
        if (cleaner != null) {
            cleaner.shutdownNow();
            cleaner = null;
        }
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    private static void requirePositive(Duration d) {
        Objects.requireNonNull(d, "leaseDuration must not be null");
        if (d.isZero() || d.isNegative()) {
            throw new IllegalArgumentException("duration must be positive");
        }
    }
}
