package ke.kyu.campusgrade.server.subscription;

import ke.kyu.campusgrade.common.model.MarkKey;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.StudentListener;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory SubscriptionManager with lease expiry and unreachable listener cleanup.
 */
public class InMemorySubscriptionManager implements SubscriptionManager {

    private final Map<MarkKey, SubscriptionRecord> subscriptions = new ConcurrentHashMap<>();

    @Override
    public SubscriptionRecord subscribe(
            String studentId,
            String unitCode,
            StudentListener listener,
            Duration leaseDuration) {
        // TODO: Create/renew SubscriptionRecord with Instant.now().plus(leaseDuration) and store under MarkKey.
        throw new UnsupportedOperationException("TODO: implement InMemorySubscriptionManager.subscribe");
    }

    @Override
    public void unsubscribe(String studentId, String unitCode) {
        // TODO: Remove subscription matching MarkKey(studentId, unitCode).
        throw new UnsupportedOperationException("TODO: implement InMemorySubscriptionManager.unsubscribe");
    }

    @Override
    public void unsubscribeAll(String studentId) {
        // TODO: Remove all subscriptions belonging to studentId.
        throw new UnsupportedOperationException("TODO: implement InMemorySubscriptionManager.unsubscribeAll");
    }

    @Override
    public List<SubscriptionRecord> getActiveSubscribersSnapshot(String unitCode) {
        // TODO: Purge or skip expired leases and return an immutable snapshot list for unitCode.
        throw new UnsupportedOperationException("TODO: implement InMemorySubscriptionManager.getActiveSubscribersSnapshot");
    }

    @Override
    public int purgeExpired() {
        // TODO: Remove all subscriptions where record.isExpired(Instant.now()) is true.
        throw new UnsupportedOperationException("TODO: implement InMemorySubscriptionManager.purgeExpired");
    }

    @Override
    public void removeUnreachable(String studentId, String unitCode, StudentListener listener) {
        // TODO: Remove entry only if the stored listener matches the unreachable listener reference.
        throw new UnsupportedOperationException("TODO: implement InMemorySubscriptionManager.removeUnreachable");
    }
}
