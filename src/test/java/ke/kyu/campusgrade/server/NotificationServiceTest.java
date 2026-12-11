package ke.kyu.campusgrade.server;

import ke.kyu.campusgrade.remote.api.StudentListener;
import ke.kyu.campusgrade.server.fault.FaultHandler;
import ke.kyu.campusgrade.server.logging.FailureLogger;
import ke.kyu.campusgrade.server.notification.AsyncNotificationService;
import ke.kyu.campusgrade.server.notification.AsyncNotificationService.PublishReport;
import ke.kyu.campusgrade.server.subscription.InMemorySubscriptionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.rmi.RemoteException;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for AsyncNotificationService.
 */
class NotificationServiceTest {

    private static final String UNIT = "SPC2401";

    private final FailureLogger logger = new FailureLogger(Clock.systemUTC(), null, false);
    private final FaultHandler faultHandler = new FaultHandler(logger);
    private final InMemorySubscriptionManager manager = new InMemorySubscriptionManager(Clock.systemUTC(), logger);
    private final AsyncNotificationService service =
            new AsyncNotificationService(manager, faultHandler, logger, Executors.newFixedThreadPool(4));

    @AfterEach
    void tearDown() {
        service.shutdown();
        manager.close();
    }

    @Test
    void dispatchesCallbacksAsynchronouslyToActiveListeners() throws Exception {
        AtomicInteger delivered = new AtomicInteger();
        manager.subscribe("S1", UNIT, unit -> delivered.incrementAndGet(), Duration.ofMinutes(5));
        manager.subscribe("S2", UNIT, unit -> delivered.incrementAndGet(), Duration.ofMinutes(5));

        PublishReport report = service.publish(UNIT).get(3, TimeUnit.SECONDS);
        assertEquals(2, report.attempted());
        assertEquals(2, report.delivered());
        assertTrue(report.failedStudentIds().isEmpty());
        assertEquals(2, delivered.get());
    }

    @Test
    void removesFailedListenerWithoutBlockingOtherListeners() throws Exception {
        AtomicInteger delivered = new AtomicInteger();
        manager.subscribe("S1", UNIT, unit -> delivered.incrementAndGet(), Duration.ofMinutes(5));
        manager.subscribe("S2", UNIT, unit -> { throw new RemoteException("offline"); }, Duration.ofMinutes(5));
        manager.subscribe("S3", UNIT, unit -> delivered.incrementAndGet(), Duration.ofMinutes(5));

        PublishReport report = service.publish(UNIT).get(3, TimeUnit.SECONDS);
        assertEquals(3, report.attempted());
        assertEquals(2, report.delivered());
        assertEquals(List.of("S2"), report.failedStudentIds());
        assertEquals(2, delivered.get());
        assertEquals(2, manager.getActiveSubscribersSnapshot(UNIT).size());
    }

    @Test
    void callbackMayReenterStoreWithoutDeadlock() throws Exception {
        CountDownLatch reentered = new CountDownLatch(1);
        StudentListener noop = unit -> { };
        manager.subscribe("S1", UNIT, unit -> {
            manager.getActiveSubscribersSnapshot(UNIT);
            manager.subscribe("S9", "OTHER", noop, Duration.ofMinutes(5));
            reentered.countDown();
        }, Duration.ofMinutes(5));

        PublishReport report = service.publish(UNIT).get(3, TimeUnit.SECONDS);
        assertEquals(1, report.delivered());
        assertTrue(reentered.await(1, TimeUnit.SECONDS));
    }

    @Test
    void slowListenerDoesNotBlockOthers() throws Exception {
        CountDownLatch fastDone = new CountDownLatch(3);
        CountDownLatch release = new CountDownLatch(1);
        manager.subscribe("SLOW", UNIT, unit -> {
            try {
                release.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, Duration.ofMinutes(5));
        for (int i = 1; i <= 3; i++) {
            manager.subscribe("FAST" + i, UNIT, unit -> fastDone.countDown(), Duration.ofMinutes(5));
        }

        CompletableFuture<PublishReport> pending = service.publish(UNIT);
        assertTrue(fastDone.await(2, TimeUnit.SECONDS));
        assertFalse(pending.isDone());
        release.countDown();
        assertEquals(4, pending.get(3, TimeUnit.SECONDS).delivered());
    }
}
