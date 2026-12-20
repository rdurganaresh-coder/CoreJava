# fork-and-join-examples: ported and fixed

Source: `fork-and-join-examples` (logicbig.com, package `com.logicbig.example`). There are seven files, all solving one problem: the factorials of 3..19, with `RecursiveTask`, `RecursiveAction`, a `Spliterator` and three `CountedCompleter` styles. They now live in `com.javaprep.concurrency.forkjoin.ForkJoinExamples`. Each version is checked against a plain sequential loop (sum = 128425485935180310), and `PortedExamplesTest` runs it.

This module's `demos/ForkJoinDemo` already covers work stealing and `RecursiveTask`. What's new here is **`CountedCompleter`** (three styles) and **splitting with a `Spliterator`**.

| Original | Now (`ForkJoinExamples`) |
|---|---|
| `CalcUtil` | `factorial()`, §0 |
| `RecursiveTaskExample` | `SumTask`, §1 |
| `RecursiveActionExample` | `FillTask`, §2 |
| `RecursiveActionSpliteratorExample` | `SpliteratorTask`, §3 |
| `CountedCompleterExample` | `CountingCompleter`, §4 |
| `CountedCompleterExample2` | `SumCompleter`, §5 |
| `CountedCompleterExample3` | `ChunkCompleter`, §6 |

## Bugs fixed

| Where | Bug | Effect | Fix |
|---|---|---|---|
| `RecursiveActionExample`, `RecursiveActionSpliteratorExample` | Fork a subtask, compute the rest, and **never `join()`** | A `RecursiveAction` is done when its own `compute()` returns, so `invoke()` returns while forked work is still running. Measured on the original pattern: `invoke()` returned with **4 of 17** factorials done (16 of 17 with 4 threads). Common-pool threads are daemons, so `main` can exit and lose output. | `invokeAll(left, right)` in `FillTask`; `SpliteratorTask` joins every task it forked |
| `RecursiveActionSpliteratorExample` | `new FactorialTask(spliterator.trySplit())` with no null check | `trySplit()` may return null (it always does for many I/O-backed or unknown-size spliterators): NPE | Split only while `trySplit() != null`, otherwise process sequentially. §3 checks a spliterator that never splits |
| `CountedCompleterExample` | `onCompletion` prints only when `caller == this`, with that task's own `numberCalculated` | Only the leaves report, the root never prints, and no total is ever produced | The total is kept in a shared `AtomicInteger`; the root (`getCompleter() == null`) reports it once, and `getRawResult()` returns it |
| `CountedCompleterExample2/3` | `getAndAccumulate` on the shared `AtomicReference` for **every** factorial | One CAS per element, so contention grows with the input | Sum locally in each leaf, then one `accumulateAndGet` per leaf |
| `CountedCompleterExample2`, `RecursiveActionExample` | `this.compute()` recursion after mutating `integerList` | Works, but recursion depth grows with the input size | A `while` loop |
| all | `private static int SEQUENTIAL_THRESHOLD` | A mutable shared "constant" | `static final int THRESHOLD` |
| all | `System.out.printf` and `Thread.sleep(500)` inside tasks | `println` takes a lock, which serialises the workers; 17 × 500 ms of sleeping hides the real cost | Results go into collections that are then checked; nothing prints or sleeps inside a task |

## How the three CountedCompleter styles differ
* **Two children + `tryComplete()`** (§4): `addToPendingCount(2)`, fork both halves, then call `tryComplete()`. A task completes after its own `tryComplete()` **and** all its children have completed: pending 2 → 1 → 0, and the last child's completion completes the parent.
* **Fork one, keep one** (§5): `addToPendingCount(1)` per fork, and keep splitting the half you kept. Leaves call `propagateCompletion()`, which completes the parents without calling `onCompletion`.
* **Fixed-size chunks** (§6): peel off `THRESHOLD`-sized chunks in a loop, forking each one. Good when the work per element is uniform.

Unlike `RecursiveTask.join()`, a `CountedCompleter` never blocks a worker waiting for its children. Completion is pushed up the tree, which is why the JDK's parallel streams use it internally.

⬅️ [Module README](../README.md)
