package ke.kyu.campusgrade.client.student;

import ke.kyu.campusgrade.remote.api.StudentListener;

import java.rmi.NoSuchObjectException;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Remote callback implementation exported by the student client.
 */
public class StudentListenerImpl implements StudentListener {

    private final String studentId;
    private final List<String> notifiedUnits = new CopyOnWriteArrayList<>();
    private final Consumer<String> onNotify;

    public StudentListenerImpl(String studentId) {
        this(studentId, null);
    }

    public StudentListenerImpl(String studentId, Consumer<String> onNotify) {
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
        this.onNotify = onNotify;
    }

    public StudentListener export() throws RemoteException {
        return (StudentListener) UnicastRemoteObject.exportObject(this, 0);
    }

    public void unexport() {
        try {
            UnicastRemoteObject.unexportObject(this, true);
        } catch (NoSuchObjectException ignored) {
            // Already unexported.
        }
    }

    @Override
    public void markPublished(String unitCode) throws RemoteException {
        notifiedUnits.add(unitCode);
        System.out.printf("[%s] Notification for student=%s: marks published for unit=%s%n",
                Instant.now(), studentId, unitCode);
        if (onNotify != null) {
            onNotify.accept(unitCode);
        }
    }

    public List<String> getNotifiedUnits() {
        return List.copyOf(notifiedUnits);
    }
}
