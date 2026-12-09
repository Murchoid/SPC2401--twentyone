package ke.kyu.campusgrade.server.store;

import ke.kyu.campusgrade.common.model.MarkKey;
import ke.kyu.campusgrade.common.model.MarkRecord;

import java.util.List;
import java.util.Optional;

/**
 * Thread-safe storage boundary for student marks.
 * Implementations must guarantee atomic multi-step updates and never expose internal mutable collections.
 */
public interface MarkStore {

    MarkRecord saveOrUpdate(String studentId, String unitCode, int mark);

    Optional<MarkRecord> findMark(MarkKey key);

    boolean exists(MarkKey key);

    int publishUnitMarks(String unitCode);

    List<MarkRecord> findByUnit(String unitCode);
}
