package ke.kyu.campusgrade.client.lecturer;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.client.common.RmiClientConfig;
import ke.kyu.campusgrade.client.common.RmiServiceLocator;
import ke.kyu.campusgrade.common.config.CampusGradeConfig;
import ke.kyu.campusgrade.common.model.SubmissionResult;
import ke.kyu.campusgrade.remote.api.GradeService;

import java.util.Scanner;

/**
 * Console entry point for the Lecturer client.
 */
public class LecturerConsoleApp {

    public static void main(String[] args) {
        CampusGradeConfig config = CampusGradeConfig.load(args);
        RmiClientConfig clientConfig = new RmiClientConfig(config);
        RmiServiceLocator locator = new RmiServiceLocator(clientConfig);

        try (RetryingRemoteInvoker invoker = new RetryingRemoteInvoker(clientConfig);
             Scanner scanner = new Scanner(System.in)) {
            GradeService service = locator.lookupGradeService();
            LecturerClient client = new LecturerClient(service, invoker);
            System.out.println("LecturerConsoleApp connected to " + clientConfig.getServiceName() + ".");
            System.out.println("Commands: submit <studentId> <unitCode> <mark> | publish <unitCode> | exit");

            while (scanner.hasNextLine()) {
                System.out.print("lecturer> ");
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
                    if ("submit".equals(cmd) && parts.length == 4) {
                        int mark = Integer.parseInt(parts[3]);
                        SubmissionResult result = client.submitMark(parts[1], parts[2], mark);
                        System.out.println("Result: " + result.getMessage()
                                + " (duplicate=" + result.isDuplicate() + ", requestId=" + result.getRequestId() + ")");
                    } else if ("publish".equals(cmd) && parts.length == 2) {
                        int count = client.publishMarks(parts[1]);
                        System.out.println("Published " + count + " mark(s) for unit " + parts[1]);
                    } else {
                        System.out.println("Usage: submit <studentId> <unitCode> <mark> | publish <unitCode> | exit");
                    }
                } catch (Exception ex) {
                    System.err.println("Command failed: " + ex.getMessage());
                }
            }
        } catch (Exception ex) {
            System.err.println("LecturerConsoleApp failed: " + ex.getMessage());
            System.exit(1);
        }
    }
}
