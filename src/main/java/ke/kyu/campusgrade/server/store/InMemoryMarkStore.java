package ke.kyu.campusgrade.server.store;

import ke.kyu.campusgrade.common.model.MarkKey;
import ke.kyu.campusgrade.common.model.MarkRecord;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * In-memory thread-safe MarkStore using a ReadWriteLock around an internal map.
 * State is non-persistent and resets on server restart.
 */
public class InMemoryMarkStore implements MarkStore {

    private final Map<MarkKey, MarkRecord> marks = new HashMap<>();
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    @Override
    public MarkRecord saveOrUpdate(String studentId, String unitCode, int mark) {
        // TODO: Acquire write lock, create/update MarkRecord with Instant.now(), and store atomically.
        throw new UnsupportedOperationException("TODO: implement InMemoryMarkStore.saveOrUpdate");
    }

    @Override
    public Optional<MarkRecord> findMark(MarkKey key) {
        // TODO: Acquire read lock and return Optional.ofNullable(marks.get(key)).
        throw new UnsupportedOperationException("TODO: implement InMemoryMarkStore.findMark");
    }

    @Override
    public boolean exists(MarkKey key) {
        // TODO: Acquire read lock and check marks.containsKey(key).
        throw new UnsupportedOperationException("TODO: implement InMemoryMarkStore.exists");
    }

    @Override
    public int publishUnitMarks(String unitCode) {
        // TODO: Acquire write lock, mark all records matching unitCode as published, and return updated count.
        throw new UnsupportedOperationException("TODO: implement InMemoryMarkStore.publishUnitMarks");
    }

    @Override
    public List<MarkRecord> findByUnit(String unitCode) {
        // TODO: Acquire read lock and return an immutable snapshot list of records for unitCode.
        throw new UnsupportedOperationException("TODO: implement InMemoryMarkStore.findByUnit");
    }
}
