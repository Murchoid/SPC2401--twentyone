package ke.kyu.campusgrade.server;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for InMemoryRequestDeduplicationStore.
 */
class RequestDeduplicationStoreTest {

    @Test
    @Disabled("TODO: implement RequestDeduplicationStore and test same-requestId same-payload retry")
    void returnsCachedResultForDuplicateRequestIdWithSamePayload() {
    }

    @Test
    @Disabled("TODO: implement RequestDeduplicationStore and test conflicting payload rejection")
    void rejectsDuplicateRequestIdWithConflictingPayload() {
    }
}
