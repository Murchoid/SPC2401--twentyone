package ke.kyu.campusgrade.server.store;

import ke.kyu.campusgrade.common.model.MarkKey;
import ke.kyu.campusgrade.common.model.MarkRecord;

import java.time.Instant;
import java.util.ArrayList;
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
        MarkKey key = new MarkKey(studentId, unitCode);
        lock.writeLock().lock();
        try {
            MarkRecord record = new MarkRecord(studentId, unitCode, mark, false, Instant.now());
            marks.put(key, record);
            return record;
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public Optional<MarkRecord> findMark(MarkKey key) {
        lock.readLock().lock();
        try {
            return Optional.ofNullable(marks.get(key));
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public boolean exists(MarkKey key) {
        lock.readLock().lock();
        try {
            return marks.containsKey(key);
        } finally {
            lock.readLock().unlock();
        }
    }

    @Override
    public int publishUnitMarks(String unitCode) {
        Instant now = Instant.now();
        int updated = 0;
        lock.writeLock().lock();
        try {
            for (Map.Entry<MarkKey, MarkRecord> entry : marks.entrySet()) {
                if (entry.getKey().getUnitCode().equals(unitCode)) {
                    entry.setValue(entry.getValue().withPublished(true, now));
                    updated++;
                }
            }
            return updated;
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public List<MarkRecord> findByUnit(String unitCode) {
        lock.readLock().lock();
        try {
            List<MarkRecord> result = new ArrayList<>();
            for (Map.Entry<MarkKey, MarkRecord> entry : marks.entrySet()) {
                if (entry.getKey().getUnitCode().equals(unitCode)) {
                    result.add(entry.getValue());
                }
            }
            return List.copyOf(result);
        } finally {
            lock.readLock().unlock();
        }
    }
}
