package ke.kyu.campusgrade.server.subscription;

import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.StudentListener;

import java.time.Duration;
import java.util.List;

/**
 * Manages lease-based unit subscriptions for remote StudentListener callbacks.
 */
public interface SubscriptionManager {

    SubscriptionRecord subscribe(String studentId, String unitCode, StudentListener listener, Duration leaseDuration);

    void unsubscribe(String studentId, String unitCode);

    void unsubscribeAll(String studentId);

    /**
     * Returns an immutable snapshot of active (non-expired) subscribers for the given unit.
     */
    List<SubscriptionRecord> getActiveSubscribersSnapshot(String unitCode);

    /**
     * Removes expired subscriptions and returns the number removed.
     */
    int purgeExpired();

    /**
     * Removes a listener that failed during callback delivery.
     */
    void removeUnreachable(String studentId, String unitCode, StudentListener listener);
}
