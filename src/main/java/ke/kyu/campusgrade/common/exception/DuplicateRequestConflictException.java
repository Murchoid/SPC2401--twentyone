package ke.kyu.campusgrade.common.exception;

/**
 * Thrown when a submission request ID is reused with a different payload.
 */
public class DuplicateRequestConflictException extends CampusGradeException {

    private static final long serialVersionUID = 1L;

    public DuplicateRequestConflictException(String message) {
        super(message);
    }
}
