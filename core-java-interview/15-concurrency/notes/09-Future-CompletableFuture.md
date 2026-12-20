# 09 — Callable, Future, FutureTask and CompletableFuture (Every Method)

## 1. `Callable` vs `Runnable`
| | `Runnable` | `Callable<V>` |
|---|---|---|
| Method | `void run()` | `V call() throws Exception` |
| Returns a value | ❌ | ✅ |
| Checked exceptions | ❌ | ✅ |
| Accepted by | `Thread`, `execute`, `submit` | `submit`, `invokeAll`, `invokeAny`, `FutureTask` |

## 2. `Future<V>`
| Method | Description |
|---|---|
| `V get()` | block until done; throws `ExecutionException` (cause = the task's exception), `CancellationException`, `InterruptedException` |
| `V get(timeout, unit)` | plus `TimeoutException` (the task keeps running) |
| `boolean cancel(boolean mayInterruptIfRunning)` | `false` if already completed; `true` interrupts a running task (cooperatively) |
| `boolean isDone()` | completed normally, exceptionally, or cancelled |
| `boolean isCancelled()` | |
| `V resultNow()` (19) | result if completed normally, else `IllegalStateException`; never blocks |
| `Throwable exceptionNow()` (19) | the exception if failed |
| `Future.State state()` (19) | `RUNNING`, `SUCCESS`, `FAILED`, `CANCELLED` |

**Future's limits:** you can only *block* to get the result. There's no callback, no chaining, no combining, and no way to complete it manually. `CompletableFuture` fixes all four.

## 3. `FutureTask` internals
```java
private volatile int state;
NEW = 0, COMPLETING = 1, NORMAL = 2, EXCEPTIONAL = 3, CANCELLED = 4, INTERRUPTING = 5, INTERRUPTED = 6
private Callable<V> callable;  private Object outcome;  private volatile Thread runner;  private volatile WaitNode waiters;
```
```mermaid
stateDiagram-v2
    NEW --> COMPLETING : call() returned / threw
    COMPLETING --> NORMAL : outcome = result
    COMPLETING --> EXCEPTIONAL : outcome = throwable
    NEW --> CANCELLED : cancel(false)
    NEW --> INTERRUPTING : cancel(true)
    INTERRUPTING --> INTERRUPTED : runner.interrupt()
```
* `run()` CASes `runner` from null to the current thread, so the task runs at most once.
* `get()` pushes a `WaitNode` onto a **Treiber stack** (`waiters`) and **parks**; `finishCompletion()` pops every node and unparks it.
* `outcome` is a plain field, published by the ordered write of the volatile `state`. That's piggybacking on happens-before.

## 4. `CompletableFuture<T>`: an asynchronous pipeline
`CompletableFuture` implements `Future` **and** `CompletionStage` (about 60 methods). The core idea: **register what happens next, instead of blocking.**

```mermaid
flowchart LR
    A["supplyAsync(fetchUser)"] --> B["thenCompose(u → fetchOrders(u))"]
    C["supplyAsync(fetchRates)"] --> D
    B --> D["thenCombine(rates, price)"]
    D --> E["orTimeout(2s)"]
    E --> F["exceptionally(ex → fallback)"]
    F --> G["thenAccept(render)"]
```

### Creating
| Method | Description |
|---|---|
| `new CompletableFuture<>()` + `complete(v)` / `completeExceptionally(ex)` | manual (adapting callback APIs) |
| `supplyAsync(Supplier)` / `supplyAsync(Supplier, Executor)` | value-returning async task |
| `runAsync(Runnable)` / `runAsync(Runnable, Executor)` | `CompletableFuture<Void>` |
| `completedFuture(v)`, `failedFuture(ex)` (9), `completedStage(v)`, `failedStage(ex)` (9) | already done |
| `allOf(cfs...)` | `CompletableFuture<Void>` that completes when **all** complete (exceptionally if any failed) |
| `anyOf(cfs...)` | completes with the **first** one to finish (result or exception), as `Object` |

### Transforming (one input)
| Method | Function | Like |
|---|---|---|
| `thenApply(T → U)` | transform the result | `map` |
| `thenAccept(T → void)` | consume | `forEach` |
| `thenRun(() → void)` | run after, ignoring the result | |
| `thenCompose(T → CompletionStage<U>)` | chain another **async** call without nesting `CF<CF<U>>` | `flatMap` |

### Combining (two inputs)
| Method | Description |
|---|---|
| `thenCombine(other, (T, U) → V)` | both done → combine |
| `thenAcceptBoth(other, (T, U) → void)` | both done → consume |
| `runAfterBoth(other, Runnable)` | |
| `applyToEither(other, T → U)` | the **first** of the two → transform |
| `acceptEither(other, T → void)` / `runAfterEither(other, r)` | |

### Errors
| Method | Called when | Can recover? |
|---|---|---|
| `exceptionally(ex → T)` | only on failure | ✅ returns a replacement value |
| `exceptionallyCompose(ex → CompletionStage<T>)` (12) | failure | ✅ async fallback |
| `handle((T, ex) → U)` | **always** (one of the two args is null) | ✅ maps both outcomes |
| `whenComplete((T, ex) → void)` | always | ❌ just observes; the result or exception passes through |

⚠️ In dependent stages, exceptions arrive **wrapped in `CompletionException`**: unwrap with `ex.getCause()`. `join()` throws an unchecked `CompletionException`; `get()` throws a checked `ExecutionException`.

### Timeouts and delays (Java 9)
| Method | Description |
|---|---|
| `orTimeout(t, unit)` | complete exceptionally with `TimeoutException` if not done in time |
| `completeOnTimeout(value, t, unit)` | complete with a default value on time-out |
| `CompletableFuture.delayedExecutor(t, unit[, executor])` | an Executor that runs tasks after a delay |
| `completeAsync(supplier[, executor])` | complete this future asynchronously |

> Neither time-out **cancels** or interrupts the underlying work. It keeps running. Cancellation (`cancel(true)`) doesn't interrupt the computation either: CompletableFuture has no link to the thread running it.

### Getting results and inspecting
`join()`, `get()`, `get(t, u)`, `getNow(default)`, `resultNow()` (19), `exceptionNow()` (19), `state()` (19), `isDone()`, `isCompletedExceptionally()`, `isCancelled()`, `getNumberOfDependents()`, `obtrudeValue(v)` / `obtrudeException(ex)` (force-overwrite: avoid), `copy()` (9), `minimalCompletionStage()` (9), `toCompletableFuture()`, `newIncompleteFuture()` (9, for subclasses), `defaultExecutor()` (9).

### Async variants and which thread runs what
Every `thenX` has `thenXAsync(fn)` and `thenXAsync(fn, executor)` forms.
| Form | Runs `fn` on… |
|---|---|
| `thenApply(fn)` | **whichever thread completes the previous stage**, or the **calling** thread if it's already complete at registration time |
| `thenApplyAsync(fn)` | `ForkJoinPool.commonPool()` (or a new thread per task if the common pool's parallelism is 1) |
| `thenApplyAsync(fn, exec)` | your executor. **Recommended for I/O**, so you don't block the common pool |

### Internals
```java
volatile Object result;        // null = incomplete; AltResult(null / exception) wraps null values and failures
volatile Completion stack;     // Treiber stack of dependent actions (UniApply, BiApply, OrApply, …)
```
* Registering a dependent: if `result != null`, run it now; otherwise push a Completion onto `stack` (CAS).
* `complete(v)`: CAS `result` from null to v (so only the first completion wins), then **`postComplete()`**, which pops and fires the dependents. To avoid deep recursion it fires them in a loop, pushing nested dependents onto the current stack.
* `get()` / `join()` push a `Signaller` Completion and park, like FutureTask.

## 5. Patterns
```java
// fan-out / fan-in with a dedicated executor and per-call time-outs
ExecutorService io = Executors.newVirtualThreadPerTaskExecutor();
List<CompletableFuture<Price>> calls = vendors.stream()
        .map(v -> CompletableFuture.supplyAsync(() -> v.quote(item), io)
                                   .completeOnTimeout(Price.UNAVAILABLE, 800, TimeUnit.MILLISECONDS))
        .toList();
CompletableFuture<List<Price>> all = CompletableFuture.allOf(calls.toArray(CompletableFuture[]::new))
        .thenApply(v -> calls.stream().map(CompletableFuture::join).toList());

// retry with backoff
CompletableFuture<T> retry(Supplier<CompletableFuture<T>> op, int attempts) {
    return op.get().exceptionallyCompose(ex -> attempts <= 1 ? CompletableFuture.failedFuture(ex)
            : CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(100, TimeUnit.MILLISECONDS))
                               .thenCompose(x -> retry(op, attempts - 1)));
}
```

## 6. CompletableFuture vs virtual threads plus structured concurrency
With virtual threads, **plain blocking code** (`var u = fetchUser(); var o = fetchOrders(u);`) is cheap again, and `StructuredTaskScope` ([chapter 15](15-Structured-Concurrency.md)) gives fan-out with proper cancellation and readable stack traces. CompletableFuture remains useful for callback-based APIs, for composing truly asynchronous sources, and in reactive-style code.

▶️ Code: [`src/demos/CompletableFutureDemo.java`](../src/main/java/com/javaprep/concurrency/demos/CompletableFutureDemo.java). Build-your-own: [`src/custom/MyFutures.java`](../src/main/java/com/javaprep/concurrency/custom/MyFutures.java)
➡️ Next: [10 — Synchronizers](10-Synchronizers.md)
