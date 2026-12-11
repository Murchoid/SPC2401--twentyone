# Class Diagram

```mermaid
classDiagram
    class GradeService {
        <<interface>>
        +submitMark(requestId, studentId, unitCode, mark) SubmissionResult
        +getMark(studentId, unitCode) MarkRecord
        +publishMarks(unitCode) int
        +subscribe(studentId, unitCode, listener) SubscriptionRecord
        +unsubscribe(studentId, unitCode) void
        +unsubscribe(studentId) void
    }

    class StudentListener {
        <<interface>>
        +markPublished(unitCode) void
    }

    class GradeServiceImpl {
        -MarkStore markStore
        -RequestDeduplicationStore deduplicationStore
        -SubscriptionManager subscriptionManager
        -NotificationService notificationService
        -FaultHandler faultHandler
        -ServerConfig serverConfig
    }

    class MarkStore {
        <<interface>>
        +saveOrUpdate(studentId, unitCode, mark) MarkRecord
        +findMark(key) Optional~MarkRecord~
        +exists(key) boolean
        +publishUnitMarks(unitCode) int
        +findByUnit(unitCode) List~MarkRecord~
    }

    class RequestDeduplicationStore {
        <<interface>>
        +checkDuplicate(request) Optional~SubmissionResult~
        +recordProcessed(request, result) ProcessedRequest
    }

    class SubscriptionManager {
        <<interface>>
        +subscribe(studentId, unitCode, listener, lease) SubscriptionRecord
        +unsubscribe(studentId, unitCode) void
        +unsubscribeAll(studentId) void
        +getActiveSubscribersSnapshot(unitCode) List~SubscriptionRecord~
        +purgeExpired() int
        +removeUnreachable(studentId, unitCode, listener) void
    }

    class NotificationService {
        <<interface>>
        +notifyUnitPublished(unitCode) void
        +shutdown() void
    }

    class LecturerClient {
        -GradeService gradeService
        -RetryingRemoteInvoker invoker
        +submitMark(studentId, unitCode, mark) SubmissionResult
        +publishMarks(unitCode) int
    }

    class StudentClient {
        -String studentId
        -GradeService gradeService
        -RetryingRemoteInvoker invoker
        -StudentListenerImpl listenerImpl
        +getMark(unitCode) MarkRecord
        +subscribe(unitCode) SubscriptionRecord
        +unsubscribe(unitCode) void
    }

    class StudentListenerImpl {
        -String studentId
        +markPublished(unitCode) void
    }

    class MarkKey {
        +String studentId
        +String unitCode
    }

    class MarkRecord {
        +String studentId
        +String unitCode
        +int mark
        +boolean published
        +Instant updatedAt
    }

    class SubscriptionRecord {
        +String studentId
        +String unitCode
        +StudentListener listener
        +Instant expiresAt
    }

    GradeService <|.. GradeServiceImpl
    StudentListener <|.. StudentListenerImpl
    GradeServiceImpl --> MarkStore
    GradeServiceImpl --> RequestDeduplicationStore
    GradeServiceImpl --> SubscriptionManager
    GradeServiceImpl --> NotificationService
    LecturerClient --> GradeService
    StudentClient --> GradeService
    StudentClient *-- StudentListenerImpl
    MarkStore ..> MarkKey
    MarkStore ..> MarkRecord
    SubscriptionManager ..> SubscriptionRecord
```
