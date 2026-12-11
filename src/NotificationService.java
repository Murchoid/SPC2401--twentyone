package kyucampusgrade.notification;

import kyucampusgrade.fault.FailureLogger;
import kyucampusgrade.fault.FaultHandler;
import kyucampusgrade.notification.SubscriptionStore.Subscription;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Delivers "marks published" callbacks on a dedicated worker pool, separate from the RMI
 * request threads, with every listener isolated from every other.
 *
 * publish(unit):
 *   1. take a snapshot of live subscribers (store lock released before returning),
 *   2. submit one task per subscriber to the worker pool,
 *   3. each task calls the listener with NO lock held; on any failure it logs, removes
 *      that subscription, and reports failure without affecting other tasks.
 *
 * Deployment tip: a hung student machine blocks one worker until the socket gives up. Bound
 * that by starting the server JVM with e.g.
 *   -Dsun.rmi.transport.tcp.responseTimeout=3000 -Dsun.rmi.transport.proxy.connectTimeout=3000
 */
public final class NotificationService implements AutoCloseable {

    public record PublishReport(String unitCode, int attempted, int delivered,
                                List<String> failedStudentIds, Duration elapsed) { }

    private static final AtomicInteger THREAD_IDS = new AtomicInteger();

    private final SubscriptionStore store;
    private final FaultHandler faultHandler;
    private final FailureLogger logger;
    private final ExecutorService workers;

    public NotificationService(SubscriptionStore store, FaultHandler faultHandler,
                               FailureLogger logger, int workerThreads) {
        if (workerThreads < 1) {
            throw new IllegalArgumentException("workerThreads must be >= 1");
        }
        this.store = Objects.requireNonNull(store, "store");
        this.faultHandler = Objects.requireNonNull(faultHandler, "faultHandler");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.workers = Executors.newFixedThreadPool(workerThreads, r -> {
            Thread t = new Thread(r, "notify-worker-" + THREAD_IDS.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * Starts notifying and returns immediately. publishMarks() may return the future's result
     * (join/get with a timeout) or just fire-and-forget; either way no lock is held.
     */
    public CompletableFuture<PublishReport> publish(String unitCode) {
        long startNanos = System.nanoTime();
        List<Subscription> snapshot = store.snapshot(unitCode);      // lock already released
        logger.info("NotificationService", "publish", null,
                "notifying " + snapshot.size() + " subscribers of unit " + unitCode);
        if (snapshot.isEmpty()) {
            return CompletableFuture.completedFuture(
                    new PublishReport(unitCode, 0, 0, List.of(), Duration.ZERO));
        }

        List<CompletableFuture<Boolean>> deliveries = new ArrayList<>(snapshot.size());
        for (Subscription sub : snapshot) {
            deliveries.add(CompletableFuture
                    .supplyAsync(() -> deliver(sub, unitCode), workers)
                    .exceptionally(t -> Boolean.FALSE));             // belt and braces: never poison the batch
        }

        return CompletableFuture.allOf(deliveries.toArray(new CompletableFuture<?>[0])).thenApply(ignored -> {
            List<String> failed = new ArrayList<>();
            int ok = 0;
            for (int i = 0; i < snapshot.size(); i++) {
                if (deliveries.get(i).join()) {
                    ok++;
                } else {
                    failed.add(snapshot.get(i).studentId());
                }
            }
            return new PublishReport(unitCode, snapshot.size(), ok, List.copyOf(failed),
                    Duration.ofNanos(System.nanoTime() - startNanos));
        });
    }

    private boolean deliver(Subscription sub, String unitCode) {
        try {
            sub.listener().markPublished(unitCode);                  // remote call, no lock held
            return true;
        } catch (Exception e) {
            if (faultHandler.onCallbackFailure(sub.studentId(), unitCode, e)) {
                store.remove(sub);
            }
            return false;
        }
    }

    @Override
    public void close() {
        workers.shutdown();
        try {
            if (!workers.awaitTermination(2, TimeUnit.SECONDS)) {
                workers.shutdownNow();
            }
        } catch (InterruptedException e) {
            workers.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
