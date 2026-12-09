# KYUCampusGrade Architecture

## 1. System Overview

KYUCampusGrade is a distributed grading service built on **Java 21** and **Java RMI**. It separates remote service contracts, domain models, server-side concurrency/fault-handling components, and lecturer/student clients.

```mermaid
flowchart LR
    L[LecturerClient] -->|RMI Lookup| REG[RMI Registry]
    S[StudentClient] -->|RMI Lookup| REG
    SB[ServerBootstrap] -->|rebind| REG
    L -->|submitMark / publishMarks| GS[GradeServiceImpl]
    S -->|getMark / subscribe / unsubscribe| GS
    GS --> DEDUP[RequestDeduplicationStore]
    GS --> STORE[MarkStore]
    GS --> SUB[SubscriptionManager]
    GS --> NOTIF[AsyncNotificationService]
    NOTIF -->|ExecutorService callback| SL[StudentListener Stub]
```

## 2. Main Components and Responsibilities

- **`ke.kyu.campusgrade.remote.api`**:
  - `GradeService`: Remote service interface (`submitMark`, `getMark`, `publishMarks`, `subscribe`, `unsubscribe`).
  - `StudentListener`: Remote callback interface (`markPublished(String unitCode)`).
- **`ke.kyu.campusgrade.common`**:
  - `CampusGradeConfig`: Loads host, port, service name, worker count, lease duration, timeout, and retry settings from CLI args, JVM properties, or environment variables.
  - `ValidationUtils` & `ProtocolConstants`: Enforces 0–100 mark bounds and non-blank identifiers.
  - `CampusGradeException` hierarchy: Checked application exceptions (`InvalidMarkException`, `MarkNotFoundException`, `DuplicateRequestConflictException`, `InvalidSubscriptionException`) kept distinct from `RemoteException`.
  - Immutable `Serializable` DTOs (`MarkKey`, `MarkRecord`, `SubmissionRequest`, `SubmissionResult`, `ProcessedRequest`, `SubscriptionRecord`), each declaring `serialVersionUID`.
- **`ke.kyu.campusgrade.server`**:
  - `GradeServiceImpl`: Thin RMI coordinator delegating to `MarkStore`, `RequestDeduplicationStore`, `SubscriptionManager`, `NotificationService`, and `FaultHandler`.
  - `InMemoryMarkStore`: Thread-safe mark storage guarded by a `ReadWriteLock` so multi-step updates (such as publishing all marks for a unit) are atomic without exposing internal maps.
  - `InMemoryRequestDeduplicationStore`: Tracks `requestId` -> `ProcessedRequest` to make retried `submitMark` calls idempotent and reject conflicting payload reuse.
  - `InMemorySubscriptionManager`: Tracks lease-based, unit-aware subscriptions, purges expired leases, and removes unreachable listeners.
  - `AsyncNotificationService`: Dispatches `markPublished(unitCode)` callbacks on a dedicated `ExecutorService` (`ExecutorFactory`), catching `RemoteException` per listener and removing unreachable stubs without blocking other listeners.
  - `FailureLogger` & `FaultHandler`: Timestamped failure logging (`Instant.now()`, component, operation, `requestId`, exception detail).
  - `ServerBootstrap`: Wires dependencies, exports `GradeServiceImpl` via `UnicastRemoteObject.exportObject`, binds to the external RMI Registry, and registers a shutdown hook.
- **`ke.kyu.campusgrade.client`**:
  - `RmiServiceLocator`: Connects to the RMI Registry and applies `sun.rmi.transport.tcp.responseTimeout`.
  - `RetryingRemoteInvoker`: Retries transient `RemoteException` calls up to `retryCount` with `retryDelayMillis`, while immediately rethrowing `CampusGradeException`.
  - `LecturerClient` / `LecturerConsoleApp`: Generates a stable `requestId` (`UUID`) per logical submission and reuses it across retries.
  - `StudentClient` / `StudentConsoleApp` / `StudentListenerImpl`: Exports `StudentListenerImpl` via `UnicastRemoteObject`, subscribes to unit notifications, and unexports cleanly on shutdown.

## 3. Important Design Decisions

1. **Package `remote.api` instead of `remote.interface`**: `interface` is a reserved Java keyword and cannot appear in a package name. `ke.kyu.campusgrade.remote.api` is used instead.
2. **Request-ID extension on `submitMark`**: The assignment scenario introduces `submitMark(studentId, unitCode, mark)` and later requires request-ID deduplication. `GradeService` exposes `submitMark(String requestId, String studentId, String unitCode, int mark)` so retries of the same logical submission are idempotent.
3. **Unit-aware `subscribe` and `unsubscribe`**: Publication is unit-specific (`publishMarks(unitCode)`), so `subscribe(studentId, unitCode, listener)` includes `unitCode` to prevent students from receiving notifications for unrelated units. Both `unsubscribe(studentId, unitCode)` and `unsubscribe(studentId)` are provided.
4. **No global service lock / no lock during callbacks**: `GradeServiceImpl` does not synchronize all methods on a single lock. `InMemoryMarkStore` uses its own `ReadWriteLock`, `InMemorySubscriptionManager` uses `ConcurrentHashMap`, and `AsyncNotificationService` operates on an immutable subscriber snapshot outside any lock.
5. **Client timeout mechanism and limitations**: `RmiServiceLocator` sets `sun.rmi.transport.tcp.responseTimeout` from `clientTimeoutMillis`. This is a JVM-wide RMI transport property that must be set before RMI transport initialization and does not provide per-call timeout granularity.
6. **Uncertain `RemoteException` semantics**: A `RemoteException` (e.g., socket timeout or dropped connection) does not prove the server failed to execute the request; the server may have completed `submitMark` before the reply was lost. Reusing the same `requestId` across retries ensures the server returns the original `SubmissionResult` without double-applying the mark.
7. **In-memory persistence**: `InMemoryMarkStore`, `InMemoryRequestDeduplicationStore`, and `InMemorySubscriptionManager` store state in memory; deduplication and mark state are lost on server restart.
8. **Separate Registry process**: `ServerBootstrap` connects to an existing `rmiregistry` (`LocateRegistry.getRegistry`) rather than assuming the registry and server share a JVM.
