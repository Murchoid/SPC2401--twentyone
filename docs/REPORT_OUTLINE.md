# Final Report Outline (SPC 2401 - KYUCampusGrade)

## Section 1: Remote Invocation
- RMI architecture: Registry, stubs/skeletons, `UnicastRemoteObject`, `Serializable` value objects vs `Remote` callbacks.
- Analysis of invocation semantics (at-most-once vs at-least-once) and uncertain `RemoteException` outcomes.

## Section 2: Notification, Middleware and the OS
- Asynchronous callback model (`StudentListener`) vs polling.
- How Java RMI middleware interacts with OS TCP sockets, ephemeral ports, and firewalls (`java.rmi.server.hostname`).

## Section 3: OS Types, Processes and Threads
- Multi-process deployment (Registry, Server, Lecturer, Student) vs multi-threaded server execution.
- Process isolation vs shared-memory thread pools.

## Section 4: Threads, Synchronization and Invocation Cost
- Concurrency boundaries: RMI request threads, `ReadWriteLock` in `InMemoryMarkStore`, `ConcurrentHashMap` in `InMemorySubscriptionManager`, and dedicated `ExecutorService` in `AsyncNotificationService`.
- Avoiding lock contention and deadlocks during remote callbacks.
- Measured local vs remote invocation overhead (to be populated from `evidence/performance/`).

## Section 5: Amoeba Case Study
- Comparison between Java RMI / KYUCampusGrade and the Amoeba distributed operating system (ports, capabilities, RPC semantics, group communication).

## Section 6: Implementation
- System architecture, package structure, remote contracts, deduplication, leases, and fault handling.
- Code excerpts and class/sequence diagrams from `docs/`.

## Section 7: Testing and Evaluation
- Unit test results (`mvn test`), multi-process integration test evidence, failure logs (`evidence/logs/`), screenshots (`evidence/screenshots/`), and performance measurements (`evidence/performance/`).
- Completed `docs/TEST_PLAN.md` table.

## Section 8: Teamwork and GitHub
- Individual contributions, feature branch workflow, pull request reviews, and commit history matching `TEAM.md`.
