# Testing Guide (`tests/`)

Automated Java unit and integration tests live in `src/test/java/ke/kyu/campusgrade/`:
- `common/ValidationUtilsTest.java`
- `server/MarkStoreTest.java`
- `server/RequestDeduplicationStoreTest.java`
- `server/SubscriptionManagerTest.java`
- `server/NotificationServiceTest.java`
- `server/GradeServiceImplTest.java`
- `integration/EndToEndRmiIntegrationTest.java`

## Multi-Process Integration Test Requirement

The assignment requires an integration test involving **separate processes**:
1. RMI Registry (`rmiregistry`)
2. `ServerBootstrap` (`GradeService` server)
3. `StudentConsoleApp` (subscribing and receiving `StudentListener.markPublished`)
4. `LecturerConsoleApp` (submitting and publishing marks)

Once the `TODO` implementations are complete, capture terminal output, timestamped failure logs, and callback delivery evidence under `evidence/logs/` and `evidence/screenshots/`, and record actual results in `docs/TEST_PLAN.md`.
