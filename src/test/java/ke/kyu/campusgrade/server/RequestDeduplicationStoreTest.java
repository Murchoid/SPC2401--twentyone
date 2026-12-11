package ke.kyu.campusgrade.server;

import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.model.SubmissionRequest;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.server.logging.FailureLogger;
import ke.kyu.campusgrade.server.store.InMemoryRequestDeduplicationStore;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for InMemoryRequestDeduplicationStore.
 */
class RequestDeduplicationStoreTest {

    private static final class MutableClock extends Clock {
        private volatile Instant now = Instant.parse("2026-12-09T08:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
        void advance(Duration d) { now = now.plus(d); }
    }

    @Test
    void returnsCachedResultForDuplicateRequestIdWithSamePayload() throws Exception {
        InMemoryRequestDeduplicationStore store = new InMemoryRequestDeduplicationStore();
        SubmissionRequest req = new SubmissionRequest("req-1", "STU-001", "SPC2401", 80);
        SubmissionResult res = new SubmissionResult("req-1", "STU-001", "SPC2401", 80, false, "Saved", Instant.now());

        assertTrue(store.checkDuplicate(req).isEmpty());
        store.recordProcessed(req, res);

        Optional<SubmissionResult> duplicate = store.checkDuplicate(
                new SubmissionRequest("req-1", "STU-001", "SPC2401", 80));
        assertTrue(duplicate.isPresent());
        assertEquals(80, duplicate.get().getMark());
        assertEquals("req-1", duplicate.get().getRequestId());
    }

    @Test
    void rejectsDuplicateRequestIdWithConflictingPayload() {
        InMemoryRequestDeduplicationStore store = new InMemoryRequestDeduplicationStore();
        SubmissionRequest req = new SubmissionRequest("req-1", "STU-001", "SPC2401", 80);
        SubmissionResult res = new SubmissionResult("req-1", "STU-001", "SPC2401", 80, false, "Saved", Instant.now());
        store.recordProcessed(req, res);

        SubmissionRequest conflicting = new SubmissionRequest("req-1", "STU-001", "SPC2401", 95);
        assertThrows(DuplicateRequestConflictException.class, () -> store.checkDuplicate(conflicting));
    }

    @Test
    void expiredRequestIdsArePurged() {
        MutableClock clock = new MutableClock();
        FailureLogger logger = new FailureLogger(clock, null, false);
        InMemoryRequestDeduplicationStore store =
                new InMemoryRequestDeduplicationStore(clock, Duration.ofMinutes(10), logger);

        SubmissionRequest oldReq = new SubmissionRequest("old", "STU-001", "SPC2401", 70);
        store.recordProcessed(oldReq,
                new SubmissionResult("old", "STU-001", "SPC2401", 70, false, "Saved", clock.instant()));

        clock.advance(Duration.ofMinutes(11));

        SubmissionRequest newReq = new SubmissionRequest("new", "STU-001", "SPC2401", 75);
        store.recordProcessed(newReq,
                new SubmissionResult("new", "STU-001", "SPC2401", 75, false, "Saved", clock.instant()));

        assertEquals(1, store.purgeExpired());
        assertFalse(store.contains("old"));
        assertTrue(store.contains("new"));
    }
}
