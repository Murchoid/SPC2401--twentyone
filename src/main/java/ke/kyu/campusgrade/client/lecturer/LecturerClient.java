package ke.kyu.campusgrade.client.lecturer;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.common.exception.CampusGradeException;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.remote.api.GradeService;

import java.rmi.RemoteException;
import java.util.Objects;
import java.util.UUID;

/**
 * Lecturer-facing client logic separated from RMI discovery and console I/O.
 * Generates a stable requestId per logical submission and reuses it across retries.
 */
public class LecturerClient {

    private final GradeService gradeService;
    private final RetryingRemoteInvoker invoker;

    public LecturerClient(GradeService gradeService, RetryingRemoteInvoker invoker) {
        this.gradeService = Objects.requireNonNull(gradeService, "gradeService must not be null");
        this.invoker = Objects.requireNonNull(invoker, "invoker must not be null");
    }

    public SubmissionResult submitMark(String studentId, String unitCode, int mark)
            throws RemoteException, CampusGradeException {
        final String stableRequestId = UUID.randomUUID().toString();
        return submitMarkWithRequestId(stableRequestId, studentId, unitCode, mark);
    }

    public SubmissionResult submitMarkWithRequestId(String requestId, String studentId, String unitCode, int mark)
            throws RemoteException, CampusGradeException {
        // TODO: Use invoker.invoke("submitMark", () -> gradeService.submitMark(requestId, studentId, unitCode, mark))
        // so the same requestId is preserved across every retry attempt.
        throw new UnsupportedOperationException("TODO: implement LecturerClient.submitMarkWithRequestId");
    }

    public int publishMarks(String unitCode) throws RemoteException, CampusGradeException {
        // TODO: Use invoker.invoke("publishMarks", () -> gradeService.publishMarks(unitCode)).
        throw new UnsupportedOperationException("TODO: implement LecturerClient.publishMarks");
    }
}
