package ke.kyu.campusgrade.integration;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.client.common.RmiClientConfig;
import ke.kyu.campusgrade.client.common.RmiServiceLocator;
import ke.kyu.campusgrade.client.lecturer.LecturerClient;
import ke.kyu.campusgrade.client.student.StudentClient;
import ke.kyu.campusgrade.common.config.CampusGradeConfig;
import ke.kyu.campusgrade.common.exception.DuplicateRequestConflictException;
import ke.kyu.campusgrade.common.exception.InvalidMarkException;
import ke.kyu.campusgrade.common.exception.InvalidSubscriptionException;
import ke.kyu.campusgrade.common.exception.MarkNotFoundException;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.GradeService;
import ke.kyu.campusgrade.remote.api.StudentListener;
import ke.kyu.campusgrade.server.bootstrap.ServerBootstrap;
import ke.kyu.campusgrade.server.config.ServerConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.ServerSocket;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end RMI integration tests against a live RMI Registry and ServerBootstrap.
 */
class EndToEndRmiIntegrationTest {

    private Registry registry;
    private ServerBootstrap serverBootstrap;
    private RmiClientConfig clientConfig;

    @BeforeEach
    void setUp() throws Exception {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        }
        registry = LocateRegistry.createRegistry(port);

        CampusGradeConfig config = CampusGradeConfig.load(new String[]{
                "--registryHost=localhost",
                "--registryPort=" + port,
                "--serviceName=KYUCampusGradeTest",
                "--retryCount=3",
                "--retryDelayMillis=20",
                "--clientTimeoutMillis=3000"
        });
        clientConfig = new RmiClientConfig(config);
        serverBootstrap = new ServerBootstrap(new ServerConfig(config));
        serverBootstrap.start();
    }

    @AfterEach
    void tearDown() {
        if (serverBootstrap != null) {
            serverBootstrap.stop();
        }
        if (registry != null) {
            try {
                UnicastRemoteObject.unexportObject(registry, true);
            } catch (Exception ignored) {
                // Best-effort registry cleanup.
            }
        }
    }

    @Test
    void lecturerPublishTriggersStudentCallbackAcrossRmi() throws Exception {
        RmiServiceLocator locator = new RmiServiceLocator(clientConfig);
        GradeService service = locator.lookupGradeService();

        CountDownLatch callbackReceived = new CountDownLatch(1);
        try (RetryingRemoteInvoker studentInvoker = new RetryingRemoteInvoker(clientConfig);
             RetryingRemoteInvoker lecturerInvoker = new RetryingRemoteInvoker(clientConfig)) {
            StudentClient studentClient = new StudentClient(
                    "STU-001", service, studentInvoker, unit -> callbackReceived.countDown());
            LecturerClient lecturerClient = new LecturerClient(service, lecturerInvoker);

            try {
                studentClient.subscribe("SPC2401");
                lecturerClient.submitMark("STU-001", "SPC2401", 88);
                int published = lecturerClient.publishMarks("SPC2401");
                assertEquals(1, published);

                assertTrue(callbackReceived.await(5, TimeUnit.SECONDS),
                        "Expected StudentListener.markPublished callback over RMI");
                assertEquals(1, studentClient.getNotifiedUnits().size());
                assertEquals("SPC2401", studentClient.getNotifiedUnits().get(0));

                MarkRecord record = studentClient.getMark("SPC2401");
                assertEquals(88, record.getMark());
                assertTrue(record.isPublished());
            } finally {
                studentClient.shutdown();
            }
        }
    }

    @Test
    void retriedSubmissionAppliesOnceAcrossRmi() throws Exception {
        RmiServiceLocator locator = new RmiServiceLocator(clientConfig);
        GradeService realStub = locator.lookupGradeService();
        AtomicInteger attempts = new AtomicInteger();

        // Simulate a lost reply on the first attempt after the server executes submitMark.
        GradeService flakyStub = new GradeService() {
            @Override
            public SubmissionResult submitMark(String requestId, String studentId, String unitCode, int mark)
                    throws RemoteException, InvalidMarkException, DuplicateRequestConflictException {
                SubmissionResult result = realStub.submitMark(requestId, studentId, unitCode, mark);
                if (attempts.incrementAndGet() == 1) {
                    throw new RemoteException("Simulated lost reply");
                }
                return result;
            }

            @Override
            public MarkRecord getMark(String studentId, String unitCode)
                    throws RemoteException, MarkNotFoundException, InvalidMarkException {
                return realStub.getMark(studentId, unitCode);
            }

            @Override
            public int publishMarks(String unitCode) throws RemoteException, InvalidMarkException {
                return realStub.publishMarks(unitCode);
            }

            @Override
            public SubscriptionRecord subscribe(String studentId, String unitCode, StudentListener listener)
                    throws RemoteException, InvalidSubscriptionException {
                return realStub.subscribe(studentId, unitCode, listener);
            }

            @Override
            public void unsubscribe(String studentId, String unitCode)
                    throws RemoteException, InvalidSubscriptionException {
                realStub.unsubscribe(studentId, unitCode);
            }

            @Override
            public void unsubscribe(String studentId) throws RemoteException, InvalidSubscriptionException {
                realStub.unsubscribe(studentId);
            }
        };

        try (RetryingRemoteInvoker lecturerInvoker = new RetryingRemoteInvoker(clientConfig)) {
            LecturerClient lecturerClient = new LecturerClient(flakyStub, lecturerInvoker);
            SubmissionResult result = lecturerClient.submitMark("STU-002", "SPC2401", 91);

            assertEquals(2, attempts.get());
            assertEquals(91, result.getMark());
            assertTrue(result.isDuplicate(), "Retry must return deduplicated result from server");
        }
    }
}
