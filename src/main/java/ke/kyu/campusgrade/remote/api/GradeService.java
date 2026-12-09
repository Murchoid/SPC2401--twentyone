package ke.kyu.campusgrade.remote.api;

import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.exception.InvalidMarkException;
import ke.kyu.campusgrade.common.exception.InvalidSubscriptionException;
import ke.kyu.campusgrade.common.exception.MarkNotFoundException;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * Remote RMI service contract for KYUCampusGrade.
 */
public interface GradeService extends Remote {

    /**
     * Submits or updates a student's mark for a unit.
     * Extends the 3-argument conceptual operation with requestId for idempotent retry deduplication.
     *
     * @param requestId unique client-generated ID reused across retries of the same logical submission
     * @param studentId student identifier
     * @param unitCode  unit code
     * @param mark      mark in range 0..100
     * @return submission outcome including deduplication indicator
     * @throws RemoteException                   on RMI transport/communication failure
     * @throws InvalidMarkException              if mark is outside 0..100 or identifiers are blank
     * @throws DuplicateRequestConflictException if requestId was previously used with a different payload
     */
    SubmissionResult submitMark(String requestId, String studentId, String unitCode, int mark)
            throws RemoteException, InvalidMarkException, DuplicateRequestConflictException;

    /**
     * Retrieves a student's mark for a unit.
     *
     * @param studentId student identifier
     * @param unitCode  unit code
     * @return stored mark record
     * @throws RemoteException      on RMI transport/communication failure
     * @throws MarkNotFoundException if no mark exists for the student and unit
     * @throws InvalidMarkException if identifiers are blank
     */
    MarkRecord getMark(String studentId, String unitCode)
            throws RemoteException, MarkNotFoundException, InvalidMarkException;

    /**
     * Marks all stored records for the given unit as published and triggers async student notifications.
     *
     * @param unitCode unit code to publish
     * @return number of mark records published
     * @throws RemoteException      on RMI transport/communication failure
     * @throws InvalidMarkException if unitCode is blank
     */
    int publishMarks(String unitCode) throws RemoteException, InvalidMarkException;

    /**
     * Registers or renews a lease-based unit subscription for a student's remote listener.
     * Extended with unitCode so students only receive notifications for units they subscribed to.
     *
     * @param studentId student identifier
     * @param unitCode  unit code to subscribe to
     * @param listener  remote callback stub exported by the student client
     * @return active subscription metadata including lease expiry
     * @throws RemoteException              on RMI transport/communication failure
     * @throws InvalidSubscriptionException if arguments or listener are invalid
     */
    SubscriptionRecord subscribe(String studentId, String unitCode, StudentListener listener)
            throws RemoteException, InvalidSubscriptionException;

    /**
     * Unsubscribes a student from notifications for a specific unit.
     *
     * @param studentId student identifier
     * @param unitCode  unit code
     * @throws RemoteException              on RMI transport/communication failure
     * @throws InvalidSubscriptionException if arguments are invalid
     */
    void unsubscribe(String studentId, String unitCode)
            throws RemoteException, InvalidSubscriptionException;

    /**
     * Unsubscribes a student from all unit notifications.
     *
     * @param studentId student identifier
     * @throws RemoteException              on RMI transport/communication failure
     * @throws InvalidSubscriptionException if studentId is invalid
     */
    void unsubscribe(String studentId)
            throws RemoteException, InvalidSubscriptionException;
}
