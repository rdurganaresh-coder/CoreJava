# 02 — The Thread API: Every Method, Interrupts, Daemons, Builders

## 1. Six ways to create and run a thread

```java
// 1. Subclass Thread (avoid: couples the task to the thread, and uses up inheritance)
class Worker extends Thread { public void run() { System.out.println("hi"); } }
new Worker().start();

// 2. Runnable (task) + Thread (worker)
new Thread(() -> System.out.println("hi"), "worker-1").start();

// 3. Callable + ExecutorService (return value / checked exception)  ← preferred for platform threads
try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
    Future<Integer> f = pool.submit(() -> 42);
    System.out.println(f.get());
}

// 4. Java 21 Thread.Builder (platform or virtual)
Thread t = Thread.ofPlatform().name("io-", 0).daemon(true).start(() -> work());
Thread v = Thread.ofVirtual().name("vt-", 0).start(() -> work());
Thread.startVirtualThread(() -> work());

// 5. Virtual thread per task executor (Java 21)
try (var exec = Executors.newVirtualThreadPerTaskExecutor()) { exec.submit(() -> work()); }

// 6. CompletableFuture
CompletableFuture.supplyAsync(() -> compute()).thenAccept(System.out::println);
```

### `start()` vs `run()`
| `t.start()` | `t.run()` |
|---|---|
| creates a **new** thread, which then calls `run()` | just a normal method call **on the current thread** |
| can be called only once → second call throws `IllegalThreadStateException` | can be called many times |

## 2. Complete `Thread` method reference

### Lifecycle
| Method | Description |
|---|---|
| `void start()` | start the thread (NEW → RUNNABLE). Throws `IllegalThreadStateException` if already started |
| `void run()` | the body; calling it directly doesn't start a thread |
| `void join()` / `join(long ms)` / `join(Duration)` (19) | wait for this thread to finish. `join()` is implemented with `wait()` on the Thread object for platform threads |
| `boolean join(Duration)` | (19) returns `true` if the thread terminated |
| `boolean isAlive()` | started and not yet terminated |
| `Thread.State getState()` | NEW, RUNNABLE, BLOCKED, WAITING, TIMED_WAITING, TERMINATED |

### Sleeping and yielding (static, act on the *current* thread)
| Method | Description |
|---|---|
| `Thread.sleep(long ms)` / `sleep(ms, nanos)` / `sleep(Duration)` (19) | TIMED_WAITING; **does not release monitors**; throws `InterruptedException` |
| `Thread.yield()` | hint that the thread is willing to give up the CPU; often a no-op. On a virtual thread it may let another virtual thread run |
| `Thread.onSpinWait()` (9) | hint inside busy-wait loops; maps to the x86 `PAUSE` instruction |
| `Thread.currentThread()` | the thread executing this code |

### Interruption
| Method | Description |
|---|---|
| `void interrupt()` | sets the target's interrupt **flag**; if it is blocked in `sleep`/`wait`/`join`/a blocking queue/`lockInterruptibly`, that call throws `InterruptedException` **and the flag is cleared** |
| `boolean isInterrupted()` | reads the flag **without clearing** it |
| `static boolean interrupted()` | reads **and clears** the current thread's flag |

### Identity and properties
| Method | Description |
|---|---|
| `getName()` / `setName()` | default names `Thread-0`, `Thread-1`…; virtual threads have an empty name by default |
| `threadId()` (19) | unique id (`getId()` is deprecated: it isn't final, so a subclass could override it) |
| `getPriority()` / `setPriority(1..10)` | hint only; ignored for virtual threads (always `NORM_PRIORITY`) |
| `isDaemon()` / `setDaemon(boolean)` | set **before** `start()`. The JVM exits when only daemon threads remain. Virtual threads are always daemon |
| `isVirtual()` (21) | virtual or platform |
| `getThreadGroup()` | legacy; virtual threads all belong to one "VirtualThreads" group |
| `getContextClassLoader()` / `setContextClassLoader()` | used by frameworks |
| `getStackTrace()`, `Thread.getAllStackTraces()`, `Thread.dumpStack()` | diagnostics |
| `holdsLock(Object)` (static) | does the current thread hold this monitor? |

### Exception handling
| Method | Description |
|---|---|
| `setUncaughtExceptionHandler(h)` | per-thread handler for exceptions that escape `run()` |
| `Thread.setDefaultUncaughtExceptionHandler(h)` | JVM-wide fallback |
| order of lookup | thread's handler → its ThreadGroup's `uncaughtException` → the default handler → print the stack trace to stderr |

### Builders (Java 21)
```java
Thread.Builder.OfPlatform pb = Thread.ofPlatform().name("worker-", 1).daemon(false).priority(5).stackSize(512 * 1024);
Thread.Builder.OfVirtual  vb = Thread.ofVirtual().name("req-", 1).inheritInheritableThreadLocals(false);
Thread t1 = pb.unstarted(task);    // NEW
Thread t2 = vb.start(task);        // started
ThreadFactory tf = vb.factory();   // plug into executors
```

### Removed or neutralised (never use)
`stop()`, `suspend()`, `resume()`, `countStackFrames()`, `destroy()`. `stop()` was inherently unsafe: it released all monitors mid-update, leaving objects corrupted. These methods now throw `UnsupportedOperationException` (since JDK 20), and some have been removed altogether in later releases. `Runtime.runFinalizersOnExit` is gone too.

## 3. Interrupts: cooperative cancellation in depth

Java has **no safe way to force-kill a thread**. Cancellation is a request (`interrupt()`) that the target must check and honour.

```mermaid
flowchart TD
    A["t.interrupt()"] --> B{"is t blocked in an<br/>interruptible call?"}
    B -- "sleep / wait / join /<br/>BlockingQueue.take / lockInterruptibly /<br/>Future.get / InterruptibleChannel" --> C["call throws InterruptedException<br/>(or ClosedByInterruptException)<br/>flag is CLEARED"]
    B -- "running code" --> D["flag set to true;<br/>code must check isInterrupted()"]
    B -- "synchronized / lock() / blocking socket read (old IO)" --> E["NOT interruptible:<br/>flag set, thread keeps waiting"]
```

### Correct patterns
```java
// 1. Loop that checks the flag
while (!Thread.currentThread().isInterrupted()) { doWork(); }

// 2. Catching InterruptedException: restore the flag or propagate. NEVER swallow it.
try { queue.take(); }
catch (InterruptedException e) {
    Thread.currentThread().interrupt();   // restore, so callers higher up the stack can see it
    return;                               // and stop
}

// 3. Better: declare it and let the caller decide
void process() throws InterruptedException { item = queue.take(); }
```
❌ `catch (InterruptedException e) {}` destroys the cancellation request; the thread pool's `shutdownNow()` then can't stop the task.

### `interrupted()` vs `isInterrupted()`
```java
Thread.currentThread().interrupt();
Thread.currentThread().isInterrupted(); // true  (flag stays set)
Thread.interrupted();                   // true  (and clears)
Thread.interrupted();                   // false
```

## 4. Daemon vs user threads
* The JVM exits when the **last non-daemon (user) thread** ends. Daemon threads are then abandoned mid-execution: `finally` blocks **don't run**.
* Use daemon threads for background housekeeping (cache cleaners, timers). Never use them for work that must complete, such as writing files.
* A thread inherits its daemon status from the thread that creates it. `main` is a user thread, and virtual threads are always daemon.

## 5. Exceptions in threads
An exception thrown inside `run()` **does not propagate** to the thread that called `start()`. It goes to the uncaught-exception handler, and the thread dies.
* With `executor.execute(r)`, an exception reaches the worker's uncaught handler and the worker thread is replaced.
* With `executor.submit(...)`, the exception is **captured in the Future**; you only see it by calling `future.get()` (wrapped in `ExecutionException`). Unobserved futures swallow errors silently, which is a classic production bug.

## 6. `ThreadGroup`
A legacy grouping mechanism. Most of its methods are deprecated or degraded. Don't design with it; use executors and structured concurrency for grouping and cancellation.

▶️ Code: [`src/demos/ThreadBasicsDemo.java`](../src/main/java/com/javaprep/concurrency/demos/ThreadBasicsDemo.java), [`src/demos/InterruptDemo.java`](../src/main/java/com/javaprep/concurrency/demos/InterruptDemo.java)
➡️ Next: [03 — synchronized, Monitors, wait/notify](03-Synchronized-Monitors-Wait-Notify.md)
