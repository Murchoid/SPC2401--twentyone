# Sequence Diagrams

## 1. Lecturer Submitting a Mark

```mermaid
sequenceDiagram
    participant LC as LecturerClient
    participant INV as RetryingRemoteInvoker
    participant GS as GradeServiceImpl
    participant DEDUP as RequestDeduplicationStore
    participant MS as MarkStore

    LC->>LC: Generate stable requestId (UUID)
    LC->>INV: invoke("submitMark", call)
    INV->>GS: submitMark(requestId, studentId, unitCode, mark)
    GS->>GS: ValidationUtils.validateMark(mark)
    GS->>DEDUP: checkDuplicate(request)
    DEDUP-->>GS: Optional.empty()
    GS->>MS: saveOrUpdate(studentId, unitCode, mark)
    MS-->>GS: MarkRecord
    GS->>DEDUP: recordProcessed(request, result)
    GS-->>INV: SubmissionResult(duplicate=false)
    INV-->>LC: SubmissionResult
```

## 2. Student Retrieving a Mark

```mermaid
sequenceDiagram
    participant SC as StudentClient
    participant INV as RetryingRemoteInvoker
    participant GS as GradeServiceImpl
    participant MS as MarkStore

    SC->>INV: invoke("getMark", call)
    INV->>GS: getMark(studentId, unitCode)
    GS->>MS: findMark(MarkKey(studentId, unitCode))
    alt Mark exists
        MS-->>GS: Optional.of(MarkRecord)
        GS-->>SC: MarkRecord
    else Missing mark
        MS-->>GS: Optional.empty()
        GS-->>SC: throws MarkNotFoundException (not retried)
    end
```

## 3. Student Subscribing to Unit Notifications

```mermaid
sequenceDiagram
    participant SC as StudentClient
    participant SL as StudentListenerImpl
    participant GS as GradeServiceImpl
    participant SM as SubscriptionManager

    SC->>SL: export() via UnicastRemoteObject
    SL-->>SC: StudentListener stub
    SC->>GS: subscribe(studentId, unitCode, stub)
    GS->>SM: subscribe(studentId, unitCode, stub, leaseDuration)
    SM-->>GS: SubscriptionRecord(expiresAt)
    GS-->>SC: SubscriptionRecord
```

## 4. Lecturer Publishing Marks and Callback Dispatch

```mermaid
sequenceDiagram
    participant LC as LecturerClient
    participant GS as GradeServiceImpl
    participant MS as MarkStore
    participant NS as AsyncNotificationService
    participant SM as SubscriptionManager
    participant SL as StudentListener Stub

    LC->>GS: publishMarks(unitCode)
    GS->>MS: publishUnitMarks(unitCode)
    MS-->>GS: updatedCount
    GS->>NS: notifyUnitPublished(unitCode)
    NS->>SM: getActiveSubscribersSnapshot(unitCode)
    SM-->>NS: List~SubscriptionRecord~
    GS-->>LC: updatedCount
    Note over NS,SL: Executed on notification worker pool (no locks held)
    NS->>SL: markPublished(unitCode)
    alt Callback fails (RemoteException)
        SL-->>NS: throws RemoteException
        NS->>SM: removeUnreachable(studentId, unitCode, stub)
    end
```

## 5. Submission Retry After Uncertain Remote Failure

```mermaid
sequenceDiagram
    participant LC as LecturerClient
    participant INV as RetryingRemoteInvoker
    participant GS as GradeServiceImpl
    participant DEDUP as RequestDeduplicationStore

    LC->>INV: submitMarkWithRequestId(reqId, stuId, unit, 78)
    INV->>GS: Attempt 1: submitMark(reqId, stuId, unit, 78)
    Note over GS,INV: Server executes, but reply is lost (RemoteException)
    GS--xINV: RemoteException (timeout / connection drop)
    INV->>INV: Sleep retryDelayMillis
    INV->>GS: Attempt 2: submitMark(reqId, stuId, unit, 78) [same reqId]
    GS->>DEDUP: checkDuplicate(request)
    DEDUP-->>GS: Optional.of(cachedSubmissionResult)
    GS-->>INV: SubmissionResult(duplicate=true)
    INV-->>LC: SubmissionResult (applied once)
```
