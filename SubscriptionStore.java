package kyucampusgrade.notification;

import kyucampusgrade.common.StudentListener;
import kyucampusgrade.fault.FailureLogger;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Unit-specific subscriptions with leases.
 *
 * A subscription is active only until its lease expires; the student renews it (or
 * subscribes again) to keep it alive. Expired entries are ignored by {@link #snapshot}
 * immediately and physically removed by {@link #purgeExpired()} (scheduled via
 * {@link #startCleanup(Duration)}).
 *
 * Locking rule: the internal lock guards only in-memory map operations and is NEVER held
 * while a remote callback runs. {@link #snapshot} returns an independent copy for that reason.
 */
public final class SubscriptionStore implements AutoCloseable {

    public static final Duration DEFAULT_LEASE = Duration.ofMinutes(5);

    /** Immutable. {@code id} changes on every subscribe/renew so stale removals cannot hit a newer lease. */
    public record Subscription(long id, String studentId, String unitCode,
                               StudentListener listener, Instant expiresAt) {
        public boolean isExpiredAt(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }

    private final Object lock = new Object();
    private final Map<String, Map<String, Subscription>> byUnit = new HashMap<>();   // unit -> student -> sub
    private final AtomicLong nextId = new AtomicLong();
    private final Clock clock;
    private final Duration defaultLease;
    private final FailureLogger logger;
    private ScheduledExecutorService cleaner;                                         // guarded by this

    public SubscriptionStore(FailureLogger logger) {
        this(Clock.systemUTC(), DEFAULT_LEASE, logger);
    }

    public SubscriptionStore(Clock clock, Duration defaultLease, FailureLogger logger) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.defaultLease = requirePositive(defaultLease);
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public Subscription subscribe(String studentId, String unitCode, StudentListener listener) {
        return subscribe(studentId, unitCode, listener, defaultLease);
    }

    /** Creates or replaces the student's subscription for the unit and starts a fresh lease. */
    public Subscription subscribe(String studentId, String unitCode, StudentListener listener, Duration lease) {
        requireText(studentId, "studentId");
        requireText(unitCode, "unitCode");
        Objects.requireNonNull(listener, "listener");
        requirePositive(lease);

        Subscription sub = new Subscription(nextId.incrementAndGet(), studentId, unitCode,
                listener, clock.instant().plus(lease));
        synchronized (lock) {
            byUnit.computeIfAbsent(unitCode, k -> new HashMap<>()).put(studentId, sub);
        }
        return sub;
    }

    /** Extends a live lease. Empty if there is no active subscription (client should subscribe again). */
    public Optional<Subscription> renew(String studentId, String unitCode, Duration lease) {
        requirePositive(lease);
        Instant now = clock.instant();
        synchronized (lock) {
            Map<String, Subscription> subs = byUnit.get(unitCode);
            Subscription current = subs == null ? null : subs.get(studentId);
            if (current == null || current.isExpiredAt(now)) {
                return Optional.empty();
            }
            Subscription renewed = new Subscription(nextId.incrementAndGet(), studentId, unitCode,
                    current.listener(), now.plus(lease));
            subs.put(studentId, renewed);
            return Optional.of(renewed);
        }
    }

    public boolean unsubscribe(String studentId, String unitCode) {
        synchronized (lock) {
            Map<String, Subscription> subs = byUnit.get(unitCode);
            if (subs == null || subs.remove(studentId) == null) {
                return false;
            }
            if (subs.isEmpty()) {
                byUnit.remove(unitCode);
            }
            return true;
        }
    }

    /** Copy of the non-expired subscriptions for a unit. Safe to use after the lock is released. */
    public List<Subscription> snapshot(String unitCode) {
        Instant now = clock.instant();
        List<Subscription> copy = new ArrayList<>();
        synchronized (lock) {
            Map<String, Subscription> subs = byUnit.get(unitCode);
            if (subs != null) {
                for (Subscription s : subs.values()) {
                    if (!s.isExpiredAt(now)) {
                        copy.add(s);
                    }
                }
            }
        }
        return copy;
    }

    /** Removes exactly this subscription; a newer subscribe/renew by the same student is left alone. */
    public boolean remove(Subscription sub) {
        synchronized (lock) {
            Map<String, Subscription> subs = byUnit.get(sub.unitCode());
            Subscription current = subs == null ? null : subs.get(sub.studentId());
            if (current == null || current.id() != sub.id()) {
                return false;
            }
            subs.remove(sub.studentId());
            if (subs.isEmpty()) {
                byUnit.remove(sub.unitCode());
            }
            return true;
        }
    }

    public int activeCount(String unitCode) {
        return snapshot(unitCode).size();
    }

    /** Physically removes expired subscriptions. Returns how many were removed. */
    public int purgeExpired() {
        Instant now = clock.instant();
        int removed = 0;
        synchronized (lock) {
            var units = byUnit.entrySet().iterator();
            while (units.hasNext()) {
                Map<String, Subscription> subs = units.next().getValue();
                int before = subs.size();
                subs.values().removeIf(s -> s.isExpiredAt(now));
                removed += before - subs.size();
                if (subs.isEmpty()) {
                    units.remove();
                }
            }
        }
        if (removed > 0) {
            logger.info("SubscriptionStore", "purgeExpired", null, "removed " + removed + " expired subscriptions");
        }
        return removed;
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
            } catch (Throwable t) {   // an escaped exception would silently cancel all future runs
                logger.failure("SubscriptionStore", "cleanup", null, "lease cleanup failed", t);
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

    private static Duration requirePositive(Duration d) {
        Objects.requireNonNull(d, "duration");
        if (d.isZero() || d.isNegative()) {
            throw new IllegalArgumentException("duration must be positive");
        }
        return d;
    }
}
