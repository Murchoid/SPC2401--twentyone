package ke.kyu.campusgrade.common.model;

import java.io.Serializable;
import java.util.Objects;

/**
 * Immutable representation of a logical mark submission request.
 */
public final class SubmissionRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String requestId;
    private final String studentId;
    private final String unitCode;
    private final int mark;

    public SubmissionRequest(String requestId, String studentId, String unitCode, int mark) {
        this.requestId = Objects.requireNonNull(requestId, "requestId must not be null");
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
        this.unitCode = Objects.requireNonNull(unitCode, "unitCode must not be null");
        this.mark = mark;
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

    public boolean hasSamePayload(SubmissionRequest other) {
        if (other == null) {
            return false;
        }
        return mark == other.mark
                && studentId.equals(other.studentId)
                && unitCode.equals(other.unitCode);
    }

    @Override
    public String toString() {
        return "SubmissionRequest{requestId='" + requestId + "', studentId='" + studentId
                + "', unitCode='" + unitCode + "', mark=" + mark + '}';
    }
}
