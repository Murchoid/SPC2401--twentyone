# Section 2: Notification, Middleware and the OS

## 2.1 Design the notification

| Event type | Publisher | Subscribers | Push or pull |
|---|---|---|---|
| Marks published for a unit (`markPublished(unitCode)`) | `GradeServiceImpl`, through `AsyncNotificationService`, when a lecturer calls `publishMarks` | Students subscribed to that unit | Push (server calls the student's `StudentListener` stub) |
| Subscription lease about to expire (design extension, not implemented) | `SubscriptionManager` | The student whose lease is ending | Push |
| Student catches up on a missed publication | `GradeService.getMark` | Any student, after a lease expired or the client was offline | Pull (student calls `getMark`) |

The push carries only the unit code. The student then pulls the actual mark with `getMark`, so the callback stays small and fast.

**Lease time:** 5 minutes (default `campusgrade.subscription.leaseMillis = 300000`, configurable). A student keeps the subscription alive by calling `subscribe` again, which renews it.

**A laptop that sleeps for 2 days:**
1. It stops renewing, so the lease expires after 5 minutes.
2. `purgeExpired` removes the subscription, and `getActiveSubscribersSnapshot` skips expired leases. A publication during the 2 days therefore makes no callback to the dead stub, and nothing blocks on it.
3. Nothing is queued for the sleeping student. On waking, the student subscribes again and uses `getMark` (pull) to see anything published in the meantime.

## 2.2 Size the notification

2,000 students are subscribed and each callback takes 50 ms.

**(i) One by one in the publishing thread**
```
2,000 x 50 ms = 100,000 ms = 100 s
```

**(ii) A pool of 20 threads** (assuming equal callback times and even distribution)
```
callbacks per thread = 2,000 / 20 = 100
time = 100 x 50 ms = 5,000 ms = 5 s
(equivalently 100 s / 20 = 5 s)
```

**Choice: the pool.** `publishMarks` should hand the callbacks to a separate worker pool and return at once. One-by-one would hold the lecturer's call for 100 s, which is far longer than the 5 s client timeout (`clientTimeoutMillis = 5000`), so the lecturer would see a `RemoteException` and retry. It would also let one slow or dead listener delay all the others.

The default is `notificationWorkers = 4`, which gives `100 s / 4 = 25 s`. Set it to 20 to match the calculation above.

## 2.3 Place each task in the stack

| Task | Application / Middleware / OS | Where in KYUCampusGrade |
|---|---|---|
| Converting a mark object into bytes | Middleware | RMI marshalling (Java serialisation of `MarkRecord`, `SubmissionResult`) in the stub and RMI runtime |
| Finding "GradeService" by name | Middleware | The RMI Registry: `ServerBootstrap` binds, `RmiServiceLocator.lookupGradeService` looks up |
| Scheduling threads on the CPU | OS | The Linux scheduler running the JVM's RMI handler and notification pool threads |
| Sending packets over TCP | OS | The kernel TCP/IP stack under the RMI sockets |
| Checking a lecturer may submit marks | Application | `GradeServiceImpl.submitMark` is where it belongs; the current code only validates input and has no login or role check (a known limitation) |
| Retransmitting a lost request | Application | `RetryingRemoteInvoker` retries with the same `requestId`, and the dedup store makes it safe. (TCP in the OS retransmits lost packets, which is a lower layer.) |

## 2.4 Limits of a network OS

GradeService runs on three Linux servers (a network OS) with RMI.

| Item | Answer |
|---|---|
| Two transparencies RMI gives | **Access:** clients call the same `GradeService` methods as ordinary Java calls, and the stub hides sockets and marshalling. **Location:** clients find the service by name through the registry, with host and port from configuration rather than hard-coded. |
| One it cannot fully give | **Failure (and replication) transparency.** Each Linux server is autonomous and keeps its marks and request IDs in its own memory (`InMemoryMarkStore`). If server 1 crashes during `submitMark`, the lecturer gets a `RemoteException`, the marks on that server are gone, and server 2 has no copy. The client must retry or switch servers itself. |
| One kernel feature that would speed up remote invocation | A kernel-supported fast RPC/IPC path (as in Amoeba or LRPC-style shared argument buffers). It cuts the copying and context switches that cost 0.3 ms and 0.4 ms per call in 4.4. |
