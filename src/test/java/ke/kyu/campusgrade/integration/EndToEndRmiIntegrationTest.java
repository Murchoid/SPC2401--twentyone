package ke.kyu.campusgrade.integration;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Integration test structure for multi-process RMI verification:
 * RMI Registry + GradeService server + separate Lecturer and Student client processes.
 */
class EndToEndRmiIntegrationTest {

    @Test
    @Disabled("TODO: start Registry, ServerBootstrap, StudentClient, and LecturerClient in separate processes and assert callback delivery")
    void lecturerPublishTriggersStudentCallbackAcrossProcesses() {
    }

    @Test
    @Disabled("TODO: simulate transient RemoteException during submitMark and verify idempotent retry")
    void retriedSubmissionAppliesOnceAcrossRmi() {
    }
}
