package ke.kyu.campusgrade.server.notification;

import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.server.concurrency.ExecutorFactory;
import ke.kyu.campusgrade.server.fault.FaultHandler;
import ke.kyu.campusgrade.server.logging.FailureLogger;
import ke.kyu.campusgrade.server.subscription.SubscriptionManager;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

/**
 * ExecutorService-backed NotificationService.
 * Dispatches callbacks per subscriber on a dedicated worker pool without holding locks,
 * isolates listener failures, and removes unreachable listeners.
 */
public class AsyncNotificationService implements NotificationService {

    public record PublishReport(String unitCode, int attempted, int delivered,
                                List<String> failedStudentIds, Duration elapsed) { }

    private final SubscriptionManager subscriptionManager;
    private final FailureLogger failureLogger;
    private final FaultHandler faultHandler;
    private final ExecutorService executor;

    public AsyncNotificationService(
            SubscriptionManager subscriptionManager,
            FailureLogger failureLogger,
            ExecutorService executor) {
        this(subscriptionManager, new FaultHandler(failureLogger), failureLogger, executor);
    }

    public AsyncNotificationService(
            SubscriptionManager subscriptionManager,
            FaultHandler faultHandler,
            FailureLogger failureLogger,
            ExecutorService executor) {
        this.subscriptionManager = Objects.requireNonNull(subscriptionManager, "subscriptionManager must not be null");
        this.faultHandler = Objects.requireNonNull(faultHandler, "faultHandler must not be null");
        this.failureLogger = Objects.requireNonNull(failureLogger, "failureLogger must not be null");
        this.executor = Objects.requireNonNull(executor, "executor must not be null");
    }

    @Override
    public void notifyUnitPublished(String unitCode) {
        publish(unitCode);
    }

    /**
     * Dispatches notifications asynchronously and returns a future with delivery statistics.
     */
    public CompletableFuture<PublishReport> publish(String unitCode) {
        long startNanos = System.nanoTime();
        List<SubscriptionRecord> snapshot = subscriptionManager.getActiveSubscribersSnapshot(unitCode);
        failureLogger.info("AsyncNotificationService", "publish", null,
                "notifying " + snapshot.size() + " subscribers of unit " + unitCode);
        if (snapshot.isEmpty()) {
            return CompletableFuture.completedFuture(
                    new PublishReport(unitCode, 0, 0, List.of(), Duration.ZERO));
        }

        List<CompletableFuture<Boolean>> deliveries = new ArrayList<>(snapshot.size());
        for (SubscriptionRecord sub : snapshot) {
            deliveries.add(CompletableFuture
                    .supplyAsync(() -> deliver(sub, unitCode), executor)
                    .exceptionally(t -> Boolean.FALSE));
        }

        return CompletableFuture.allOf(deliveries.toArray(new CompletableFuture<?>[0])).thenApply(ignored -> {
            List<String> failed = new ArrayList<>();
            int ok = 0;
            for (int i = 0; i < snapshot.size(); i++) {
                if (deliveries.get(i).join()) {
                    ok++;
                } else {
                    failed.add(snapshot.get(i).getStudentId());
                }
            }
            return new PublishReport(unitCode, snapshot.size(), ok, List.copyOf(failed),
                    Duration.ofNanos(System.nanoTime() - startNanos));
        });
    }

    private boolean deliver(SubscriptionRecord sub, String unitCode) {
        try {
            sub.getListener().markPublished(unitCode);
            return true;
        } catch (Exception ex) {
            if (faultHandler.onCallbackFailure(sub.getStudentId(), unitCode, ex)) {
                subscriptionManager.removeUnreachable(sub.getStudentId(), unitCode, sub.getListener());
            }
            return false;
        }
    }

    @Override
    public void shutdown() {
        ExecutorFactory.shutdownGracefully(executor, 5);
    }
}
