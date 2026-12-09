package ke.kyu.campusgrade.client.student;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.client.common.RmiClientConfig;
import ke.kyu.campusgrade.client.common.RmiServiceLocator;
import ke.kyu.campusgrade.common.config.CampusGradeConfig;
import ke.kyu.campusgrade.remote.api.GradeService;

/**
 * Console entry point for the Student client.
 */
public class StudentConsoleApp {

    public static void main(String[] args) {
        CampusGradeConfig config = CampusGradeConfig.load(args);
        RmiClientConfig clientConfig = new RmiClientConfig(config);
        RmiServiceLocator locator = new RmiServiceLocator(clientConfig);

        StudentClient client = null;
        try {
            GradeService service = locator.lookupGradeService();
            String studentId = System.getProperty("campusgrade.studentId", "STU-001");
            client = new StudentClient(studentId, service, new RetryingRemoteInvoker(clientConfig));
            Runtime.getRuntime().addShutdownHook(new Thread(client::shutdown, "kyu-student-shutdown"));
            // TODO: Add interactive or CLI command loop to subscribe, wait for callbacks, get marks, and unsubscribe.
            System.out.println("StudentConsoleApp connected to " + clientConfig.getServiceName()
                    + " for student=" + studentId + " (TODO: implement interactive menu).");
        } catch (Exception ex) {
            System.err.println("StudentConsoleApp failed: " + ex.getMessage());
            if (client != null) {
                client.shutdown();
            }
            System.exit(1);
        }
    }
}
