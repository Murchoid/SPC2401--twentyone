package ke.kyu.campusgrade.client.student;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.common.exception.CampusGradeException;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.GradeService;
import ke.kyu.campusgrade.remote.api.StudentListener;

import java.rmi.RemoteException;
import java.util.Objects;

/**
 * Student-facing client logic managing mark retrieval, callback export, subscription, and shutdown.
 */
public class StudentClient {

    private final String studentId;
    private final GradeService gradeService;
    private final RetryingRemoteInvoker invoker;
    private final StudentListenerImpl listenerImpl;
    private StudentListener exportedStub;

    public StudentClient(String studentId, GradeService gradeService, RetryingRemoteInvoker invoker) {
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
        this.gradeService = Objects.requireNonNull(gradeService, "gradeService must not be null");
        this.invoker = Objects.requireNonNull(invoker, "invoker must not be null");
        this.listenerImpl = new StudentListenerImpl(studentId);
    }

    public MarkRecord getMark(String unitCode) throws RemoteException, CampusGradeException {
        // TODO: Use invoker.invoke("getMark", () -> gradeService.getMark(studentId, unitCode)).
        throw new UnsupportedOperationException("TODO: implement StudentClient.getMark");
    }

    public SubscriptionRecord subscribe(String unitCode) throws RemoteException, CampusGradeException {
        // TODO: Export listenerImpl if not yet exported, then call gradeService.subscribe(studentId, unitCode, exportedStub).
        throw new UnsupportedOperationException("TODO: implement StudentClient.subscribe");
    }

    public void unsubscribe(String unitCode) throws RemoteException, CampusGradeException {
        // TODO: Call gradeService.unsubscribe(studentId, unitCode) via invoker.
        throw new UnsupportedOperationException("TODO: implement StudentClient.unsubscribe(unitCode)");
    }

    public void shutdown() {
        // TODO: Unsubscribe from gradeService if needed, then unexport callback stub cleanly.
        if (exportedStub != null) {
            listenerImpl.unexport();
            exportedStub = null;
        }
    }
}
