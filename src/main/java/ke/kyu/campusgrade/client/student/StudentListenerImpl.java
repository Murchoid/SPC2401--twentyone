package ke.kyu.campusgrade.client.student;

import ke.kyu.campusgrade.remote.api.StudentListener;

import java.rmi.NoSuchObjectException;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.time.Instant;
import java.util.Objects;

/**
 * Remote callback implementation exported by the student client.
 */
public class StudentListenerImpl implements StudentListener {

    private final String studentId;

    public StudentListenerImpl(String studentId) {
        this.studentId = Objects.requireNonNull(studentId, "studentId must not be null");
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
        // TODO: Record or display notification timestamp and optionally trigger mark retrieval.
        System.out.printf("[%s] Notification for student=%s: marks published for unit=%s%n",
                Instant.now(), studentId, unitCode);
    }
}
