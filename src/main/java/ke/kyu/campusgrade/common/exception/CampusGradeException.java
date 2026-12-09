package ke.kyu.campusgrade.common.exception;

/**
 * Base checked exception for domain and validation errors in KYUCampusGrade.
 * Kept distinct from java.rmi.RemoteException so clients do not retry application errors.
 */
public class CampusGradeException extends Exception {

    private static final long serialVersionUID = 1L;

    public CampusGradeException(String message) {
        super(message);
    }

    public CampusGradeException(String message, Throwable cause) {
        super(message, cause);
    }
}
