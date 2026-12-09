package ke.kyu.campusgrade.server.notification;

import ke.kyu.campusgrade.server.concurrency.ExecutorFactory;
import ke.kyu.campusgrade.server.logging.FailureLogger;
import ke.kyu.campusgrade.server.subscription.SubscriptionManager;

import java.util.Objects;
import java.util.concurrent.ExecutorService;

/**
 * ExecutorService-backed NotificationService.
 * Dispatches callbacks per subscriber without holding locks and removes unreachable listeners.
 */
public class AsyncNotificationService implements NotificationService {

    private final SubscriptionManager subscriptionManager;
    private final FailureLogger failureLogger;
    private final ExecutorService executor;

    public AsyncNotificationService(
            SubscriptionManager subscriptionManager,
            FailureLogger failureLogger,
            ExecutorService executor) {
        this.subscriptionManager = Objects.requireNonNull(subscriptionManager, "subscriptionManager must not be null");
        this.failureLogger = Objects.requireNonNull(failureLogger, "failureLogger must not be null");
        this.executor = Objects.requireNonNull(executor, "executor must not be null");
    }

    @Override
    public void notifyUnitPublished(String unitCode) {
        // TODO: Obtain immutable snapshot from subscriptionManager.getActiveSubscribersSnapshot(unitCode).
        // For each subscriber, submit a task to executor that calls subscriber.getListener().markPublished(unitCode),
        // catches RemoteException, logs via failureLogger, and removes unreachable listener via subscriptionManager.
        throw new UnsupportedOperationException("TODO: implement AsyncNotificationService.notifyUnitPublished");
    }

    @Override
    public void shutdown() {
        ExecutorFactory.shutdownGracefully(executor, 5);
    }
}
