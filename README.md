# KYUCampusGrade

A distributed grading service developed for **SPC 2401 (Distributed Operating Systems)**, Kirinyaga University, using **Java 21** and **Java RMI**.

> **Status:** Architecture and scaffolding initialized. Core business logic methods contain explicit `TODO` markers and throw `UnsupportedOperationException` until implemented by the team.

## Architecture Summary

- **Remote Contracts (`ke.kyu.campusgrade.remote.api`)**: `GradeService` and `StudentListener` (`java.rmi.Remote`).
- **Common Layer (`ke.kyu.campusgrade.common`)**: Configuration (`CampusGradeConfig`), validation (`ValidationUtils`), checked domain exceptions (`CampusGradeException` hierarchy), and immutable `Serializable` models.
- **Server (`ke.kyu.campusgrade.server`)**: `ServerBootstrap`, `GradeServiceImpl`, `InMemoryMarkStore`, `InMemoryRequestDeduplicationStore`, `InMemorySubscriptionManager`, `AsyncNotificationService` (dedicated `ExecutorService`), `FailureLogger`, and `FaultHandler`.
- **Clients (`ke.kyu.campusgrade.client`)**: `RmiServiceLocator`, `RetryingRemoteInvoker`, `LecturerClient` / `LecturerConsoleApp`, and `StudentClient` / `StudentConsoleApp` / `StudentListenerImpl`.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for full design details.

## Prerequisites

- JDK 21+
- Maven (or use the included `./mvnw` wrapper)
- Git

## Build and Test Commands

```bash
# Compile main and test sources
./mvnw clean test-compile

# Run unit tests (pending tests are marked @Disabled until implemented)
./mvnw test

# Package JAR
./mvnw clean package
```

## Starting the System (Separate Processes)

> **Note:** The commands below reflect the planned runtime entry points. End-to-end execution requires completing the `TODO` implementations in the server and client classes.

### 1. Start the RMI Registry (Process 1)

From the compiled classes directory (so the registry can resolve remote/model classes if needed, or with `-J-Djava.rmi.server.codebase`):

```bash
rmiregistry 1099 -J-cp -Jtarget/classes
```

### 2. Start the GradeService Server (Process 2)

```bash
java -cp target/classes \
  -Dcampusgrade.registry.host=localhost \
  -Dcampusgrade.registry.port=1099 \
  -Djava.rmi.server.hostname=localhost \
  ke.kyu.campusgrade.server.bootstrap.ServerBootstrap
```

### 3. Start the Student Client (Process 3)

```bash
java -cp target/classes \
  -Dcampusgrade.registry.host=localhost \
  -Dcampusgrade.registry.port=1099 \
  -Dcampusgrade.studentId=STU-001 \
  ke.kyu.campusgrade.client.student.StudentConsoleApp
```

### 4. Start the Lecturer Client (Process 4)

```bash
java -cp target/classes \
  -Dcampusgrade.registry.host=localhost \
  -Dcampusgrade.registry.port=1099 \
  ke.kyu.campusgrade.client.lecturer.LecturerConsoleApp
```

## Configuration Options

All settings can be supplied via CLI flags (`--key=value`), JVM system properties (`-D...`), or environment variables:

| Setting | CLI Flag | System Property | Environment Variable | Default |
|---|---|---|---|---|
| Registry Host | `--registryHost` | `campusgrade.registry.host` | `KYU_RMI_REGISTRY_HOST` | `localhost` |
| Registry Port | `--registryPort` | `campusgrade.registry.port` | `KYU_RMI_REGISTRY_PORT` | `1099` |
| Service Name | `--serviceName` | `campusgrade.service.name` | `KYU_RMI_SERVICE_NAME` | `KYUCampusGradeService` |
| Server Hostname | `--serverHostname` | `java.rmi.server.hostname` | `KYU_RMI_SERVER_HOSTNAME` | `localhost` |
| Notification Workers | `--notificationWorkers` | `campusgrade.notification.workers` | `KYU_NOTIFICATION_WORKERS` | `4` |
| Lease Duration (ms) | `--leaseMillis` | `campusgrade.subscription.leaseMillis` | `KYU_SUBSCRIPTION_LEASE_MILLIS` | `300000` |
| Client Timeout (ms) | `--clientTimeoutMillis` | `campusgrade.client.timeoutMillis` | `KYU_CLIENT_TIMEOUT_MILLIS` | `5000` |
| Client Retry Count | `--retryCount` | `campusgrade.client.retryCount` | `KYU_CLIENT_RETRY_COUNT` | `3` |
| Client Retry Delay (ms) | `--retryDelayMillis` | `campusgrade.client.retryDelayMillis` | `KYU_CLIENT_RETRY_DELAY_MILLIS` | `500` |

## Integration Testing

See [tests/README.md](tests/README.md) and [docs/TEST_PLAN.md](docs/TEST_PLAN.md) for the multi-process integration test procedure (Registry + Server + Student + Lecturer).

## Troubleshooting

- **`Connection refused` / `NotBoundException`**: Ensure `rmiregistry` is running on the configured port before starting `ServerBootstrap`, and that `ServerBootstrap` bound the service before starting clients.
- **`ClassNotFoundException` on stub/model**: Ensure `rmiregistry` and all processes share the `target/classes` classpath.
- **Callback unreachable from server**: Set `-Djava.rmi.server.hostname` on both server and student client when running across multiple hosts.

## Known Limitations

- In-memory stores (`InMemoryMarkStore`, `InMemoryRequestDeduplicationStore`, `InMemorySubscriptionManager`) lose state on server restart.
- `sun.rmi.transport.tcp.responseTimeout` applies at the JVM RMI transport level and must be set prior to RMI transport initialization.

## Contributors

See [TEAM.md](TEAM.md).
