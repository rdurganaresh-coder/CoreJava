# 15 — Structured Concurrency (`StructuredTaskScope`)

## 1. The problem with unstructured concurrency
```java
Response handle() throws Exception {
    Future<User>  user  = executor.submit(() -> findUser());
    Future<Order> order = executor.submit(() -> fetchOrder());
    return new Response(user.get(), order.get());   // if findUser() fails, fetchOrder() keeps running (a leak);
}                                                    // if handle() is interrupted, the subtasks aren't cancelled
```
Nothing ties the subtasks' lifetimes to the parent. Failures don't cancel siblings, cancellation doesn't propagate, and thread dumps show unrelated threads.

**Structured concurrency:** subtasks live inside a **lexical scope**, the scope **can't finish until all subtasks finish**, and failure or cancellation follows the scope tree, just as structured programming did for `goto`.

## 2. History: one of the longest-running previews in Java
| JDK | JEP | Status / main change |
|---|---|---|
| 19, 20 | 428, 437 | incubator |
| 21 | 453 | preview: `fork` returns `Subtask`; subclasses `ShutdownOnFailure` / `ShutdownOnSuccess` |
| 22, 23, 24 | 462, 480, 499 | previews, unchanged |
| 25 | 505 | **redesign**: `StructuredTaskScope.open(...)` static factory plus a **`Joiner`** policy object; no public constructors |
| 26 | 525 | `Joiner.onTimeout()`; `allSuccessfulOrThrow()` returns a `List`; `anySuccessfulResultOrThrow` renamed `anySuccessfulOrThrow`; `join()` can be called again after an interrupt |
| 27 | 533 | 7th preview: exception handling tightened; `join()` failures surface as **`ExecutionException`** (earlier previews used `FailedException`) |
| 28 | 543 | **final**, with no API changes from JDK 27 (JDK 28 is due March 2027) |

## 3. The API (JDK 27 preview shape; final in 28)
```java
// default joiner: wait for all; if any subtask fails → cancel the others and make join() throw
Response handle() throws InterruptedException, ExecutionException {
    try (var scope = StructuredTaskScope.open()) {
        Subtask<User>  user  = scope.fork(() -> findUser());
        Subtask<Order> order = scope.fork(() -> fetchOrder());
        scope.join();                                  // waits; throws if a subtask failed
        return new Response(user.get(), order.get());  // both are guaranteed SUCCESS here
    }                                                  // close(): every forked thread is guaranteed to have finished
}

// race: first success wins, the losers are cancelled
String fastest = null;
try (var scope = StructuredTaskScope.open(Joiner.<String>anySuccessfulOrThrow())) {
    scope.fork(() -> queryMirrorA());
    scope.fork(() -> queryMirrorB());
    fastest = scope.join();                            // join() returns the joiner's result
}

// collect all results as a list
try (var scope = StructuredTaskScope.open(Joiner.<Integer>allSuccessfulOrThrow())) {
    for (int id : ids) scope.fork(() -> price(id));
    List<Integer> prices = scope.join();
}

// configuration: a timeout, a thread factory, a name
try (var scope = StructuredTaskScope.open(Joiner.awaitAll(),
                                          cfg -> cfg.withTimeout(Duration.ofSeconds(2)).withName("checkout"))) { … }
```
**Joiner factories:** `awaitAllSuccessfulOrThrow()` (the default), `allSuccessfulOrThrow()`, `anySuccessfulOrThrow()`, `awaitAll()`, `allUntil(Predicate<Subtask>)`. You can write your own Joiner by implementing `onFork`, `onComplete`, `onTimeout` and `result`.

**Subtask:** `state()` (`UNAVAILABLE`, `SUCCESS`, `FAILED`), `get()` (only valid after `join()` and only on SUCCESS), `exception()`.

## 4. Semantics that matter in interviews
1. **Owner confinement:** only the thread that opened the scope may call `fork`, `join` and `close`.
2. **Every subtask runs in a new thread**, by default a **virtual** thread.
3. **Cancellation:** when the Joiner decides the outcome (first failure for the default, first success for `anySuccessful…`), the scope is **cancelled**: unfinished subtasks are interrupted and no new forks start.
4. **`close()` waits** for every forked thread to finish, even after cancellation, so **no thread outlives the scope**.
5. **ScopedValue inheritance:** bindings that are active when the scope opens are visible in the subtasks, with no copying.
6. **Observability:** the JSON thread dump shows scopes as a tree, so you can see which subtasks belong to which request.

```mermaid
flowchart TD
    R["handle() opens scope"] --> F1["fork: findUser (virtual thread)"]
    R --> F2["fork: fetchOrder (virtual thread)"]
    F1 -- "throws" --> X["Joiner: failure → cancel scope"]
    X --> I["interrupt fetchOrder"]
    I --> J["join() throws; close() waits for both threads"]
```

## 5. Compared with the alternatives
| | ExecutorService + Future | CompletableFuture | StructuredTaskScope |
|---|---|---|---|
| Cancel siblings on failure | manual | manual | automatic |
| Parent cancellation propagates | ❌ | ❌ | ✅ (interrupting the owner cancels the scope) |
| Threads can outlive the caller | ✅ (leaks) | ✅ | ❌ never |
| Code style | blocking `get()` | callbacks / chains | blocking, sequential-looking |
| Stack traces / thread dumps | unrelated threads | fragmented | tree-shaped |

## 6. Production readiness
It's **preview in JDK 21–27** (`--enable-preview`) and **final in JDK 28**. On older JDKs, use `invokeAll`/`invokeAny`, or a small wrapper like the one in [`src/custom/MyStructuredConcurrency.java`](../src/main/java/com/javaprep/concurrency/custom/MyStructuredConcurrency.java), which re-implements the JDK 27 API shape (`open`, `fork`, `join`, `Joiner`, `Subtask`, timeouts, cancellation, ScopedValue inheritance) on Java 21 virtual threads and tests those semantics.

➡️ Next: [16 — Concurrency Problems: Deadlock, Livelock, Starvation](16-Concurrency-Problems.md)
