# KYUCampusGrade Team

## Group Information

- Group Name: twentyone
- Course: SPC 2401 - Distributed Operating Systems
- Project: KYUCampusGrade

## Members

| Name | Registration Number | Role | Assigned Implementation Responsibilities | Review Responsibilities |
|---|---|---|---|---|
| Michael Kamau | | Team Lead / RMI Architecture | `GradeServiceImpl`, `ServerBootstrap`, `RmiServiceLocator`, `MarkStore` | Client retry/fault handling & integration tests |
| Brian Mburu | | Notification / Concurrency | `SubscriptionManager`, `AsyncNotificationService`, `ExecutorFactory` | `GradeServiceImpl` & `MarkStore` concurrency |
| Mark Maina | | Fault Handling | `RequestDeduplicationStore`, `RetryingRemoteInvoker`, `FailureLogger`, `FaultHandler` | Subscription leases & notification isolation |
| Johana Kimutai | | Testing / Performance | Unit tests (`server/*`), `EndToEndRmiIntegrationTest`, `LecturerClient`, `StudentClient` | Documentation & `TEST_PLAN.md` verification |
| Dennis Kimani | | Documentation / Systems Analysis | `docs/ARCHITECTURE.md`, `CLASS_DIAGRAM.md`, `SEQUENCE_DIAGRAMS.md`, `REPORT_OUTLINE.md` | `README.md` & test evidence completeness |

## Collaboration Rules

1. No direct pushes to main.
2. All work must be done on feature branches.
3. Every feature must have an associated GitHub issue.
4. Pull requests require at least one review.
5. Use meaningful commit messages.
6. Every member must contribute code, analysis and reviews.
7. All members must understand the overall system.
