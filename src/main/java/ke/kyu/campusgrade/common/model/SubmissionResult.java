package ke.kyu.campusgrade.common.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * Immutable result returned for a mark submission, including deduplication status.
 */
public final class SubmissionResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String requestId;
    private final String studentId;
    private final String unitCode;
    private final int mark;
    private final boolean duplicate;
    private final String message;
    private final Instant processedAt;

    public SubmissionResult(
            String requestId,
            String studentId,
            String unitCode,
            int mark,
            boolean duplicate,
            String message,
            Instant processedAt) {
        this.requestId = Objects.requireNonNull(requestId, "requestId must not be null");
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
        this.unitCode = Objects.requireNonNull(unitCode, "unitCode must not be null");
        this.mark = mark;
        this.duplicate = duplicate;
        this.message = Objects.requireNonNull(message, "message must not be null");
        this.processedAt = Objects.requireNonNull(processedAt, "processedAt must not be null");
    }

    public String getRequestId() {
        return requestId;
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

    public boolean isDuplicate() {
        return duplicate;
    }

    public String getMessage() {
        return message;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }

    @Override
    public String toString() {
        return "SubmissionResult{requestId='" + requestId + "', studentId='" + studentId
                + "', unitCode='" + unitCode + "', mark=" + mark
                + ", duplicate=" + duplicate + ", message='" + message + "'}";
    }
}
