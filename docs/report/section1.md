# Section 1: Remote Invocation

Note on the interface: our `GradeService.submitMark` takes a leading `requestId` (`submitMark(requestId, studentId, unitCode, mark)`), and `subscribe`/`unsubscribe` take a `unitCode`. This makes retries safe and lets publication be per unit.

## 1.1 Trace a call

Call: `submitMark("KYU001", "SPC2401", 78)`. `LecturerClient` adds a generated `requestId` (call it `R1`).

| Step | Component | What it does here | Message held |
|---|---|---|---|
| 1 | Lecturer client code | `LecturerClient.submitMark` creates `R1 = UUID`, then calls `RetryingRemoteInvoker.invoke("submitMark", ...)`, which calls the stub like a normal method | Java arguments: `R1`, `"KYU001"`, `"SPC2401"`, `78` |
| 2 | Client stub (proxy) | The proxy for `GradeService` (obtained from the registry lookup) marshals the method and its four arguments into a byte stream | Serialised request: object ID, method, `R1`, `"KYU001"`, `"SPC2401"`, `78` |
| 3 | Communication module | The client-side RMI transport sends the bytes over a TCP connection to the server host and port, then waits for the reply (5 s timeout by default) | The request bytes in TCP segments |
| 4 | Server dispatcher (skeleton) | The server's RMI runtime (no generated skeleton in modern RMI) receives the request on a handler thread, finds the exported object by its ID, unmarshals the arguments and calls `GradeServiceImpl.submitMark` | The request as Java arguments again |
| 5 | GradeService implementation | `GradeServiceImpl` validates the input, calls `checkDuplicate`, `saveOrUpdate` and `recordProcessed`, then builds `SubmissionResult(duplicate=false, "Mark saved")` | Stored mark `KYU001/SPC2401 = 78`; the `SubmissionResult` object |
| 6 | Reply path | The result is marshalled and sent back on the same TCP connection. The client transport receives it and the stub unmarshals it and returns it to `LecturerClient`. A checked exception would come back the same way | Serialised `SubmissionResult(R1, KYU001, SPC2401, 78, duplicate=false, "Mark saved", processedAt)` |

```mermaid
sequenceDiagram
    participant C as LecturerClient
    participant S as Stub (proxy)
    participant T as RMI transport (TCP)
    participant D as Server RMI runtime
    participant G as GradeServiceImpl
    C->>S: submitMark(R1, KYU001, SPC2401, 78)
    S->>T: marshalled request
    T->>D: request over TCP
    D->>G: submitMark(R1, KYU001, SPC2401, 78)
    G-->>D: SubmissionResult
    D-->>T: marshalled reply
    T-->>S: reply over TCP
    S-->>C: SubmissionResult
```

## 1.2 Choose semantics

| Method | Semantics | Justification | Server must remember |
|---|---|---|---|
| `submitMark` | At-most-once | Setting a mark to the same value twice is idempotent, but a delayed duplicate could overwrite a newer mark entered by another lecturer. So we filter duplicates with a request ID instead of relying on idempotence. | `requestId` -> original request and result (`ProcessedRequest`), to return the cached result and to reject the same ID with a different payload |
| `getMark` | At-least-once | A read does not change state, so repeating it is harmless. A retry may return a newer value if the mark changed in between, which is still correct. | Nothing |
| `publishMarks` | At-least-once | Marking a unit as published sets a flag, so repeating it leaves the same state. The only effect of a retry is that students may be notified twice, which is harmless. | Nothing (the `published` flag is part of the stored mark) |

## 1.3 Parameters

| Call and parameter | By value / reference | What travels |
|---|---|---|
| `submitMark`: `studentId` (`String`) | By value (serialised) | A copy of the string `"KYU001"` inside the marshalled request. The server changes its own copy only. |
| `publishMarks`: `unitCode` (`String`) | By value (serialised) | A copy of the string `"SPC2401"` |
| `subscribe`: `listener` (`StudentListener`) | By remote reference | The stub for the student's exported `StudentListenerImpl`: the student's host, port and object ID, not the object itself. The server calls `markPublished` back through it. |

If the student's client crashes, the next `markPublished` callback fails with a `RemoteException` (connection refused or no such object). `AsyncNotificationService` catches it, writes a timestamped failure log and calls `removeUnreachable`, and the other students are still notified. If no publication happens first, the lease (default 5 minutes) expires and the subscription is purged.

## 1.4 Failures

`submitMark` throws `RemoteException` for three different causes:

| # | Cause | Mark stored? | Client action |
|---|---|---|---|
| 1 | Server is down or unreachable, so the request never arrives (`ConnectException`) | No | Wait `retryDelayMillis` and retry with the **same** `requestId`. If retries run out, report "server unavailable" and keep `R1` for a later attempt. |
| 2 | Server stores the mark but the reply is lost (timeout or connection reset) | Yes | Retry with the **same** `requestId`. The server returns the cached result with `duplicate=true` and does not apply the mark again. |
| 3 | Network drops or the server crashes in the middle of the call | Unknown | Treat the outcome as uncertain and retry with the same `requestId`. If the server restarted, its in-memory request IDs are gone, so confirm the result with `getMark`. |
