package ke.kyu.campusgrade.common.protocol;

/**
 * Shared protocol and validation constants for KYUCampusGrade.
 */
public final class ProtocolConstants {

    public static final int MIN_MARK = 0;
    public static final int MAX_MARK = 100;

    public static final String DEFAULT_REGISTRY_HOST = "localhost";
    public static final int DEFAULT_REGISTRY_PORT = 1099;
    public static final String DEFAULT_SERVICE_NAME = "KYUCampusGradeService";
    public static final String DEFAULT_SERVER_HOSTNAME = "localhost";

    public static final int DEFAULT_NOTIFICATION_WORKERS = 4;
    public static final long DEFAULT_SUBSCRIPTION_LEASE_MILLIS = 300_000L;
    public static final long DEFAULT_CLIENT_TIMEOUT_MILLIS = 5_000L;
    public static final int DEFAULT_RETRY_COUNT = 3;
    public static final long DEFAULT_RETRY_DELAY_MILLIS = 500L;

    private ProtocolConstants() {
    }
}
