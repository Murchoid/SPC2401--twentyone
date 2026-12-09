package ke.kyu.campusgrade.server.store;

import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.model.ProcessedRequest;
import ke.kyu.campusgrade.common.model.SubmissionRequest;
import ke.kyu.campusgrade.common.model.SubmissionResult;

import java.util.Optional;

/**
 * Tracks processed submission request IDs to support idempotent retries and reject conflicting reuse.
 */
public interface RequestDeduplicationStore {

    /**
     * Checks if requestId was already processed.
     *
     * @param request incoming submission request
     * @return existing result if requestId matches with identical payload; empty if requestId is new
     * @throws DuplicateRequestConflictException if requestId was previously used with a different payload
     */
    Optional<SubmissionResult> checkDuplicate(SubmissionRequest request)
            throws DuplicateRequestConflictException;

    /**
     * Records a newly processed request and its result.
     */
    ProcessedRequest recordProcessed(SubmissionRequest request, SubmissionResult result);
}
