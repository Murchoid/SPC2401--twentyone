package ke.kyu.campusgrade.server.service;

import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.exception.InvalidMarkException;
import ke.kyu.campusgrade.common.exception.InvalidSubscriptionException;
import ke.kyu.campusgrade.common.exception.MarkNotFoundException;
import ke.kyu.campusgrade.common.model.MarkKey;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.common.model.SubmissionRequest;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.common.protocol.ValidationUtils;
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
import java.util.Optional;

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
        String reqId = ValidationUtils.requireNonBlank(requestId, "requestId");
        String stuId = ValidationUtils.requireNonBlank(studentId, "studentId");
        String unit = ValidationUtils.requireNonBlank(unitCode, "unitCode");
        ValidationUtils.validateMark(mark);

        SubmissionRequest request = new SubmissionRequest(reqId, stuId, unit, mark);
        try {
            Optional<SubmissionResult> duplicate = deduplicationStore.checkDuplicate(request);
            if (duplicate.isPresent()) {
                SubmissionResult orig = duplicate.get();
                return new SubmissionResult(
                        orig.getRequestId(),
                        orig.getStudentId(),
                        orig.getUnitCode(),
                        orig.getMark(),
                        true,
                        "Duplicate request ignored; returning original result",
                        orig.getProcessedAt());
            }

            MarkRecord saved = markStore.saveOrUpdate(stuId, unit, mark);
            SubmissionResult result = new SubmissionResult(
                    reqId,
                    saved.getStudentId(),
                    saved.getUnitCode(),
                    saved.getMark(),
                    false,
                    "Mark saved",
                    saved.getUpdatedAt());
            deduplicationStore.recordProcessed(request, result);
            return result;
        } catch (DuplicateRequestConflictException ex) {
            faultHandler.recordFailure("GradeServiceImpl", "submitMark", reqId, ex);
            throw ex;
        } catch (RuntimeException ex) {
            faultHandler.recordFailure("GradeServiceImpl", "submitMark", reqId, ex);
            throw ex;
        }
    }

    @Override
    public MarkRecord getMark(String studentId, String unitCode)
            throws RemoteException, MarkNotFoundException, InvalidMarkException {
        String stuId = ValidationUtils.requireNonBlank(studentId, "studentId");
        String unit = ValidationUtils.requireNonBlank(unitCode, "unitCode");

        try {
            return markStore.findMark(new MarkKey(stuId, unit))
                    .orElseThrow(() -> new MarkNotFoundException(
                            "No mark found for student=" + stuId + ", unit=" + unit));
        } catch (RuntimeException ex) {
            faultHandler.recordFailure("GradeServiceImpl", "getMark", null, ex);
            throw ex;
        }
    }

    @Override
    public int publishMarks(String unitCode) throws RemoteException, InvalidMarkException {
        String unit = ValidationUtils.requireNonBlank(unitCode, "unitCode");
        try {
            int publishedCount = markStore.publishUnitMarks(unit);
            notificationService.notifyUnitPublished(unit);
            return publishedCount;
        } catch (RuntimeException ex) {
            faultHandler.recordFailure("GradeServiceImpl", "publishMarks", null, ex);
            throw ex;
        }
    }

    @Override
    public SubscriptionRecord subscribe(String studentId, String unitCode, StudentListener listener)
            throws RemoteException, InvalidSubscriptionException {
        String stuId = ValidationUtils.requireSubscriptionField(studentId, "studentId");
        String unit = ValidationUtils.requireSubscriptionField(unitCode, "unitCode");
        if (listener == null) {
            throw new InvalidSubscriptionException("listener must not be null");
        }
        try {
            return subscriptionManager.subscribe(stuId, unit, listener, serverConfig.getSubscriptionLeaseDuration());
        } catch (RuntimeException ex) {
            faultHandler.recordFailure("GradeServiceImpl", "subscribe", null, ex);
            throw ex;
        }
    }

    @Override
    public void unsubscribe(String studentId, String unitCode)
            throws RemoteException, InvalidSubscriptionException {
        String stuId = ValidationUtils.requireSubscriptionField(studentId, "studentId");
        String unit = ValidationUtils.requireSubscriptionField(unitCode, "unitCode");
        try {
            subscriptionManager.unsubscribe(stuId, unit);
        } catch (RuntimeException ex) {
            faultHandler.recordFailure("GradeServiceImpl", "unsubscribe", null, ex);
            throw ex;
        }
    }

    @Override
    public void unsubscribe(String studentId)
            throws RemoteException, InvalidSubscriptionException {
        String stuId = ValidationUtils.requireSubscriptionField(studentId, "studentId");
        try {
            subscriptionManager.unsubscribeAll(stuId);
        } catch (RuntimeException ex) {
            faultHandler.recordFailure("GradeServiceImpl", "unsubscribeAll", null, ex);
            throw ex;
        }
    }
}
