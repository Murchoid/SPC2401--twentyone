package ke.kyu.campusgrade.common.exception;

/**
 * Thrown when a subscription or unsubscription request has invalid arguments or lease state.
 */
public class InvalidSubscriptionException extends CampusGradeException {

    private static final long serialVersionUID = 1L;

    public InvalidSubscriptionException(String message) {
        super(message);
    }
}
