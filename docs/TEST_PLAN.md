# Test Plan

Executed via `./mvnw clean test` (JUnit 5, 31 tests run, 0 failures, 0 errors, 0 skipped).

| ID | Function | Input | Expected Result | Actual Result | Pass/Fail |
|---|---|---|---|---|---|
| TC-01 | `submitMark` (valid) | `req-1`, `STU-001`, `SPC2401`, `82` | Mark saved; `SubmissionResult(duplicate=false)` | Mark saved; `SubmissionResult(duplicate=false)` (`GradeServiceImplTest`) | Pass |
| TC-02 | `submitMark` (invalid low) | `req-2`, `STU-001`, `SPC2401`, `-5` | `InvalidMarkException` thrown; not stored | `InvalidMarkException` thrown; not stored (`GradeServiceImplTest`) | Pass |
| TC-03 | `submitMark` (invalid high) | `req-3`, `STU-001`, `SPC2401`, `105` | `InvalidMarkException` thrown; not stored | `InvalidMarkException` thrown; not stored (`GradeServiceImplTest`) | Pass |
| TC-04 | `submitMark` (update existing) | `req-4`, `STU-001`, `SPC2401`, `90` | Existing mark updated atomically to `90` | Updated atomically under write lock (`MarkStoreTest`) | Pass |
| TC-05 | `getMark` (existing) | `STU-001`, `SPC2401` | Returns `MarkRecord` with mark `90` | Returned `MarkRecord` with expected mark (`GradeServiceImplTest`) | Pass |
| TC-06 | `getMark` (unknown/missing) | `STU-999`, `SPC2401` | `MarkNotFoundException` thrown | `MarkNotFoundException` thrown (`GradeServiceImplTest`) | Pass |
| TC-07 | `submitMark` (duplicate retry) | `req-1`, `STU-001`, `SPC2401`, `82` (repeated) | Returns cached `SubmissionResult(duplicate=true)`; applied once | Returned cached result; applied once (`RequestDeduplicationStoreTest`) | Pass |
| TC-08 | `submitMark` (conflicting reuse) | `req-1`, `STU-001`, `SPC2401`, `55` | `DuplicateRequestConflictException` thrown | `DuplicateRequestConflictException` thrown (`RequestDeduplicationStoreTest`) | Pass |
| TC-09 | `subscribe` & `publishMarks` | Student subscribes to `SPC2401`; Lecturer publishes `SPC2401` | Student `StudentListener.markPublished("SPC2401")` invoked asynchronously | Callback invoked asynchronously (`NotificationServiceTest`, `EndToEndRmiIntegrationTest`) | Pass |
| TC-10 | `subscribe` (lease expiry) | Short lease, advance clock past expiry, publish `SPC2401` | Expired subscription skipped and purged | Expired lease excluded from snapshot and purged (`SubscriptionManagerTest`) | Pass |
| TC-11 | `publishMarks` (unreachable listener) | Student A throws `RemoteException`; Student B active; publish `SPC2401` | Student A callback fails & removed; failure logged with timestamp; Student B notified | Failed listener removed and logged; others notified (`NotificationServiceTest`) | Pass |
| TC-12 | `unsubscribe` | Student unsubscribes from `SPC2401`; publish `SPC2401` | Student no longer receives callback for `SPC2401` | Subscription removed from active snapshot (`SubscriptionManagerTest`) | Pass |
| TC-13 | Concurrent submissions | 20 concurrent threads submitting marks for multiple students/units | No `ConcurrentModificationException`, lost updates, or deadlocks | All concurrent operations completed without data loss (`MarkStoreTest`) | Pass |
| TC-14 | Client retry on `RemoteException` | Simulated transient `RemoteException` then recovery | `RetryingRemoteInvoker` retries with same `requestId` and succeeds | Retried with same `requestId` and succeeded (`RetryingRemoteInvokerTest`) | Pass |
| TC-15 | End-to-end RMI integration | Live RMI Registry, `ServerBootstrap`, `StudentClient`, `LecturerClient` | End-to-end mark submission, publication, and callback verified over RMI | Verified over live RMI TCP sockets (`EndToEndRmiIntegrationTest`) | Pass |
