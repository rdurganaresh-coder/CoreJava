# 17 — Concurrency Design Patterns

| # | Pattern | Problem | Java building blocks |
|---|---|---|---|
| 1 | **Immutability** | shared state is hard | `final` fields, `record`, `List.copyOf`, persistent structures |
| 2 | **Thread confinement** | avoid sharing entirely | local variables, `ThreadLocal`, single-writer principle, event loops |
| 3 | **Guarded suspension** | wait until a condition holds | `while (!cond) wait()` / `Condition.await()` |
| 4 | **Balking** | do nothing if the object isn't in the right state | `if (!started.compareAndSet(false, true)) return;` |
| 5 | **Producer-consumer** | decouple rates, buffer work | `BlockingQueue` |
| 6 | **Thread pool / worker thread** | reuse threads, bound concurrency | `ThreadPoolExecutor` |
| 7 | **Future / promise** | a placeholder for a result | `Future`, `CompletableFuture` |
| 8 | **Read-write lock** | many readers, few writers | `ReentrantReadWriteLock`, `StampedLock` |
| 9 | **Two-phase termination** | shut down cleanly | interrupt flag + cleanup, `shutdown()` then `shutdownNow()`, poison pill |
| 10 | **Double-checked locking / lazy holder** | lazy initialisation | `volatile` + sync, holder class, `LazyConstant` (JDK 25+ preview) |
| 11 | **Copy-on-write** | readers never block | `CopyOnWriteArrayList`, `AtomicReference<ImmutableState>` |
| 12 | **Active object / actor** | serialise access with a mailbox | single-threaded executor per object, a queue plus a loop |
| 13 | **Scatter-gather / fan-out** | parallel sub-requests | `invokeAll`, `CompletableFuture.allOf`, `StructuredTaskScope` |
| 14 | **Pipeline** | stage-wise processing | queues between stages, `thenApply` chains, gatherers |
| 15 | **Bulkhead / limiter** | isolate failures, cap load | separate pools, `Semaphore`, rate limiters |
| 16 | **Monitor object** | encapsulate state plus lock | a class whose public methods are `synchronized` |

## Examples

### Immutability + `AtomicReference`: lock-free state updates
```java
record Config(Map<String, String> values, int version) {
    Config { values = Map.copyOf(values); }
}
final AtomicReference<Config> current = new AtomicReference<>(new Config(Map.of(), 0));
void put(String k, String v) {
    current.updateAndGet(c -> { var m = new HashMap<>(c.values()); m.put(k, v); return new Config(m, c.version() + 1); });
}
String get(String k) { return current.get().values().get(k); }   // readers: one volatile read, never blocked
```

### Balking
```java
private final AtomicBoolean started = new AtomicBoolean();
void start() { if (!started.compareAndSet(false, true)) return; /* only the first caller proceeds */ launch(); }
```

### Two-phase termination
```java
class Worker implements Runnable {
    public void run() {
        try {
            while (!Thread.currentThread().isInterrupted()) {
                Task t = queue.poll(1, TimeUnit.SECONDS);     // interruptible blocking
                if (t != null) t.execute();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();             // phase 1: termination requested
        } finally {
            flushAndClose();                                // phase 2: cleanup
        }
    }
}
```

### Poison pill
```java
static final Order POISON = new Order(-1);
// producer, at the end: for (int i = 0; i < consumers; i++) queue.put(POISON);
// consumer: while (true) { Order o = queue.take(); if (o == POISON) break; process(o); }
```

### Active object (an actor-like mailbox)
```java
class BankAccountActor {
    private final ExecutorService mailbox = Executors.newSingleThreadExecutor();
    private long balance;                                  // only ever touched by the mailbox thread → no locks
    CompletableFuture<Long> deposit(long amt) { return CompletableFuture.supplyAsync(() -> balance += amt, mailbox); }
}
```

### Memoizer (from *Java Concurrency in Practice*): a concurrent cache that computes each key once
```java
class Memoizer<A, V> {
    private final ConcurrentHashMap<A, Future<V>> cache = new ConcurrentHashMap<>();
    private final Function<A, V> fn;
    Memoizer(Function<A, V> fn) { this.fn = fn; }
    V compute(A arg) throws InterruptedException, ExecutionException {
        Future<V> f = cache.get(arg);
        if (f == null) {
            FutureTask<V> ft = new FutureTask<>(() -> fn.apply(arg));
            f = cache.putIfAbsent(arg, ft);       // only one thread installs a task for this key
            if (f == null) { f = ft; ft.run(); }  // that thread computes; the others wait on the same future
        }
        try { return f.get(); }
        catch (CancellationException e) { cache.remove(arg, f); throw e; }
    }
}
```
Full version with failure eviction: [`src/solutions/Memoizer.java`](../src/main/java/com/javaprep/concurrency/solutions/Memoizer.java).

### Bulkhead with a Semaphore (works with virtual threads)
```java
final Semaphore paymentsBulkhead = new Semaphore(20);
<T> T withBulkhead(Callable<T> call) throws Exception {
    if (!paymentsBulkhead.tryAcquire(100, TimeUnit.MILLISECONDS)) throw new RejectedExecutionException("payments saturated");
    try { return call.call(); } finally { paymentsBulkhead.release(); }
}
```

➡️ Next: [18 — Custom Implementations](18-Custom-Implementations.md)
