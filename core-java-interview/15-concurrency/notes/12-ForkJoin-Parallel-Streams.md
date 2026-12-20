# 12 — Fork/Join Framework, Work Stealing and Parallel Streams

## 1. Divide and conquer
```java
class SumTask extends RecursiveTask<Long> {
    static final int THRESHOLD = 10_000;
    final long[] a; final int lo, hi;
    SumTask(long[] a, int lo, int hi) { this.a = a; this.lo = lo; this.hi = hi; }
    @Override protected Long compute() {
        if (hi - lo <= THRESHOLD) { long s = 0; for (int i = lo; i < hi; i++) s += a[i]; return s; }  // small → sequential
        int mid = (lo + hi) >>> 1;
        SumTask left = new SumTask(a, lo, mid), right = new SumTask(a, mid, hi);
        left.fork();                          // push onto THIS worker's deque (another worker may steal it)
        long r = right.compute();             // do the other half ourselves
        return left.join() + r;               // join: if not stolen, pop it and run it locally
    }
}
long total = ForkJoinPool.commonPool().invoke(new SumTask(arr, 0, arr.length));
```
**Idiom:** fork one half, compute the other directly, then join. `invokeAll(left, right)` is the equivalent. Forking both and joining both wastes the current thread.

## 2. Work stealing
```
 Worker 1 deque            Worker 2 deque            Worker 3 deque (empty)
 ┌───┬───┬───┬───┐         ┌───┬───┐                 ┌───┐
 │ t1│ t2│ t3│ t4│◄─push/pop (LIFO, owner)            │   │
 └───┴───┴───┴───┘         └───┴───┘                 └───┘
   ▲ steal (FIFO, from the base) ◄────────────────── Worker 3 steals the OLDEST task (t1)
```
* Each worker owns a **deque**. It pushes and pops at the **top** (LIFO), which keeps it cache-hot and works depth-first.
* Idle workers **steal from the base** (FIFO) of a random victim. The oldest tasks are the **biggest** chunks of a divide-and-conquer tree, so one steal gets a lot of work.
* Owner operations are nearly contention-free. Only steals CAS the base.
* `join()` on an unfinished task doesn't just block. The worker **helps**: it runs other tasks from its own deque, or steals from the thread that stole its task ("helping" / "tryCompensate"). Fork/join therefore doesn't deadlock even when every thread is joining.

## 3. API
| Class / method | Description |
|---|---|
| `RecursiveTask<V>.compute()` | returns a value |
| `RecursiveAction.compute()` | void |
| `CountedCompleter<T>` | completion-based tasks, no blocking joins (used by parallel streams) |
| `fork()` / `join()` / `invoke()` / `invokeAll(t1, t2)` / `invokeAll(Collection)` | |
| `isDone()`, `getRawResult()`, `isCompletedAbnormally()`, `getException()`, `quietlyJoin()` | |
| `ForkJoinPool(parallelism)` / `commonPool()` | |
| `pool.invoke(task)` (blocking), `pool.submit(task)` (Future), `pool.execute(task)` | |
| `getParallelism()`, `getPoolSize()`, `getStealCount()`, `getQueuedTaskCount()`, `getActiveThreadCount()` | monitoring |
| `ForkJoinPool.managedBlock(ManagedBlocker)` | tell the pool you're about to block, so it can add a compensating thread |

### The common pool
* `ForkJoinPool.commonPool()` has **parallelism = available processors − 1** (the calling thread also helps). Override with `-Djava.util.concurrent.ForkJoinPool.common.parallelism=N`.
* It's shared by **parallel streams**, `CompletableFuture.*Async` without an executor, and `Arrays.parallelSort`.
* ⚠️ **Never block** (I/O, sleep, locks) in common-pool tasks: you starve every other user of the pool in the JVM.

## 4. Parallel streams
```java
long count = list.parallelStream().filter(x -> expensive(x)).count();
```
| Good fit | Poor fit |
|---|---|
| large N, or expensive per-element work (N × Q is big) | small collections: splitting overhead dominates |
| sources that split well: `ArrayList`, arrays, `IntStream.range`, `HashSet` | `LinkedList`, `Stream.iterate`, I/O-based sources |
| stateless, non-interfering lambdas | shared mutable state (`list.add` inside `forEach` is a data race) |
| associative reductions (`sum`, `reduce` with an identity) | order-dependent operations (`limit`, `findFirst`, `forEachOrdered` on ordered streams) |

```java
// ❌ data race
List<Integer> out = new ArrayList<>(); nums.parallelStream().forEach(out::add);
// ✅ let the framework accumulate per thread and merge
List<Integer> out = nums.parallelStream().toList();
```
To run a parallel stream in a **custom pool**, submit it from inside that pool: `myPool.submit(() -> list.parallelStream()...).get()`. That's an implementation detail that has worked for years, but isn't specified.

## 5. Performance rules of thumb
* The **threshold** matters. Aim for leaf tasks of roughly 1k–10k simple operations, and measure with JMH.
* Avoid allocating huge numbers of tiny tasks.
* `NQ model` (Brian Goetz): parallelism pays off roughly when N (elements) × Q (cost per element) > 10,000.

▶️ Code: [`src/demos/ForkJoinDemo.java`](../src/main/java/com/javaprep/concurrency/demos/ForkJoinDemo.java). Build-your-own: [`src/custom/MyForkJoinPool.java`](../src/main/java/com/javaprep/concurrency/custom/MyForkJoinPool.java)
➡️ Next: [13 — ThreadLocal & ScopedValue](13-ThreadLocal-ScopedValue.md)
