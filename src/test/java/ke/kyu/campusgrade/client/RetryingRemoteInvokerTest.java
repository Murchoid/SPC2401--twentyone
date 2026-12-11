package ke.kyu.campusgrade.client;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker.RetriesExhaustedException;
import ke.kyu.campusgrade.common.exception.InvalidMarkException;
import ke.kyu.campusgrade.common.model.SubmissionRequest;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.server.fault.FaultHandler;
import ke.kyu.campusgrade.server.logging.FailureLogger;
import ke.kyu.campusgrade.server.store.InMemoryRequestDeduplicationStore;
import org.junit.jupiter.api.Test;

import java.rmi.RemoteException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for RetryingRemoteInvoker, FaultHandler, and FailureLogger.
 */
class RetryingRemoteInvokerTest {

    private static final class FixedClock extends Clock {
        private final Instant now = Instant.parse("2026-12-09T08:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final FixedClock clock = new FixedClock();
    private final FailureLogger logger = new FailureLogger(clock, null, false);
    private final FaultHandler faultHandler = new FaultHandler(logger);

    private RetryingRemoteInvoker invoker() {
        return new RetryingRemoteInvoker(
                new RetryingRemoteInvoker.Config(3, Duration.ofMillis(300), Duration.ofMillis(10),
                        Duration.ofMillis(20), 2.0),
                faultHandler);
    }

    @Test
    void lostReplyThenRetryAppliesMarkOnce() throws Exception {
        InMemoryRequestDeduplicationStore dedup = new InMemoryRequestDeduplicationStore();
        AtomicInteger stored = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();

        try (RetryingRemoteInvoker inv = invoker()) {
            SubmissionResult result = inv.invoke("submitMark", "req-1", () -> {
                SubmissionRequest req = new SubmissionRequest("req-1", "STU-001", "SPC2401", 78);
                Optional<SubmissionResult> existing = dedup.checkDuplicate(req);
                SubmissionResult res;
                if (existing.isPresent()) {
                    res = existing.get();
                } else {
                    stored.incrementAndGet();
                    res = new SubmissionResult("req-1", "STU-001", "SPC2401", 78, false, "Saved", clock.instant());
                    dedup.recordProcessed(req, res);
                }
                if (calls.incrementAndGet() == 1) {
                    throw new RemoteException("reply lost");
                }
                return res;
            });
            assertEquals(78, result.getMark());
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
                    try {
                        Thread.sleep(2000);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new RemoteException("interrupted", e);
                    }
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
            assertThrows(InvalidMarkException.class, () -> inv.invoke("submitMark", "req-3", () -> {
                calls.incrementAndGet();
                throw new InvalidMarkException("mark out of range");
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
}
