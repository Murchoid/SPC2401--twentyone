# Section 4: Threads, Synchronisation and Invocation Cost

## 4.1 Race conditions in the given code

The question text for 4.1 is missing from the assignment PDF. This answer assumes it asks to find the synchronisation problems in the given `GradeServiceImpl` and fix them.

```java
public void submitMark(String sid, String unit, int mark) {
    int old = submitted;               // (1) read
    marks.put(sid + unit, mark);       // (2) write to a HashMap
    submitted = old + 1;               // (3) write
}
```

| # | Problem | How it goes wrong |
|---|---|---|
| 1 | Lost update on `submitted` (steps 1 and 3 are not atomic) | Thread A reads 5, thread B reads 5, A writes 6, B writes 6. Two submissions are counted as one. |
| 2 | `HashMap` is not thread-safe, and `submitMark` takes no lock | Two concurrent `put` calls can lose or corrupt entries. |
| 3 | `submitMark` and `getMark` do not exclude each other | `getMark` is `synchronized` but `submitMark` is not, so a reader can run during a write and may not see the new value. |
| 4 | `publishMarks` holds the lock during a remote callback | It blocks every `getMark` for the whole notification time and can deadlock (see 4.2). |
| 5 | `marks.get(...)` returns `null` for an unknown student | Unboxing to `int` throws `NullPointerException`. |

**Fix, minimal version:**
```java
private final ConcurrentHashMap<String,Integer> marks = new ConcurrentHashMap<>();
private final AtomicInteger submitted = new AtomicInteger();

public void submitMark(String sid, String unit, int mark) {
    marks.put(sid + ":" + unit, mark);   // single atomic put, safe key
    submitted.incrementAndGet();         // atomic increment, no lost update
}
```

A concurrent map alone does not make a multi-step operation atomic. If two values must change together, guard them with one lock. In our project this is done by `InMemoryMarkStore`, which uses a `ReadWriteLock` (write lock for `saveOrUpdate` and `publishUnitMarks`, read lock for `findMark`). `GradeServiceImpl` has no global `synchronized`.

## 4.2 Find the deadlock

A student's `markPublished()` calls `getMark()` on the server before returning. Both server methods are `synchronized` on the same object (`this`).

| Step | What happens |
|---|---|
| 1 | The lecturer calls `publishMarks`. Server thread T1 acquires the lock on `GradeServiceImpl`. |
| 2 | T1 loops over the listeners and calls `markPublished(unit)` on a student. T1 now waits for that remote call to return, **still holding the lock**. |
| 3 | The student's `markPublished` runs and calls `getMark` on the server before it returns. |
| 4 | The `getMark` call arrives on another server thread T2, which needs the same lock. T1 holds it, so T2 blocks. |
| 5 | T1 waits for the student's callback, the callback waits for `getMark`, and `getMark` waits for T1's lock. This is a circular wait, so the system is deadlocked. |

All four deadlock conditions hold: mutual exclusion, hold and wait, no preemption, and circular wait. Every other student's `getMark` also blocks behind the lock.

**Fix: copy the subscribers under a short lock, release it, then call back from a separate pool.**
```java
public void publishMarks(String unit) {
    List<StudentListener> snapshot;
    synchronized (subscriptionLock) {                 // short critical section
        snapshot = new ArrayList<>(listeners.getOrDefault(unit, List.of()));
    }                                                 // lock released here
    for (StudentListener l : snapshot) {
        notifyPool.submit(() -> {                     // separate thread pool
            try {
                l.markPublished(unit);                // remote call, no lock held
            } catch (RemoteException e) {
                removeUnreachable(unit, l);           // remove only the failed listener
                log(e);
            }
        });
    }
}
```

Rule: never hold a shared application lock across a remote call. In our project, `AsyncNotificationService` takes an immutable snapshot with `getActiveSubscribersSnapshot` and runs the callbacks on the pool from `ExecutorFactory`.

## 4.3 Calculate throughput

Each request needs 4 ms of CPU and 6 ms of disk wait on a single-core server.

**(i) One thread**
```
time per request = 4 + 6 = 10 ms
throughput = 1000 ms / 10 ms = 100 requests/second
```

**(ii) Enough kernel threads to keep the CPU fully busy**
```
threads needed = (4 + 6) / 4 = 2.5, so 3 threads
2 threads: 2 requests per 10 ms = 200 req/s (CPU still idle part of the time)
3 threads: the CPU is saturated, throughput = 1000 ms / 4 ms = 250 requests/second
```

**(iii) User-level threads where one disk read blocks the whole process**

The kernel sees one thread, so a disk read blocks the process and no other user thread can use the CPU during the 6 ms wait. CPU and disk never overlap, so each request still takes 10 ms: `1000 / 10 = 100 requests/second` (same as one thread).

**Why more threads beyond (ii) do not help:** the single CPU is already 100% busy at 3 threads, so 250 req/s is the CPU limit. Extra threads add memory use and context-switch overhead and no capacity.

## 4.4 Calculate call cost

```
one call = 0.2 (marshalling) + 0.3 (copying) + 0.4 (context switches)
         + 1.0 (network) + 0.1 (waiting for acknowledgement)
         = 2.0 ms
```

| Case | Working | Total |
|---|---|---|
| Three calls one after another | 3 x 2.0 ms | **6.0 ms** |
| Three calls concurrently (server handles them in parallel) | The calls overlap, so the total is about one call | **about 2.0 ms** |

The concurrent figure is an ideal lower bound. If one client thread does all the marshalling and copying (0.5 ms per call), the total rises to about 3.0 ms.

**What LRPC removes for two processes on the same machine**

| Cost | Effect of LRPC |
|---|---|
| Network 1.0 ms | Removed (no network between processes on one host) |
| Acknowledgement wait 0.1 ms | Removed (no network acknowledgement) |
| Copying 0.3 ms | Reduced (arguments are passed through a shared buffer instead of being copied several times) |
| Marshalling 0.2 ms | Reduced (simple arguments need no full serialisation) |
| Context switches 0.4 ms | Reduced but not removed (the call still switches address space, but the switch is direct) |

So the call drops from 2.0 ms to at most `2.0 - 1.0 - 0.1 = 0.9 ms`, and lower once the reductions are counted.
