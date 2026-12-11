# Test Plan

> **Note:** All test cases below are placeholders for Section 7 verification. Actual results and Pass/Fail statuses must be recorded only after executing the implemented system.

| ID | Function | Input | Expected Result | Actual Result | Pass/Fail |
|---|---|---|---|---|---|
| TC-01 | `submitMark` (valid) | `req-1`, `STU-001`, `SPC2401`, `82` | Mark saved; `SubmissionResult(duplicate=false)` | _Pending_ | _Pending_ |
| TC-02 | `submitMark` (invalid low) | `req-2`, `STU-001`, `SPC2401`, `-5` | `InvalidMarkException` thrown; not stored | _Pending_ | _Pending_ |
| TC-03 | `submitMark` (invalid high) | `req-3`, `STU-001`, `SPC2401`, `105` | `InvalidMarkException` thrown; not stored | _Pending_ | _Pending_ |
| TC-04 | `submitMark` (update existing) | `req-4`, `STU-001`, `SPC2401`, `90` | Existing mark updated atomically to `90` | _Pending_ | _Pending_ |
| TC-05 | `getMark` (existing) | `STU-001`, `SPC2401` | Returns `MarkRecord` with mark `90` | _Pending_ | _Pending_ |
| TC-06 | `getMark` (unknown/missing) | `STU-999`, `SPC2401` | `MarkNotFoundException` thrown | _Pending_ | _Pending_ |
| TC-07 | `submitMark` (duplicate retry) | `req-1`, `STU-001`, `SPC2401`, `82` (repeated) | Returns cached `SubmissionResult(duplicate=true)`; applied once | _Pending_ | _Pending_ |
| TC-08 | `submitMark` (conflicting reuse) | `req-1`, `STU-001`, `SPC2401`, `55` | `DuplicateRequestConflictException` thrown | _Pending_ | _Pending_ |
| TC-09 | `subscribe` & `publishMarks` | Student subscribes to `SPC2401`; Lecturer publishes `SPC2401` | Student `StudentListener.markPublished("SPC2401")` invoked asynchronously | _Pending_ | _Pending_ |
| TC-10 | `subscribe` (lease expiry) | Short lease (e.g., 100ms), wait 200ms, publish `SPC2401` | Expired subscription skipped and purged | _Pending_ | _Pending_ |
| TC-11 | `publishMarks` (unreachable listener) | Student A crashes/unexports; Student B active; publish `SPC2401` | Student A callback fails & removed; failure logged with timestamp; Student B notified | _Pending_ | _Pending_ |
| TC-12 | `unsubscribe` | Student unsubscribes from `SPC2401`; publish `SPC2401` | Student no longer receives callback for `SPC2401` | _Pending_ | _Pending_ |
| TC-13 | Concurrent submissions | 20 concurrent threads submitting marks for multiple students/units | No `ConcurrentModificationException`, lost updates, or deadlocks | _Pending_ | _Pending_ |
| TC-14 | Client retry on `RemoteException` | Simulated transient `RemoteException` then recovery | `RetryingRemoteInvoker` retries with same `requestId` and succeeds | _Pending_ | _Pending_ |
| TC-15 | Multi-process integration | Separate Registry, Server, Student, Lecturer JVMs | End-to-end mark submission, publication, and callback verified across processes | _Pending_ | _Pending_ |
