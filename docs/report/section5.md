# Section 5: Amoeba Case Study

## 5.1 Map KYUCampusGrade onto Amoeba

| KYUCampusGrade element | Amoeba equivalent and its role |
|---|---|
| Lecturer's office PC | **Workstation.** Runs the lecturer's client process and sends requests with `trans`. It does the user interface only, and the heavy work goes to the servers. |
| Server host running GradeService | **Server process (object manager)** listening on a port. It owns the mark objects, waits with `getreq` and replies with `putrep`. |
| Registry lookup of "GradeService" | **Directory server.** It maps the name `GradeService` to a capability whose port finds the server. |
| Pool of spare server CPUs | **Processor pool.** Spare CPUs are given to a process on demand, for example to run more notification workers when 2,000 students are waiting. |

## 5.2 Capabilities

A capability has four fields:

| Field | Meaning |
|---|---|
| port | Identifies the service (the GradeService server) |
| object | Identifies the object (for example one unit's marks) |
| rights | A bit mask of permitted operations (read, write, ...) |
| check | A protection value that makes the capability impossible to forge |

**Creating a read-only capability for students**
1. The server keeps a secret random number `C` for the object in its object table.
2. The lecturer's owner capability is `(port, object, rights = all, check = C)`.
3. The lecturer asks the server for a restricted copy with `rights = READ`. The server computes `check' = f(C XOR READ)`, where `f` is a one-way function, and returns `(port, object, READ, check')`.
4. Students receive that capability. On each request the server recomputes `f(C XOR rights)` from the presented rights and compares it with the `check` field, then checks that the requested operation is allowed by `rights`.

**Why a student cannot turn it back into a write capability:** the student can set the write bit in `rights`, but then the server expects `f(C XOR READ+WRITE)`, which the student cannot compute without `C`. `C` is secret, and because `f` is one-way it cannot be recovered from `check'`. The check fails and the request is rejected.

## 5.3 Amoeba communication

**Server, with 4 worker threads (pseudocode)**
```
main():
    port = register_port("GradeService")
    for i in 1..4:
        start_thread(worker)

worker():
    loop forever:
        hdr, buf = getreq(port)                  // block until a request arrives
        if not valid_capability(hdr.cap):
            hdr.status = ERR_BADCAP
        else if hdr.command == SUBMIT_MARK:
            if not (hdr.cap.rights & WRITE): hdr.status = ERR_DENIED
            else:
                lock(store); store[hdr.cap.object][studentId] = mark; unlock(store)
                hdr.status = OK
        else if hdr.command == GET_MARK:
            if not (hdr.cap.rights & READ): hdr.status = ERR_DENIED
            else:
                lock(store); mark = store[hdr.cap.object][studentId]; unlock(store)
                reply_buf = mark
                hdr.status = OK
        putrep(hdr, reply_buf)                   // send reply, then go back to getreq
```

**Client (pseudocode)**
```
cap = dir_lookup("GradeService")                 // directory server returns a capability
hdr.cap = cap
hdr.command = SUBMIT_MARK
buf = pack(studentId, unitCode, mark)
status = trans(hdr, buf, replyHdr, replyBuf)     // send the request and block for the reply
if status is a communication failure: retry or report an error
```

**Delivering "marks published" to many students:** Amoeba's **group communication** (reliable multicast/broadcast). One message to the group reaches every subscribed student, instead of 2,000 separate calls.

## 5.4 Evaluate Amoeba

| Aspect | One line each |
|---|---|
| Strength 1 | The processor pool gives spare CPUs on demand, which suits the burst of 2,000 students after publishing. |
| Strength 2 | Capabilities give object-level access control, so a read-only student capability needs no central access list. |
| Weakness 1 | A distributed system is harder to manage and debug than one machine, and Amoeba has little ecosystem or support today. |
| Weakness 2 | Node and network failures still need careful handling by applications, for example a `trans` call whose outcome is unknown. |
| Lesson modern middleware took | Hide communication behind a well-defined service interface with location-independent names (the RMI stub and registry play the role of `trans` and the directory lookup), while still designing for failure. |
