package ke.kyu.campusgrade.common.protocol;

import ke.kyu.campusgrade.common.exception.InvalidMarkException;
import ke.kyu.campusgrade.common.exception.InvalidSubscriptionException;

/**
 * Shared input validation helpers for remote and server boundaries.
 */
public final class ValidationUtils {

    private ValidationUtils() {
    }

    public static void validateMark(int mark) throws InvalidMarkException {
        if (mark < ProtocolConstants.MIN_MARK || mark > ProtocolConstants.MAX_MARK) {
            throw new InvalidMarkException(
                    "Mark must be between " + ProtocolConstants.MIN_MARK
                            + " and " + ProtocolConstants.MAX_MARK + ", got: " + mark);
        }
    }

    public static String requireNonBlank(String value, String fieldName) throws InvalidMarkException {
        if (value == null || value.isBlank()) {
            throw new InvalidMarkException(fieldName + " must not be null or blank");
        }
        return value.trim();
    }

    public static String requireSubscriptionField(String value, String fieldName)
            throws InvalidSubscriptionException {
        if (value == null || value.isBlank()) {
            throw new InvalidSubscriptionException(fieldName + " must not be null or blank");
        }
        return value.trim();
    }
}
