package kyucampusgrade;

import kyucampusgrade.common.StudentListener;
import kyucampusgrade.fault.FailureLogger;
import kyucampusgrade.fault.FaultHandler;
import kyucampusgrade.fault.RequestDeduplicationStore;
import kyucampusgrade.fault.RetryingRemoteInvoker;
import kyucampusgrade.fault.RetryingRemoteInvoker.RetriesExhaustedException;
import kyucampusgrade.notification.NotificationService;
import kyucampusgrade.notification.NotificationService.PublishReport;
import kyucampusgrade.notification.SubscriptionStore;
import kyucampusgrade.notification.SubscriptionStore.Subscription;
import org.junit.jupiter.api.Test;

import java.rmi.RemoteException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FaultAndNotificationTest {

    static final class MutableClock extends Clock {
        private volatile Instant now = Instant.parse("2026-12-09T08:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    private static final String UNIT = "SPC2401";

    private final MutableClock clock = new MutableClock();
    private final FailureLogger logger = new FailureLogger(clock, null, false);
    private final FaultHandler faultHandler = new FaultHandler(logger);
    private final RequestDeduplicationStore dedup =
            new RequestDeduplicationStore(logger, clock, Duration.ofMinutes(10), t -> t instanceof IllegalArgumentException);
    private final SubscriptionStore store = new SubscriptionStore(clock, Duration.ofMinutes(5), logger);
    private final StudentListener noop = unit -> { };

    // ------------------------------------------------------------ RequestDeduplicationStore

    @Test
    void sameRequestIdIsAppliedOnce() throws Exception {
        AtomicInteger applied = new AtomicInteger();
        int first = dedup.execute("r1", applied::incrementAndGet);
        int second = dedup.execute("r1", applied::incrementAndGet);
        assertEquals(1, first);
        assertEquals(1, second);
        assertEquals(1, applied.get());
    }

    @Test
    void concurrentDuplicatesExecuteOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger executions = new AtomicInteger();
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return dedup.execute("same", () -> {
                    Thread.sleep(100);
                    return executions.incrementAndGet();
                });
            }));
        }
        start.countDown();
        for (Future<Integer> f : results) {
            assertEquals(1, f.get(5, TimeUnit.SECONDS).intValue());
        }
        assertEquals(1, executions.get());
        pool.shutdownNow();
    }

    @Test
    void validationFailureIsReplayedWithoutReExecuting() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        RequestDeduplicationStore.Operation<Integer> bad = () -> {
            runs.incrementAndGet();
            throw new IllegalArgumentException("mark out of range");
        };
        assertThrows(IllegalArgumentException.class, () -> dedup.execute("bad", bad));
        assertThrows(IllegalArgumentException.class, () -> dedup.execute("bad", bad));
        assertEquals(1, runs.get());
    }

    @Test
    void unexpectedFailureIsNotRecordedSoRetryCanSucceed() throws Exception {
        AtomicInteger runs = new AtomicInteger();
        assertThrows(IllegalStateException.class, () -> dedup.execute("flaky", () -> {
            runs.incrementAndGet();
            throw new IllegalStateException("disk hiccup");
        }));
        assertFalse(dedup.contains("flaky"));
        int value = dedup.execute("flaky", () -> 7);
        assertEquals(7, value);
        assertEquals(1, runs.get());
    }

    @Test
    void expiredRequestIdsArePurged() throws Exception {
        dedup.execute("old", () -> 1);
        clock.advance(Duration.ofMinutes(11));
        dedup.execute("new", () -> 2);
        assertEquals(1, dedup.purgeExpired());
        assertFalse(dedup.contains("old"));
        assertTrue(dedup.contains("new"));
    }

    // ------------------------------------------------------------ RetryingRemoteInvoker / FaultHandler

    private RetryingRemoteInvoker invoker() {
        return new RetryingRemoteInvoker(
                new RetryingRemoteInvoker.Config(3, Duration.ofMillis(300), Duration.ofMillis(10),
                        Duration.ofMillis(20), 2.0),
                faultHandler);
    }

    @Test
    void lostReplyThenRetryAppliesMarkOnce() throws Exception {
        AtomicInteger stored = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();
        try (RetryingRemoteInvoker inv = invoker()) {
            int result = inv.invoke("submitMark", "req-1", () -> {
                int v = dedup.execute("req-1", stored::incrementAndGet);   // server applies the mark...
                if (calls.incrementAndGet() == 1) {
                    throw new RemoteException("reply lost");               // ...but the reply never arrives
                }
                return v;
            });
            assertEquals(1, result);
            assertEquals(1, stored.get());
            assertEquals(2, calls.get());
        }
    }

    @Test
    void timedOutAttemptIsRetried() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        try (RetryingRemoteInvoker inv = invoker()) {
            String mark = inv.invoke("getMark", "req-2", () -> {
                if (calls.incrementAndGet() == 1) {
                    Thread.sleep(2000);                                    // slower than the 300 ms timeout
                }
                return "78";
            });
            assertEquals("78", mark);
            assertEquals(2, calls.get());
        }
    }

    @Test
    void validationErrorIsNotRetried() {
        AtomicInteger calls = new AtomicInteger();
        try (RetryingRemoteInvoker inv = invoker()) {
            assertThrows(IllegalArgumentException.class, () -> inv.invoke("submitMark", "req-3", () -> {
                calls.incrementAndGet();
                throw new IllegalArgumentException("mark out of range");
            }));
        }
        assertEquals(1, calls.get());
    }

    @Test
    void exhaustedRetriesAreReportedAndLoggedWithTimestamp() {
        try (RetryingRemoteInvoker inv = invoker()) {
            RetriesExhaustedException ex = assertThrows(RetriesExhaustedException.class,
                    () -> inv.invoke("submitMark", "req-9", () -> {
                        throw new RemoteException("server down");
                    }));
            assertEquals(3, ex.getAttempts());
        }
        assertTrue(logger.recentEntries().stream()
                .anyMatch(l -> l.startsWith("2026-12-09T08:00") && l.contains("requestId=req-9")));
    }

    // ------------------------------------------------------------ SubscriptionStore (leases)

    @Test
    void expiredLeaseIsIgnoredAndPurged() {
        store.subscribe("S1", UNIT, noop, Duration.ofMinutes(1));
        assertEquals(1, store.activeCount(UNIT));
        clock.advance(Duration.ofSeconds(61));
        assertEquals(0, store.activeCount(UNIT));
        assertEquals(1, store.purgeExpired());
    }

    @Test
    void renewExtendsLeaseButNotAfterExpiry() {
        store.subscribe("S1", UNIT, noop, Duration.ofMinutes(1));
        clock.advance(Duration.ofSeconds(50));
        assertTrue(store.renew("S1", UNIT, Duration.ofMinutes(1)).isPresent());
        clock.advance(Duration.ofSeconds(50));
        assertEquals(1, store.activeCount(UNIT));
        clock.advance(Duration.ofMinutes(2));
        assertFalse(store.renew("S1", UNIT, Duration.ofMinutes(1)).isPresent());
    }

    @Test
    void staleRemovalDoesNotDropNewerSubscription() {
        Subscription old = store.subscribe("S1", UNIT, noop);
        store.subscribe("S1", UNIT, noop);            // student re-subscribed
        assertFalse(store.remove(old));
        assertEquals(1, store.activeCount(UNIT));
        assertTrue(store.unsubscribe("S1", UNIT));
        assertEquals(0, store.activeCount(UNIT));
    }

    // ------------------------------------------------------------ NotificationService (isolation)

    @Test
    void failedListenerIsRemovedAndOthersStillNotified() throws Exception {
        AtomicInteger delivered = new AtomicInteger();
        store.subscribe("S1", UNIT, unit -> delivered.incrementAndGet());
        store.subscribe("S2", UNIT, unit -> { throw new RemoteException("offline"); });
        store.subscribe("S3", UNIT, unit -> delivered.incrementAndGet());
        try (NotificationService ns = new NotificationService(store, faultHandler, logger, 4)) {
            PublishReport report = ns.publish(UNIT).get(3, TimeUnit.SECONDS);
            assertEquals(3, report.attempted());
            assertEquals(2, report.delivered());
            assertEquals(List.of("S2"), report.failedStudentIds());
        }
        assertEquals(2, delivered.get());
        assertEquals(2, store.activeCount(UNIT));
    }

    @Test
    void callbackMayReenterStoreWithoutDeadlock() throws Exception {
        CountDownLatch reentered = new CountDownLatch(1);
        store.subscribe("S1", UNIT, unit -> {
            store.snapshot(UNIT);                       // like a student calling back into the server
            store.subscribe("S9", "OTHER", noop);
            reentered.countDown();
        });
        try (NotificationService ns = new NotificationService(store, faultHandler, logger, 2)) {
            PublishReport report = ns.publish(UNIT).get(3, TimeUnit.SECONDS);
            assertEquals(1, report.delivered());
        }
        assertTrue(reentered.await(1, TimeUnit.SECONDS));
    }

    @Test
    void slowListenerDoesNotBlockOthers() throws Exception {
        CountDownLatch fastDone = new CountDownLatch(3);
        CountDownLatch release = new CountDownLatch(1);
        store.subscribe("SLOW", UNIT, unit -> {
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        for (int i = 1; i <= 3; i++) {
            store.subscribe("FAST" + i, UNIT, unit -> fastDone.countDown());
        }
        try (NotificationService ns = new NotificationService(store, faultHandler, logger, 4)) {
            CompletableFuture<PublishReport> pending = ns.publish(UNIT);
            assertTrue(fastDone.await(2, TimeUnit.SECONDS));   // fast ones finish while SLOW is stuck
            assertFalse(pending.isDone());
            release.countDown();
            assertEquals(4, pending.get(3, TimeUnit.SECONDS).delivered());
        }
    }
}
