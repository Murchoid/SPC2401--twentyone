package ke.kyu.campusgrade.common.model;

import ke.kyu.campusgrade.remote.api.StudentListener;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * Represents a student's lease-based subscription to mark publication notifications for a unit.
 */
public final class SubscriptionRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String studentId;
    private final String unitCode;
    private final StudentListener listener;
    private final Instant expiresAt;

    public SubscriptionRecord(String studentId, String unitCode, StudentListener listener, Instant expiresAt) {
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
        this.unitCode = Objects.requireNonNull(unitCode, "unitCode must not be null");
        this.listener = Objects.requireNonNull(listener, "listener must not be null");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt must not be null");
    }

    public String getStudentId() {
        return studentId;
    }

    public String getUnitCode() {
        return unitCode;
    }

    public StudentListener getListener() {
        return listener;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isExpired(Instant now) {
        return !expiresAt.isAfter(now);
    }
}
