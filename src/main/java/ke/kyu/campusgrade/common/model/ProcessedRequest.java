package ke.kyu.campusgrade.common.model;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;

/**
 * Metadata stored for a processed submission request ID to support idempotent retries.
 */
public final class ProcessedRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String requestId;
    private final SubmissionRequest originalRequest;
    private final SubmissionResult result;
    private final Instant recordedAt;

    public ProcessedRequest(
            String requestId,
            SubmissionRequest originalRequest,
            SubmissionResult result,
            Instant recordedAt) {
        this.requestId = Objects.requireNonNull(requestId, "requestId must not be null");
        this.originalRequest = Objects.requireNonNull(originalRequest, "originalRequest must not be null");
        this.result = Objects.requireNonNull(result, "result must not be null");
        this.recordedAt = Objects.requireNonNull(recordedAt, "recordedAt must not be null");
    }

    public String getRequestId() {
        return requestId;
    }

    public SubmissionRequest getOriginalRequest() {
        return originalRequest;
    }

    public SubmissionResult getResult() {
        return result;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
