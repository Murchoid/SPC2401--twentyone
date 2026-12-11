package ke.kyu.campusgrade.client.student;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.common.exception.CampusGradeException;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.GradeService;
import ke.kyu.campusgrade.remote.api.StudentListener;

import java.rmi.RemoteException;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Student-facing client logic managing mark retrieval, callback export, subscription, and shutdown.
 */
public class StudentClient {

    private final String studentId;
    private final GradeService gradeService;
    private final RetryingRemoteInvoker invoker;
    private final StudentListenerImpl listenerImpl;
    private final Set<String> subscribedUnits = ConcurrentHashMap.newKeySet();
    private StudentListener exportedStub;

    public StudentClient(String studentId, GradeService gradeService, RetryingRemoteInvoker invoker) {
        this(studentId, gradeService, invoker, null);
    }

    public StudentClient(
            String studentId,
            GradeService gradeService,
            RetryingRemoteInvoker invoker,
            Consumer<String> onNotify) {
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
        this.gradeService = Objects.requireNonNull(gradeService, "gradeService must not be null");
        this.invoker = Objects.requireNonNull(invoker, "invoker must not be null");
        this.listenerImpl = new StudentListenerImpl(studentId, onNotify);
    }

    public MarkRecord getMark(String unitCode) throws RemoteException, CampusGradeException {
        return invoker.invoke("getMark", () -> gradeService.getMark(studentId, unitCode));
    }

    public synchronized SubscriptionRecord subscribe(String unitCode) throws RemoteException, CampusGradeException {
        if (exportedStub == null) {
            exportedStub = listenerImpl.export();
        }
        SubscriptionRecord record = invoker.invoke("subscribe",
                () -> gradeService.subscribe(studentId, unitCode, exportedStub));
        subscribedUnits.add(unitCode);
        return record;
    }

    public void unsubscribe(String unitCode) throws RemoteException, CampusGradeException {
        invoker.invoke("unsubscribe", () -> {
            gradeService.unsubscribe(studentId, unitCode);
            return null;
        });
        subscribedUnits.remove(unitCode);
    }

    public List<String> getNotifiedUnits() {
        return listenerImpl.getNotifiedUnits();
    }

    public synchronized void shutdown() {
        for (String unitCode : List.copyOf(subscribedUnits)) {
            try {
                gradeService.unsubscribe(studentId, unitCode);
            } catch (Exception ignored) {
                // Best-effort unsubscribe during shutdown.
            }
            subscribedUnits.remove(unitCode);
        }
        if (exportedStub != null) {
            listenerImpl.unexport();
            exportedStub = null;
        }
    }
}
