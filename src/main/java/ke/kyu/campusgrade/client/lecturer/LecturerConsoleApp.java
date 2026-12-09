package ke.kyu.campusgrade.client.lecturer;

import ke.kyu.campusgrade.client.common.RetryingRemoteInvoker;
import ke.kyu.campusgrade.client.common.RmiClientConfig;
import ke.kyu.campusgrade.client.common.RmiServiceLocator;
import ke.kyu.campusgrade.common.config.CampusGradeConfig;
import ke.kyu.campusgrade.remote.api.GradeService;

/**
 * Console entry point for the Lecturer client.
 */
public class LecturerConsoleApp {

    public static void main(String[] args) {
        CampusGradeConfig config = CampusGradeConfig.load(args);
        RmiClientConfig clientConfig = new RmiClientConfig(config);
        RmiServiceLocator locator = new RmiServiceLocator(clientConfig);

        try {
            GradeService service = locator.lookupGradeService();
            LecturerClient client = new LecturerClient(service, new RetryingRemoteInvoker(clientConfig));
            // TODO: Add interactive or CLI command loop to submit marks and publish unit results.
            System.out.println("LecturerConsoleApp connected to " + clientConfig.getServiceName()
                    + ". Client ready (TODO: implement interactive menu).");
        } catch (Exception ex) {
            System.err.println("LecturerConsoleApp failed: " + ex.getMessage());
            System.exit(1);
        }
    }
}
