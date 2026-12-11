package ke.kyu.campusgrade.server;

import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.StudentListener;
import ke.kyu.campusgrade.server.logging.FailureLogger;
import ke.kyu.campusgrade.server.subscription.InMemorySubscriptionManager;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for InMemorySubscriptionManager.
 */
class SubscriptionManagerTest {

    private static final class MutableClock extends Clock {
        private volatile Instant now = Instant.parse("2026-12-09T08:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    private final MutableClock clock = new MutableClock();
    private final FailureLogger logger = new FailureLogger(clock, null, false);
    private final InMemorySubscriptionManager manager = new InMemorySubscriptionManager(clock, logger);
    private final StudentListener noop = unit -> { };

    @Test
    void registersUnitSubscriptionWithLease() {
        SubscriptionRecord record = manager.subscribe("STU-001", "SPC2401", noop, Duration.ofMinutes(5));
        assertEquals("STU-001", record.getStudentId());
        assertEquals("SPC2401", record.getUnitCode());
        assertEquals(clock.instant().plus(Duration.ofMinutes(5)), record.getExpiresAt());

        List<SubscriptionRecord> snapshot = manager.getActiveSubscribersSnapshot("SPC2401");
        assertEquals(1, snapshot.size());
    }

    @Test
    void removesSubscriptionOnUnsubscribe() {
        manager.subscribe("STU-001", "SPC2401", noop, Duration.ofMinutes(5));
        manager.unsubscribe("STU-001", "SPC2401");
        assertTrue(manager.getActiveSubscribersSnapshot("SPC2401").isEmpty());
    }

    @Test
    void excludesExpiredLeasesFromSnapshot() {
        manager.subscribe("STU-001", "SPC2401", noop, Duration.ofMinutes(1));
        assertEquals(1, manager.getActiveSubscribersSnapshot("SPC2401").size());

        clock.advance(Duration.ofSeconds(61));
        assertEquals(0, manager.getActiveSubscribersSnapshot("SPC2401").size());
        assertEquals(1, manager.purgeExpired());
    }

    @Test
    void renewExtendsLeaseButNotAfterExpiry() {
        manager.subscribe("STU-001", "SPC2401", noop, Duration.ofMinutes(1));
        clock.advance(Duration.ofSeconds(50));
        assertTrue(manager.renew("STU-001", "SPC2401", Duration.ofMinutes(1)).isPresent());

        clock.advance(Duration.ofSeconds(50));
        assertEquals(1, manager.getActiveSubscribersSnapshot("SPC2401").size());

        clock.advance(Duration.ofMinutes(2));
        assertFalse(manager.renew("STU-001", "SPC2401", Duration.ofMinutes(1)).isPresent());
    }

    @Test
    void removesUnreachableListenerSafely() {
        StudentListener oldListener = unit -> { };
        StudentListener newListener = unit -> { };

        manager.subscribe("STU-001", "SPC2401", oldListener, Duration.ofMinutes(5));
        manager.subscribe("STU-001", "SPC2401", newListener, Duration.ofMinutes(5));

        // Stale removal of oldListener must not drop newListener
        manager.removeUnreachable("STU-001", "SPC2401", oldListener);
        assertEquals(1, manager.getActiveSubscribersSnapshot("SPC2401").size());

        // Removing the current listener drops it
        manager.removeUnreachable("STU-001", "SPC2401", newListener);
        assertEquals(0, manager.getActiveSubscribersSnapshot("SPC2401").size());
    }
}
