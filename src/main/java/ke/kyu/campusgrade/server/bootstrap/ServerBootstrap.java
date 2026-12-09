package ke.kyu.campusgrade.server.bootstrap;

import ke.kyu.campusgrade.common.config.CampusGradeConfig;
import ke.kyu.campusgrade.remote.api.GradeService;
import ke.kyu.campusgrade.server.concurrency.ExecutorFactory;
import ke.kyu.campusgrade.server.config.ServerConfig;
import ke.kyu.campusgrade.server.fault.FaultHandler;
import ke.kyu.campusgrade.server.logging.FailureLogger;
import ke.kyu.campusgrade.server.notification.AsyncNotificationService;
import ke.kyu.campusgrade.server.notification.NotificationService;
import ke.kyu.campusgrade.server.service.GradeServiceImpl;
import ke.kyu.campusgrade.server.store.InMemoryMarkStore;
import ke.kyu.campusgrade.server.store.InMemoryRequestDeduplicationStore;
import ke.kyu.campusgrade.server.store.MarkStore;
import ke.kyu.campusgrade.server.store.RequestDeduplicationStore;
import ke.kyu.campusgrade.server.subscription.InMemorySubscriptionManager;
import ke.kyu.campusgrade.server.subscription.SubscriptionManager;

import java.rmi.NoSuchObjectException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;

/**
 * Application entry point for the KYUCampusGrade RMI server.
 * Initializes components, exports GradeService, binds to the RMI Registry, and handles clean shutdown.
 */
public class ServerBootstrap {

    private final ServerConfig serverConfig;
    private final FailureLogger failureLogger;
    private NotificationService notificationService;
    private GradeServiceImpl serviceInstance;
    private Registry registry;

    public ServerBootstrap(ServerConfig serverConfig) {
        this.serverConfig = serverConfig;
        this.failureLogger = new FailureLogger();
    }

    public static void main(String[] args) {
        CampusGradeConfig config = CampusGradeConfig.load(args);
        ServerBootstrap bootstrap = new ServerBootstrap(new ServerConfig(config));
        try {
            bootstrap.start();
            Runtime.getRuntime().addShutdownHook(new Thread(bootstrap::stop, "kyu-server-shutdown"));
            new CountDownLatch(1).await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            bootstrap.stop();
        } catch (Exception ex) {
            bootstrap.failureLogger.logFailure("ServerBootstrap", "main", null, ex);
            bootstrap.stop();
            System.exit(1);
        }
    }

    public void start() throws RemoteException {
        System.setProperty("java.rmi.server.hostname", serverConfig.getServerHostname());

        MarkStore markStore = new InMemoryMarkStore();
        RequestDeduplicationStore deduplicationStore = new InMemoryRequestDeduplicationStore();
        SubscriptionManager subscriptionManager = new InMemorySubscriptionManager();
        ExecutorService notificationExecutor = ExecutorFactory.newNotificationPool(serverConfig.getNotificationWorkers());
        this.notificationService = new AsyncNotificationService(
                subscriptionManager, failureLogger, notificationExecutor);
        FaultHandler faultHandler = new FaultHandler(failureLogger);

        this.serviceInstance = new GradeServiceImpl(
                markStore,
                deduplicationStore,
                subscriptionManager,
                notificationService,
                faultHandler,
                serverConfig);

        GradeService stub = (GradeService) UnicastRemoteObject.exportObject(serviceInstance, 0);
        this.registry = LocateRegistry.getRegistry(serverConfig.getRegistryHost(), serverConfig.getRegistryPort());
        this.registry.rebind(serverConfig.getServiceName(), stub);

        failureLogger.logInfo("ServerBootstrap", "start",
                "Bound " + serverConfig.getServiceName() + " at "
                        + serverConfig.getRegistryHost() + ":" + serverConfig.getRegistryPort());
    }

    public void stop() {
        if (registry != null) {
            try {
                registry.unbind(serverConfig.getServiceName());
            } catch (Exception ex) {
                failureLogger.logFailure("ServerBootstrap", "unbind", null, ex);
            }
        }
        if (serviceInstance != null) {
            try {
                UnicastRemoteObject.unexportObject(serviceInstance, true);
            } catch (NoSuchObjectException ex) {
                failureLogger.logFailure("ServerBootstrap", "unexport", null, ex);
            }
        }
        if (notificationService != null) {
            notificationService.shutdown();
        }
    }
}
