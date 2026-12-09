package ke.kyu.campusgrade.common.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * Immutable mark record stored and returned by GradeService.
 */
public final class MarkRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String studentId;
    private final String unitCode;
    private final int mark;
    private final boolean published;
    private final Instant updatedAt;

    public MarkRecord(String studentId, String unitCode, int mark, boolean published, Instant updatedAt) {
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
        this.unitCode = Objects.requireNonNull(unitCode, "unitCode must not be null");
        this.mark = mark;
        this.published = published;
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public String getStudentId() {
        return studentId;
    }

    public String getUnitCode() {
        return unitCode;
    }

    public int getMark() {
        return mark;
    }

    public boolean isPublished() {
        return published;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public MarkRecord withPublished(boolean publishedStatus, Instant timestamp) {
        return new MarkRecord(studentId, unitCode, mark, publishedStatus, timestamp);
    }

    @Override
    public String toString() {
        return "MarkRecord{studentId='" + studentId + "', unitCode='" + unitCode
                + "', mark=" + mark + ", published=" + published + ", updatedAt=" + updatedAt + '}';
    }
}
