package ke.kyu.campusgrade.client.student;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.client.common.RmiClientConfig;
import ke.kyu.campusgrade.client.common.RmiServiceLocator;
import ke.kyu.campusgrade.common.config.CampusGradeConfig;
import ke.kyu.campusgrade.common.model.MarkRecord;
import ke.kyu.campusgrade.common.model.SubscriptionRecord;
import ke.kyu.campusgrade.remote.api.GradeService;

import java.util.Scanner;

/**
 * Console entry point for the Student client.
 */
public class StudentConsoleApp {

    public static void main(String[] args) {
        CampusGradeConfig config = CampusGradeConfig.load(args);
        RmiClientConfig clientConfig = new RmiClientConfig(config);
        RmiServiceLocator locator = new RmiServiceLocator(clientConfig);

        StudentClient client = null;
        try (RetryingRemoteInvoker invoker = new RetryingRemoteInvoker(clientConfig);
             Scanner scanner = new Scanner(System.in)) {
            GradeService service = locator.lookupGradeService();
            String studentId = System.getProperty("campusgrade.studentId", "STU-001");
            client = new StudentClient(studentId, service, invoker);
            Runtime.getRuntime().addShutdownHook(new Thread(client::shutdown, "kyu-student-shutdown"));
            System.out.println("StudentConsoleApp connected to " + clientConfig.getServiceName()
                    + " for student=" + studentId + ".");
            System.out.println("Commands: subscribe <unitCode> | unsubscribe <unitCode> | get <unitCode> | exit");

            while (scanner.hasNextLine()) {
                System.out.print("student> ");
                String line = scanner.nextLine().trim();
                if (line.isEmpty()) {
                    continue;
                }
                String[] parts = line.split("\\s+");
                String cmd = parts[0].toLowerCase();
                if ("exit".equals(cmd) || "quit".equals(cmd)) {
                    break;
                }
                try {
                    if ("subscribe".equals(cmd) && parts.length == 2) {
                        SubscriptionRecord sub = client.subscribe(parts[1]);
                        System.out.println("Subscribed to " + sub.getUnitCode() + " until " + sub.getExpiresAt());
                    } else if ("unsubscribe".equals(cmd) && parts.length == 2) {
                        client.unsubscribe(parts[1]);
                        System.out.println("Unsubscribed from " + parts[1]);
                    } else if ("get".equals(cmd) && parts.length == 2) {
                        MarkRecord record = client.getMark(parts[1]);
                        System.out.println("Mark: " + record.getMark() + " (published=" + record.isPublished() + ")");
                    } else {
                        System.out.println("Usage: subscribe <unitCode> | unsubscribe <unitCode> | get <unitCode> | exit");
                    }
                } catch (Exception ex) {
                    System.err.println("Command failed: " + ex.getMessage());
                }
            }
            client.shutdown();
        } catch (Exception ex) {
            System.err.println("StudentConsoleApp failed: " + ex.getMessage());
            if (client != null) {
                client.shutdown();
            }
            System.exit(1);
        }
    }
}
