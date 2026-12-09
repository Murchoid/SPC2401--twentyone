# Implementation Guide

This guide describes every component in `ke.kyu.campusgrade` so team members can implement their assigned classes independently without changing the architecture.

## Common & Remote Contracts

| Class / Interface | Responsibility | Dependencies | What to Implement | Concurrency / Failure Notes |
|---|---|---|---|---|
| `GradeService` | Remote RMI service contract | `java.rmi.Remote`, models, exceptions | Already defined | All methods declare `RemoteException` |
| `StudentListener` | Remote student callback contract | `java.rmi.Remote` | Already defined | Must remain a `Remote` stub, not a DTO |
| `CampusGradeConfig` | Configuration loader | `ProtocolConstants` | Already implemented | Reads CLI, system properties, env vars |
| `ValidationUtils` | Input & 0–100 mark validation | `ProtocolConstants`, exceptions | Already implemented | Rejects null/blank IDs and out-of-range marks |
| `MarkKey`, `MarkRecord`, `SubmissionRequest`, `SubmissionResult`, `ProcessedRequest`, `SubscriptionRecord` | Immutable `Serializable` models | `java.io.Serializable` | Already implemented | All declare `serialVersionUID = 1L` |

## Server Components

| Class | Responsibility | Dependencies | What to Implement | Concurrency / Failure Notes |
|---|---|---|---|---|
| `InMemoryMarkStore` | Thread-safe mark storage | `MarkKey`, `MarkRecord` | Implement `saveOrUpdate`, `findMark`, `exists`, `publishUnitMarks`, `findByUnit` | Use `ReadWriteLock`; never return internal mutable map |
| `InMemoryRequestDeduplicationStore` | Request-ID idempotency & conflict detection | `SubmissionRequest`, `SubmissionResult`, `ProcessedRequest` | Implement `checkDuplicate` and `recordProcessed` | Use atomic `ConcurrentHashMap` operations; throw `DuplicateRequestConflictException` on payload mismatch; state is lost on restart |
| `InMemorySubscriptionManager` | Lease-based unit subscription tracking | `SubscriptionRecord`, `StudentListener` | Implement `subscribe`, `unsubscribe`, `unsubscribeAll`, `getActiveSubscribersSnapshot`, `purgeExpired`, `removeUnreachable` | Exclude expired leases; `removeUnreachable` must only remove if listener matches |
| `AsyncNotificationService` | Async callback dispatch | `SubscriptionManager`, `FailureLogger`, `ExecutorService` | Implement `notifyUnitPublished(unitCode)` | Fetch snapshot first; submit per-listener task to executor; catch `RemoteException`, log, remove unreachable listener; never hold locks during callback |
| `GradeServiceImpl` | RMI service coordinator | `MarkStore`, `RequestDeduplicationStore`, `SubscriptionManager`, `NotificationService`, `FaultHandler`, `ServerConfig` | Implement `submitMark`, `getMark`, `publishMarks`, `subscribe`, `unsubscribe` | Validate inputs first; no global `synchronized` on the service |
| `ServerBootstrap` | Server startup, export, bind, shutdown | `ServerConfig`, `ExecutorFactory`, all server impls | Already wired; verify against external `rmiregistry` | Unexports object and shuts down executor on stop |
| `FailureLogger` & `FaultHandler` | Timestamped failure logging | `java.util.logging.Logger` | Already implemented | Never log secrets |

## Client Components

| Class | Responsibility | Dependencies | What to Implement | Concurrency / Failure Notes |
|---|---|---|---|---|
| `RmiServiceLocator` | Registry lookup & timeout property | `RmiClientConfig`, `GradeService` | Already implemented | `sun.rmi.transport.tcp.responseTimeout` applies JVM-wide |
| `RetryingRemoteInvoker` | Retry transient `RemoteException` | `RmiClientConfig`, `CampusGradeException` | Implement `invoke` loop with `retryDelayMillis` | Retry `RemoteException` only; never retry `CampusGradeException`; preserve `requestId` across retries |
| `LecturerClient` | Lecturer operations | `GradeService`, `RetryingRemoteInvoker` | Implement `submitMarkWithRequestId` and `publishMarks` | Reuse same `requestId` across retries |
| `LecturerConsoleApp` | Lecturer CLI entry point | `LecturerClient`, `RmiServiceLocator` | Implement interactive/CLI menu | Handle `RemoteException` and `CampusGradeException` cleanly |
| `StudentListenerImpl` | Exported remote callback | `StudentListener`, `UnicastRemoteObject` | Enhance `markPublished` output/hook | Keep exported while client is running; unexport on shutdown |
| `StudentClient` | Student operations | `GradeService`, `RetryingRemoteInvoker`, `StudentListenerImpl` | Implement `getMark`, `subscribe`, `unsubscribe`, `shutdown` | Export listener once; unexport cleanly on shutdown |
| `StudentConsoleApp` | Student CLI entry point | `StudentClient`, `RmiServiceLocator` | Implement interactive/CLI menu | Keep process alive while awaiting callbacks |
