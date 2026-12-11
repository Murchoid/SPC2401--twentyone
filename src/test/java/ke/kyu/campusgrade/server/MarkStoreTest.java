package ke.kyu.campusgrade.server;

import ke.kyu.campusgrade.common.model.MarkKey;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.server.store.InMemoryMarkStore;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for InMemoryMarkStore.
 */
class MarkStoreTest {

    @Test
    void storesAndRetrievesValidMark() {
        InMemoryMarkStore store = new InMemoryMarkStore();
        MarkRecord saved = store.saveOrUpdate("STU-001", "SPC2401", 84);

        assertEquals("STU-001", saved.getStudentId());
        assertEquals("SPC2401", saved.getUnitCode());
        assertEquals(84, saved.getMark());
        assertFalse(saved.isPublished());

        MarkKey key = new MarkKey("STU-001", "SPC2401");
        assertTrue(store.exists(key));
        Optional<MarkRecord> found = store.findMark(key);
        assertTrue(found.isPresent());
        assertEquals(84, found.get().getMark());
        assertFalse(store.exists(new MarkKey("STU-999", "SPC2401")));
    }

    @Test
    void updatesExistingMarkAtomically() {
        InMemoryMarkStore store = new InMemoryMarkStore();
        store.saveOrUpdate("STU-001", "SPC2401", 70);
        store.publishUnitMarks("SPC2401");

        MarkRecord updated = store.saveOrUpdate("STU-001", "SPC2401", 92);
        assertEquals(92, updated.getMark());
        assertFalse(updated.isPublished());

        MarkRecord fetched = store.findMark(new MarkKey("STU-001", "SPC2401")).orElseThrow();
        assertEquals(92, fetched.getMark());
    }

    @Test
    void publishesMarksForSpecificUnitOnly() {
        InMemoryMarkStore store = new InMemoryMarkStore();
        store.saveOrUpdate("STU-001", "SPC2401", 75);
        store.saveOrUpdate("STU-002", "SPC2401", 88);
        store.saveOrUpdate("STU-001", "SPC2402", 64);

        int publishedCount = store.publishUnitMarks("SPC2401");
        assertEquals(2, publishedCount);

        List<MarkRecord> spc2401 = store.findByUnit("SPC2401");
        assertEquals(2, spc2401.size());
        assertTrue(spc2401.stream().allMatch(MarkRecord::isPublished));
        assertThrows(UnsupportedOperationException.class, () -> spc2401.add(spc2401.get(0)));

        MarkRecord otherUnit = store.findMark(new MarkKey("STU-001", "SPC2402")).orElseThrow();
        assertFalse(otherUnit.isPublished());
    }

    @Test
    void handlesConcurrentSubmissionsSafely() throws Exception {
        InMemoryMarkStore store = new InMemoryMarkStore();
        int threads = 16;
        int submissionsPerThread = 25;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Callable<Void>> tasks = new ArrayList<>();

        for (int t = 0; t < threads; t++) {
            final int threadId = t;
            tasks.add(() -> {
                startGate.await();
                for (int i = 0; i < submissionsPerThread; i++) {
                    String studentId = "STU-" + threadId + "-" + i;
                    store.saveOrUpdate(studentId, "SPC2401", (threadId + i) % 101);
                }
                return null;
            });
        }

        List<Future<Void>> futures = new ArrayList<>();
        for (Callable<Void> task : tasks) {
            futures.add(pool.submit(task));
        }
        startGate.countDown();
        for (Future<Void> future : futures) {
            future.get(5, TimeUnit.SECONDS);
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));

        assertEquals(threads * submissionsPerThread, store.findByUnit("SPC2401").size());
    }
}
