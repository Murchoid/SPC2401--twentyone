package ke.kyu.campusgrade.common.exception;

/**
 * Thrown when a mark value is outside 0-100 or required mark fields are invalid.
 */
public class InvalidMarkException extends CampusGradeException {

    private static final long serialVersionUID = 1L;

    public InvalidMarkException(String message) {
        super(message);
    }
}
