# Bounded Print Queue with Multiple Clients and Printers

![Java](https://img.shields.io/badge/Java-JDK%2017%2B-orange)
![Concurrency](https://img.shields.io/badge/Synchronization-Semaphores%20Only-blue)
![Tests](https://img.shields.io/badge/Automated%20Tests-10%2F10%20Passing-brightgreen)

A multithreaded **producer–consumer** simulation in Java implementing a fixed-capacity FIFO print queue shared by `P` client threads and `C` concurrent printer threads. Access to the shared circular buffer is synchronized **strictly using `java.util.concurrent.Semaphore`**—without `BlockingQueue`, `synchronized`, `wait/notify`, `Lock/Condition`, atomic variables, or busy waiting.

> Developed for **CMP3001 – Operating Systems** (Bahçeşehir University, Fall 2026–2027).

---

## Architecture & Synchronization Design

```text
  Client Threads (P)           BoundedPrintQueue (Capacity K)           Printer Threads (C)
 +------------------+        +--------------------------------+        +-------------------+
 | Produce job      | put()  |  Circular Array: PrintJob[K]   | take() | Take job (FIFO)   |
 | (outside CS)     +------->|  head, tail, size              +------->| Print simulation  |
 |                  |        |  Semaphores: empty, full, mutex|        | (outside CS)      |
 +------------------+        +--------------------------------+        +-------------------+
```

### Core Primitives
| Semaphore | Initial Permits | Role |
| :--- | :---: | :--- |
| `empty` | `K` | Tracks available empty slots; blocks producers when queue is full |
| `full` | `0` | Tracks queued jobs ready to print; blocks consumers when queue is empty |
| `mutex` | `1` | Enforces mutual exclusion on `buffer`, `head`, `tail`, and `size` |

### Key Engineering Guarantees
- **Deadlock Prevention:** Both `put()` and `take()` always acquire their counting semaphore (`empty` or `full`) **before** acquiring `mutex`. `mutex.release()` is guaranteed in a `finally` block, and interrupted waits on `mutex.acquire()` restore the counting permit so no permits are leaked.
- **True Parallelism Outside the Critical Section:** Job generation delays (clients) and simulated printing delays (printers) execute outside `mutex`, allowing all `C` printers to print concurrently.
- **Strict FIFO & Exact-Once Delivery:** Circular indexing (`head` / `tail` mod `K`) under `mutex` guarantees jobs leave in exact insertion order regardless of semaphore fairness mode.
- **Graceful Shutdown:** After joining all `P` client threads, `Main` enqueues `C` sentinel stop jobs (`STOP-<id>`) so every printer finishes its active work and exits cleanly.
- **Fair vs. Non-Fair Scheduling:** Defaults to fair semaphores (`new Semaphore(n, true)`) to prevent barging starvation, with an overloaded constructor `BoundedPrintQueue(int capacity, boolean fair)` to benchmark non-fair throughput under contention.

---

## Project Structure

| File | Description |
| :--- | :--- |
| `PrintJob.java` | Immutable job model representing ordinary jobs (`C<clientId>-<seq>`) and shutdown sentinels (`STOP-<id>`). |
| `BoundedPrintQueue.java` | Circular-array FIFO queue synchronized exclusively with `empty`, `full`, and `mutex` semaphores. |
| `Client.java` | Producer `Runnable` generating `J` print jobs with configurable production delays. |
| `Printer.java` | Consumer `Runnable` dequeuing jobs in FIFO order, simulating printing outside the critical section, and exiting on a stop job. |
| `Main.java` | Entry point with default constants, CLI argument parsing, execution orchestration, and post-run invariant checks. |
| `QueueTest.java` | Automated test suite covering edge cases, input validation, thread interruption, and fair vs. non-fair stress tests. |

---

## Getting Started

### Prerequisites
- **JDK 17** or newer

### Compile
```bash
javac *.java
```

### Run with Default Settings
Default configuration: `P=4`, `C=3`, `K=5`, `J=10`, produce delay `5–20 ms`, print delay `15–40 ms`, `fair=true`, `verbose=true`.
```bash
java Main
```

### Run with Custom Parameters
```bash
java Main <P> <C> <K> <J> [prodMin prodMax printMin printMax [fair [verbose]]]
```

**Examples:**
```bash
# 6 clients, 3 printers, queue capacity 4, 20 jobs per client
java Main 6 3 4 20

# Short trace (2 clients, 2 printers, capacity 2, 3 jobs each)
java Main 2 2 2 3 0 2 25 45 true true

# Quiet mode (summary and verification output only)
java Main 4 3 5 10 5 20 15 40 true false
```

### Run Automated Tests
```bash
java QueueTest
```

---

## Verification & Stress Test Summary

All **10 automated test cases** in `QueueTest.java` pass on JDK 17 with **0 lost**, **0 duplicated**, and **0 out-of-order** jobs:

- **Zero-Work Edge Case (`J = 0`):** Confirms clean immediate shutdown of all printers via stop jobs.
- **Single-Slot Queue (`K = 1`):** Triggered 104 full hits and 104 empty hits while all 4 printers ran concurrently.
- **Imbalanced Workloads:** Producer-heavy (154 full hits) and consumer-heavy (38 empty hits) runs exercised both blocking/wakeup paths.
- **High-Contention Stress Runs (`40,000+` total jobs, `0 ms` delay):**
  - **Fair mode (`20,000` jobs):** `13.3 ms` — 100% FIFO & exact-once verified.
  - **Non-fair mode (`20,000` jobs):** `10.1 ms` — 100% FIFO & exact-once verified (higher throughput due to permit barging).

---

## Author

**Tunahan Demirtaş**  
Computer Engineering Student, Bahçeşehir University  
[GitHub](https://github.com/muhendistunahan) • [LinkedIn](https://www.linkedin.com/in/tunahan-demirta%C5%9F)
