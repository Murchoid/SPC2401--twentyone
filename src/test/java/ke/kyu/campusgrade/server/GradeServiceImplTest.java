package ke.kyu.campusgrade.server;

import ke.kyu.campusgrade.common.config.CampusGradeConfig;
import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.exception.InvalidMarkException;
import ke.kyu.campusgrade.common.exception.InvalidSubscriptionException;
import ke.kyu.campusgrade.common.exception.MarkNotFoundException;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.common.model.ProcessedRequest;
import ke.kyu.campusgrade.common.model.SubmissionRequest;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.StudentListener;
import ke.kyu.campusgrade.server.config.ServerConfig;
import ke.kyu.campusgrade.server.fault.FaultHandler;
import ke.kyu.campusgrade.server.logging.FailureLogger;
import ke.kyu.campusgrade.server.notification.NotificationService;
import ke.kyu.campusgrade.server.service.GradeServiceImpl;
import ke.kyu.campusgrade.server.store.InMemoryMarkStore;
import ke.kyu.campusgrade.server.store.RequestDeduplicationStore;
import ke.kyu.campusgrade.server.subscription.SubscriptionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for GradeServiceImpl coordination logic.
 */
class GradeServiceImplTest {

    private InMemoryMarkStore markStore;
    private StubDeduplicationStore deduplicationStore;
    private StubSubscriptionManager subscriptionManager;
    private RecordingNotificationService notificationService;
    private GradeServiceImpl service;

    @BeforeEach
    void setUp() {
        markStore = new InMemoryMarkStore();
        deduplicationStore = new StubDeduplicationStore();
        subscriptionManager = new StubSubscriptionManager();
        notificationService = new RecordingNotificationService();
        Logger silentLogger = Logger.getLogger("GradeServiceImplTest");
        silentLogger.setUseParentHandlers(false);
        FaultHandler faultHandler = new FaultHandler(new FailureLogger(silentLogger));
        ServerConfig serverConfig = new ServerConfig(CampusGradeConfig.load(new String[0]));

        service = new GradeServiceImpl(
                markStore,
                deduplicationStore,
                subscriptionManager,
                notificationService,
                faultHandler,
                serverConfig);
    }

    @Test
    void submitsValidMark() throws Exception {
        SubmissionResult result = service.submitMark("req-1", "STU-001", "SPC2401", 85);

        assertEquals("req-1", result.getRequestId());
        assertEquals("STU-001", result.getStudentId());
        assertEquals("SPC2401", result.getUnitCode());
        assertEquals(85, result.getMark());
        assertFalse(result.isDuplicate());

        MarkRecord fetched = service.getMark("STU-001", "SPC2401");
        assertEquals(85, fetched.getMark());
    }

    @Test
    void rejectsInvalidMark() {
        assertThrows(InvalidMarkException.class,
                () -> service.submitMark("req-2", "STU-001", "SPC2401", -1));
        assertThrows(InvalidMarkException.class,
                () -> service.submitMark("req-3", "STU-001", "SPC2401", 101));
        assertThrows(InvalidMarkException.class,
                () -> service.submitMark("  ", "STU-001", "SPC2401", 50));
    }

    @Test
    void throwsMarkNotFoundForUnknownStudentOrUnit() {
        assertThrows(MarkNotFoundException.class,
                () -> service.getMark("STU-999", "SPC2401"));
    }

    @Test
    void deduplicatesRetriedSubmissionAndRejectsConflict() throws Exception {
        SubmissionResult first = service.submitMark("req-10", "STU-001", "SPC2401", 78);
        assertFalse(first.isDuplicate());

        SubmissionResult retry = service.submitMark("req-10", "STU-001", "SPC2401", 78);
        assertTrue(retry.isDuplicate());
        assertEquals(78, retry.getMark());

        assertThrows(DuplicateRequestConflictException.class,
                () -> service.submitMark("req-10", "STU-001", "SPC2401", 99));
        assertEquals(78, service.getMark("STU-001", "SPC2401").getMark());
    }

    @Test
    void publishMarksUpdatesRecordsAndTriggersNotification() throws Exception {
        service.submitMark("req-20", "STU-001", "SPC2401", 81);
        service.submitMark("req-21", "STU-002", "SPC2401", 74);

        int published = service.publishMarks("SPC2401");
        assertEquals(2, published);
        assertTrue(service.getMark("STU-001", "SPC2401").isPublished());
        assertEquals(List.of("SPC2401"), notificationService.notifiedUnits);
    }

    @Test
    void subscribeAndUnsubscribeValidateAndDelegate() throws Exception {
        assertThrows(InvalidSubscriptionException.class,
                () -> service.subscribe("STU-001", "SPC2401", null));

        StudentListener dummyListener = unitCode -> { };
        SubscriptionRecord record = service.subscribe("STU-001", "SPC2401", dummyListener);
        assertEquals("STU-001", record.getStudentId());
        assertEquals("SPC2401", record.getUnitCode());
        assertEquals(1, subscriptionManager.subscribeCalls);

        service.unsubscribe("STU-001", "SPC2401");
        assertEquals(1, subscriptionManager.unsubscribeCalls);

        service.unsubscribe("STU-001");
        assertEquals(1, subscriptionManager.unsubscribeAllCalls);
    }

    private static final class StubDeduplicationStore implements RequestDeduplicationStore {
        private final Map<String, ProcessedRequest> seen = new ConcurrentHashMap<>();

        @Override
        public Optional<SubmissionResult> checkDuplicate(SubmissionRequest request)
                throws DuplicateRequestConflictException {
            ProcessedRequest existing = seen.get(request.getRequestId());
            if (existing == null) {
                return Optional.empty();
            }
            if (!existing.getOriginalRequest().hasSamePayload(request)) {
                throw new DuplicateRequestConflictException("Conflicting payload for " + request.getRequestId());
            }
            return Optional.of(existing.getResult());
        }

        @Override
        public ProcessedRequest recordProcessed(SubmissionRequest request, SubmissionResult result) {
            ProcessedRequest processed = new ProcessedRequest(
                    request.getRequestId(), request, result, Instant.now());
            seen.put(request.getRequestId(), processed);
            return processed;
        }
    }

    private static final class StubSubscriptionManager implements SubscriptionManager {
        int subscribeCalls = 0;
        int unsubscribeCalls = 0;
        int unsubscribeAllCalls = 0;

        @Override
        public SubscriptionRecord subscribe(
                String studentId, String unitCode, StudentListener listener, Duration leaseDuration) {
            subscribeCalls++;
            return new SubscriptionRecord(studentId, unitCode, listener, Instant.now().plus(leaseDuration));
        }

        @Override
        public void unsubscribe(String studentId, String unitCode) {
            unsubscribeCalls++;
        }

        @Override
        public void unsubscribeAll(String studentId) {
            unsubscribeAllCalls++;
        }

        @Override
        public List<SubscriptionRecord> getActiveSubscribersSnapshot(String unitCode) {
            return List.of();
        }

        @Override
        public int purgeExpired() {
            return 0;
        }

        @Override
        public void removeUnreachable(String studentId, String unitCode, StudentListener listener) {
        }
    }

    private static final class RecordingNotificationService implements NotificationService {
        final List<String> notifiedUnits = new ArrayList<>();

        @Override
        public void notifyUnitPublished(String unitCode) {
            notifiedUnits.add(unitCode);
        }

        @Override
        public void shutdown() {
        }
    }
}
