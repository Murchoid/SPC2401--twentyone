# Section 3: OS Types, Processes and Threads

## 3.1 Name the transparency

| Problem report | Transparency | Fix |
|---|---|---|
| The admin moved GradeService to another host and every client broke because the host name was hardcoded. | Location (migration) | Look the service up by name in the registry and read host and port from configuration (`CampusGradeConfig`), never from code. |
| Client code must catch the error and switch to a backup server by hand. | Failure | Move the retry and failover into one client wrapper (such as `RetryingRemoteInvoker`) that tries the backup automatically. |
| Two lecturers' updates to the same mark overwrote each other. | Concurrency | Make the update atomic with a write lock in the mark store, or add a version check to the update. |
| Clients call one method for cached marks and a different one for marks on the server. | Access | Expose one `getMark` method and hide the cache behind it. |
| Marks read from a replica server sometimes show old values after an update. | Replication (consistency) | Update all replicas before acknowledging the write, or read from the primary copy. |

## 3.2 Choose the OS type

| Requirement | Network OS | Distributed OS | Multiprocessor OS |
|---|---|---|---|
| Hides where GradeService runs | Partial (the OS does not; RMI and the registry do it) | Good | Poor (one machine, no distribution) |
| Each campus server stays autonomous | Good | Poor (nodes are managed as one system) | Poor (one OS controls all CPUs) |
| Scales to 20,000 students | Partial (add servers by hand) | Good | Partial (limited to one machine) |
| Survives one node failing | Partial (other servers keep running, but no automatic failover) | Good | Poor (one machine is a single point of failure) |

**Choice for the three-server deployment: Network OS.** The three campus servers are ordinary Linux machines that must stay autonomous, which a NOS keeps and a DOS does not. RMI, the registry and our own code (request IDs, leases, retries) then provide the transparencies on top. Replication and failover are not automatic, so they stay a documented limitation.

## 3.3 Choose the thread architecture

**Choice: worker pool.**

**Justification from the load**
- 5 lecturers submit occasionally, which is trivial load.
- 2,000 student requests of 10 ms each is `2,000 x 10 ms = 20 s` of total work.
- One thread handles `1000 / 10 = 100 req/s`, so a pool of 8 handles `8 x 100 = 800 req/s`. A burst of 2,000 requests right after publishing is then served in about `2,000 / 800 = 2.5 s`.

**Why not the others**
- Thread-per-request would create 2,000 threads during the burst.
- Thread-per-connection is the same here, because each student connects for one call.
- Thread-per-object would serialise everything through the single `GradeService` object.

**Drawback:** if every worker is busy or blocked, new requests wait in the queue. **Mitigation:** use a bounded queue and a sensible pool size, and keep slow work (callbacks) in its own separate pool.

In our implementation the notification callbacks use a fixed pool (`ExecutorFactory.newNotificationPool`), and the RMI runtime handles incoming calls on its own threads.

## 3.4 Thread or process?

| Aspect | Thread inside the server process | Separate process |
|---|---|---|
| Address space | Shared with the server, so it reads the subscription snapshot directly | Its own; the snapshot must be sent over IPC or RMI |
| Creation cost | Low (the pool is created once at start-up and threads are reused) | High (a new JVM with its own memory) |
| Context-switch cost | Low (same address space) | Higher (address-space switch) |
| Effect of a crash | A failing callback task is caught and only that task fails; a fatal fault such as `OutOfMemoryError` takes down the whole server | The server keeps running, but pending notifications are lost until the notifier restarts |

**Decision: run the notifier as a thread pool inside the server process.** It needs fast access to the subscription list and the pool is cheap to run. The crash-isolation benefit of a separate process is small, because a failed callback is already caught and logged per listener.
