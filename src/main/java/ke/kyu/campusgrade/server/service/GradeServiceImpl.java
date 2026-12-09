package ke.kyu.campusgrade.server.service;

import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.exception.InvalidMarkException;
import ke.kyu.campusgrade.common.exception.InvalidSubscriptionException;
import ke.kyu.campusgrade.common.exception.MarkNotFoundException;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.GradeService;
import ke.kyu.campusgrade.remote.api.StudentListener;
import ke.kyu.campusgrade.server.config.ServerConfig;
import ke.kyu.campusgrade.server.fault.FaultHandler;
import ke.kyu.campusgrade.server.notification.NotificationService;
import ke.kyu.campusgrade.server.store.MarkStore;
import ke.kyu.campusgrade.server.store.RequestDeduplicationStore;
import ke.kyu.campusgrade.server.subscription.SubscriptionManager;

import java.rmi.RemoteException;
import java.util.Objects;

/**
 * Remote GradeService coordinator delegating storage, deduplication, subscriptions,
 * asynchronous notifications, and fault logging to dedicated components.
 */
public class GradeServiceImpl implements GradeService {

    private final MarkStore markStore;
    private final RequestDeduplicationStore deduplicationStore;
    private final SubscriptionManager subscriptionManager;
    private final NotificationService notificationService;
    private final FaultHandler faultHandler;
    private final ServerConfig serverConfig;

    public GradeServiceImpl(
            MarkStore markStore,
            RequestDeduplicationStore deduplicationStore,
            SubscriptionManager subscriptionManager,
            NotificationService notificationService,
            FaultHandler faultHandler,
            ServerConfig serverConfig) {
        this.markStore = Objects.requireNonNull(markStore, "markStore must not be null");
        this.deduplicationStore = Objects.requireNonNull(deduplicationStore, "deduplicationStore must not be null");
        this.subscriptionManager = Objects.requireNonNull(subscriptionManager, "subscriptionManager must not be null");
        this.notificationService = Objects.requireNonNull(notificationService, "notificationService must not be null");
        this.faultHandler = Objects.requireNonNull(faultHandler, "faultHandler must not be null");
        this.serverConfig = Objects.requireNonNull(serverConfig, "serverConfig must not be null");
    }

    @Override
    public SubmissionResult submitMark(String requestId, String studentId, String unitCode, int mark)
            throws RemoteException, InvalidMarkException, DuplicateRequestConflictException {
        // TODO: Validate inputs via ValidationUtils, check deduplicationStore,
        // persist via markStore.saveOrUpdate, recordProcessed, and return SubmissionResult.
        throw new UnsupportedOperationException("TODO: implement GradeServiceImpl.submitMark");
    }

    @Override
    public MarkRecord getMark(String studentId, String unitCode)
            throws RemoteException, MarkNotFoundException, InvalidMarkException {
        // TODO: Validate inputs, query markStore.findMark(new MarkKey(studentId, unitCode)),
        // and throw MarkNotFoundException if absent.
        throw new UnsupportedOperationException("TODO: implement GradeServiceImpl.getMark");
    }

    @Override
    public int publishMarks(String unitCode) throws RemoteException, InvalidMarkException {
        // TODO: Validate unitCode, call markStore.publishUnitMarks(unitCode),
        // then trigger notificationService.notifyUnitPublished(unitCode) without holding locks.
        throw new UnsupportedOperationException("TODO: implement GradeServiceImpl.publishMarks");
    }

    @Override
    public SubscriptionRecord subscribe(String studentId, String unitCode, StudentListener listener)
            throws RemoteException, InvalidSubscriptionException {
        // TODO: Validate studentId, unitCode, and non-null listener,
        // then register lease via subscriptionManager.subscribe(..., serverConfig.getSubscriptionLeaseDuration()).
        throw new UnsupportedOperationException("TODO: implement GradeServiceImpl.subscribe");
    }

    @Override
    public void unsubscribe(String studentId, String unitCode)
            throws RemoteException, InvalidSubscriptionException {
        // TODO: Validate studentId and unitCode, then call subscriptionManager.unsubscribe(studentId, unitCode).
        throw new UnsupportedOperationException("TODO: implement GradeServiceImpl.unsubscribe(studentId, unitCode)");
    }

    @Override
    public void unsubscribe(String studentId)
            throws RemoteException, InvalidSubscriptionException {
        // TODO: Validate studentId, then call subscriptionManager.unsubscribeAll(studentId).
        throw new UnsupportedOperationException("TODO: implement GradeServiceImpl.unsubscribe(studentId)");
    }
}
