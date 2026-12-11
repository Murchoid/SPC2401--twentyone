package ke.kyu.campusgrade.common.exception;

/**
 * Thrown when a requested student or unit mark does not exist.
 */
public class MarkNotFoundException extends CampusGradeException {

    private static final long serialVersionUID = 1L;

    public MarkNotFoundException(String message) {
        super(message);
    }
}
