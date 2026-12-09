package ke.kyu.campusgrade.common.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * Immutable composite key identifying a student's mark in a specific unit.
 */
public final class MarkKey implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String studentId;
    private final String unitCode;

    public MarkKey(String studentId, String unitCode) {
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
        this.unitCode = Objects.requireNonNull(unitCode, "unitCode must not be null");
    }

    public String getStudentId() {
        return studentId;
    }

    public String getUnitCode() {
        return unitCode;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof MarkKey other)) {
            return false;
        }
        return studentId.equals(other.studentId) && unitCode.equals(other.unitCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(studentId, unitCode);
    }

    @Override
    public String toString() {
        return "MarkKey{studentId='" + studentId + "', unitCode='" + unitCode + "'}";
    }
}
