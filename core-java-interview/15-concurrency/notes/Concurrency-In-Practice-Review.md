# concurrency-in-practice: the examples, reviewed

The **concurrency-in-practice** project (package `com.github.vlsidlyarevich.concurrency_practice`; not related to the Goetz book) has three small examples: thread states, the dining philosophers and producer–consumer. They now live in `com.javaprep.concurrency.practice` as three self-checking programs.

This module already had correct versions of these topics (`solutions/DiningPhilosophers`, `solutions/ProducerConsumerVariants`, `demos/ThreadBasicsDemo`), so the port keeps the **original designs** and treats them as a code review. Each program reproduces the original logic with the `Thread.sleep` timing and printing removed, forces each bug to happen deterministically, proves it with a `Check` line, and then shows the fix. `PracticeReviewTest` runs all three, and every program was run under load to make sure it is not flaky.

| Program | Ported from |
|---|---|
| `ThreadStatesWalkthrough` | `thread_states/Main` |
| `PhilosophersReview` | `dining_philosophers/*` (Main, Table, Fork, Pair, Philosopher, StupidPhilosopher, ResourcePriorityAwarePhilosopher) |
| `ProducerConsumerReview` | `producer_consumer/basic/*` and `producer_consumer/advanced/*` |

## Bugs found, and where each is demonstrated

### thread_states/Main
| Bug | Why it matters | Shown in |
|---|---|---|
| States are reached with `sleep(500)` / `sleep(2000)` and guesses | On a slow or busy machine the printed state is wrong | §1 reaches all six states with latches + state polling |
| BLOCKED is never shown | It is the state behind most lock-contention incidents | §1 |
| `synchronized` on the String literal `"object"` | Literals are interned, so any other code locking on `"object"` shares the monitor | §2: unrelated code blocks our thread |
| Waits for "a notification" rather than a condition | A notify sent before `wait()` is lost, and the thread waits forever | §3 |

### dining_philosophers
| Bug | Why it matters | Shown in |
|---|---|---|
| `Table.java` does not compile (a dangling `.stream().` line) | The project never built | Port compiles with `-Xlint:all -Werror` |
| StupidPhilosopher deadlocks only *sometimes* | You can't demonstrate or test it | §1 forces it with a `CyclicBarrier` and detects it with `ThreadMXBean.findDeadlockedThreads()` |
| `Fork` uses `lock()`, and Main stops philosophers with `interrupt()` | `lock()` ignores interrupts, so deadlocked philosophers can never be stopped | §2; the port uses `lockInterruptibly()` |
| `Fork.release()` calls `unlock()` *then* `owner = null` | The next philosopher may already have set `owner`, which then gets wiped | Fixed in the port's `Fork` (clear, then unlock) |
| `Table.addNotLast` numbers forks `[1, 2, 2, 3, 4]` | Two forks are numbered 2, which breaks any "lower number first" strategy | §4 reproduces the original wiring |
| `visualiseStats()` runs right after `interrupt()`, with no `join()` | Stats are read while the threads are still running | §3 joins first |
| `Table` finds the last entry with `entrySet().toArray()[size-1]` plus an unchecked cast | O(n) and unchecked | Java 21 `SequencedMap.lastEntry()` |
| `Philosopher extends Thread` and overrides `equals`/`hashCode` using mutable state | Mutable `equals` on a map key; `equals` compares `AtomicInteger`s with `==` | Port uses names as keys |

### producer_consumer/basic
| Bug | Shown in |
|---|---|
| `queue.size() <= maxSize` lets the queue hold maxSize + 1 | §1: maxSize 3, holds 4 |
| Prints "Producing value: n" but adds n + 1 | §1: printed 0..3, added 1..4 |
| `if (…) wait()` instead of `while` | Fixed in §5 (`FixedMonitorBuffer`) |
| `Thread.sleep(500)` *inside* `synchronized` | Holds the lock while sleeping; removed |
| Consumer loops `while (producer.isRunning())` | §2: the producer finishes first, and its 3 items are never consumed |
| Consumer can `poll()` null after the producer stops | Fix drains until `closed && empty` |

### producer_consumer/advanced
| Bug | Shown in |
|---|---|
| `Buffer.put` returns false when full ("TODO here we lose value"), and a failed put burns a cycle | §3: 5 cycles but only 3 values produced |
| `isFull` / `isEmpty` are written but never read, and `isEmpty` never goes back to false | §3 |
| An empty buffer throws `NoSuchElementException`, which the consumer catches in a busy-poll loop | §3; the fix blocks with `take()` |
| `isRunning` is false until the producer's `run()` starts | §4: a consumer that checks first exits immediately |
| Items left in the buffer when the producer stops are abandoned | §4 |

## The fixes, in one line each
* Lock on a **private final Object**, never on a String literal or a boxed value.
* Wait for a **condition** in a `while` loop; never wait for "a notification".
* Make anything that must be cancellable use `lockInterruptibly()` or `tryLock(timeout)`.
* Break the circular wait: one philosopher takes forks in reverse, or all take the lower-numbered fork first.
* Producer–consumer: use a `BlockingQueue` (`put` blocks when full, `take` when empty), and stop with **one poison pill per consumer**.

⬅️ [Module README](../README.md)
