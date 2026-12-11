package ke.kyu.campusgrade.server.store;

import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.model.ProcessedRequest;
import ke.kyu.campusgrade.common.model.SubmissionRequest;
import ke.kyu.campusgrade.common.model.SubmissionResult;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory RequestDeduplicationStore.
 * Note: Deduplication state is lost on server restart unless backed by persistent storage.
 */
public class InMemoryRequestDeduplicationStore implements RequestDeduplicationStore {

    private final Map<String, ProcessedRequest> processedRequests = new ConcurrentHashMap<>();

    @Override
    public Optional<SubmissionResult> checkDuplicate(SubmissionRequest request)
            throws DuplicateRequestConflictException {
        // TODO: Look up requestId; if present, compare payload via hasSamePayload().
        // Return Optional.of(existing.getResult()) on match, or throw DuplicateRequestConflictException on mismatch.
        throw new UnsupportedOperationException("TODO: implement InMemoryRequestDeduplicationStore.checkDuplicate");
    }

    @Override
    public ProcessedRequest recordProcessed(SubmissionRequest request, SubmissionResult result) {
        // TODO: Store ProcessedRequest atomically under request.getRequestId().
        throw new UnsupportedOperationException("TODO: implement InMemoryRequestDeduplicationStore.recordProcessed");
    }
}
