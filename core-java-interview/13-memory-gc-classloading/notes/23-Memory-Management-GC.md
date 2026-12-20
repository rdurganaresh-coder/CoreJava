# 23 — Memory Management, Garbage Collection, References, Leaks, Tuning

## 1. Reachability: what "garbage" means
An object is garbage when it's unreachable from the **GC roots**:
* local variables and operand stacks of live threads' frames,
* static fields of loaded classes,
* JNI references, monitors held, the JVM's internal references (system class loader, interned strings, …).

Reference cycles are **not** a problem (unlike reference counting): two objects pointing at each other but unreachable from roots are both collected.

## 2. Collection algorithms

| Algorithm | How | Pros / cons |
|---|---|---|
| **Mark–sweep** | mark reachable objects, sweep the rest into free lists | no copying; fragmentation |
| **Mark–compact** | mark, then slide live objects together | no fragmentation; moving objects is expensive |
| **Copying (scavenge)** | copy live objects from "from-space" to "to-space"; everything left is garbage | cost ∝ *live* objects (great when most die), needs spare space; bump-pointer allocation |
| **Generational** | young generation collected often with copying; survivors promoted to old | exploits the weak generational hypothesis |
| **Concurrent / region-based** | mark (and move) while the application runs, with barriers | short pauses, more CPU and memory overhead |

`src/main/java/.../MyMiniGC.java` implements mark–sweep, a copying collector and generational promotion on a simulated heap.

## 3. The generational heap (HotSpot)
```
 ┌─────────────── Young ───────────────┐┌────────── Old (Tenured) ──────────┐
 │  Eden          │ S0 (from) │ S1 (to) ││                                    │
 └────────────────┴───────────┴─────────┘└────────────────────────────────────┘
 new objects → Eden (bump-pointer allocation inside a per-thread TLAB: no locking)
 Minor GC: live objects in Eden + from-survivor are copied to to-survivor; age++ ; survivors swap roles
 age ≥ MaxTenuringThreshold (≤ 15, adaptive) or survivor overflow → promoted to Old
 Large objects (G1: ≥ half a region, "humongous") go straight to the old generation
 Old fills up → major / mixed / full collection
```
**Card table + write barrier**: to collect young without scanning the whole old generation, every reference store from old to young marks a "dirty card"; minor GC scans only dirty cards (G1 uses remembered sets per region).

## 4. The collectors

| GC | Design | Pauses | When |
|---|---|---|---|
| Serial | single-threaded, stop-the-world, copying young + mark-compact old | long on big heaps | small containers, client apps |
| Parallel | multi-threaded STW, same algorithms | short-ish, throughput-optimised | batch jobs |
| **G1** (default) | heap split into ~2048 equal **regions**; young/old are sets of regions; concurrent marking; **mixed** collections evacuate the regions with the most garbage first ("garbage first") within a pause-time goal (`-XX:MaxGCPauseMillis=200`) | tens of ms | general purpose; **default everywhere since JDK 27** |
| **ZGC** | concurrent marking *and relocation* using **coloured pointers** + **load barriers**; generational since JDK 21, default mode since 23 | < 1 ms, independent of heap size (up to 16 TB) | latency-sensitive, large heaps |
| Shenandoah | concurrent compaction with forwarding pointers (Brooks/LRB barriers); generational in JDK 25 | < 10 ms | low latency (Red Hat builds) |
| Epsilon | allocates, never collects | none | benchmarks, short-lived tools |

Removed: CMS (JDK 14), whose fragmentation and concurrent-mode failures made it fragile.

**Phases of a G1 cycle:** young collections (STW evacuation) → when old occupancy passes `InitiatingHeapOccupancyPercent`, concurrent marking (initial mark piggybacks on a young pause, concurrent mark, remark, cleanup) → mixed collections → (rarely) a full GC if evacuation fails.

## 5. Java reference types

| Type | Cleared when | Use |
|---|---|---|
| **Strong** | never while reachable | normal references |
| **Soft** (`SoftReference`) | only when memory is tight (before `OutOfMemoryError`) | memory-sensitive caches (but unpredictable: prefer a bounded cache like Caffeine) |
| **Weak** (`WeakReference`) | at the next GC once only weakly reachable | canonicalising maps, listeners, `WeakHashMap` (weak **keys**), `ThreadLocalMap` entries |
| **Phantom** (`PhantomReference`) | after finalisation; `get()` always returns null; enqueued so you know the object is gone | post-mortem cleanup of native resources (`Cleaner` is built on it) |

`ReferenceQueue` lets you learn when a reference was cleared. **`Cleaner`** (JDK 9) is the modern replacement for `finalize()`:
```java
private static final Cleaner CLEANER = Cleaner.create();
private final Cleaner.Cleanable cleanable;
NativeBuffer(long size) {
    long address = allocateNative(size);
    cleanable = CLEANER.register(this, () -> freeNative(address));   // the action must NOT capture 'this'
}
public void close() { cleanable.clean(); }                            // explicit close; Cleaner is only the safety net
```

## 6. Memory leaks in a garbage-collected language
A leak is an object that's still **reachable** but no longer **needed**. Classic causes:
1. Static collections that grow forever (caches without eviction, registries).
2. Listeners and callbacks never unregistered.
3. `ThreadLocal` values in pooled threads never removed.
4. Non-static inner classes or lambdas capturing a large outer object.
5. Mutable keys in hash maps (the entry becomes unreachable through lookups but stays in the table).
6. Unclosed resources (streams, connections), and direct buffers.
7. Class-loader leaks on application redeploy (a single reference from a JDK or static class to an app object pins the whole class loader and all its classes in metaspace).
8. `String.intern()` abuse, huge `substring`s before 7u6, obsolete references in your own array-backed structures (the `pop()` that doesn't null out the slot).

**Diagnosing:** heap usage that keeps rising after full GCs; `jcmd <pid> GC.class_histogram`; heap dump (`jcmd <pid> GC.heap_dump file.hprof`, or `-XX:+HeapDumpOnOutOfMemoryError`), analysed in Eclipse MAT ("Leak Suspects", dominator tree, paths to GC roots); JFR's Old Object Sample event.

## 7. `OutOfMemoryError` flavours
| Message | Cause | Fix |
|---|---|---|
| `Java heap space` | heap too small or a leak | heap dump; size the heap; fix the leak |
| `GC overhead limit exceeded` | > 98% of time in GC recovering < 2% (Parallel GC) | as above |
| `Metaspace` | too many classes (dynamic proxies, class-loader leaks) | fix the leak; `MaxMetaspaceSize` |
| `Direct buffer memory` | direct `ByteBuffer`s not released | `MaxDirectMemorySize`; reuse buffers |
| `unable to create native thread` | OS thread or memory limits | fewer threads (virtual threads), `ulimit`, `-Xss` |
| `Requested array size exceeds VM limit` | array > ~`Integer.MAX_VALUE - 8` | — |

## 8. Tuning checklist (in order)
1. **Measure first**: GC logs (`-Xlog:gc*:file=gc.log:time,uptime`), JFR, latency percentiles. Most problems are allocation rate or a leak, not GC flags.
2. Set heap size: `-Xms` = `-Xmx` for servers (no resizing), or in containers `-XX:MaxRAMPercentage=75`.
3. Pick the collector: G1 (default) for balance, ZGC for low latency, Parallel for throughput batch.
4. Set a goal, not knobs: `-XX:MaxGCPauseMillis` for G1.
5. Reduce allocation: avoid boxing, reuse buffers, size collections, stream large data instead of loading it.
6. Make sure there's no `System.gc()` (or use `-XX:+DisableExplicitGC`).

**Escape analysis**: C2 can allocate non-escaping objects on the stack or eliminate them entirely (scalar replacement); small short-lived objects are often free.

## 9. Interview questions
1. **How does GC decide what to collect?** Reachability from GC roots, not reference counts.
2. **Minor vs major vs full GC?** Young only; old (or mixed in G1); the whole heap, usually STW and compacting.
3. **Why generational?** Most objects die young; copying collection of a small young generation costs time proportional to the few survivors.
4. **Explain G1 in two minutes.** Regions, concurrent marking, mixed evacuations prioritised by garbage, pause-time target, remembered sets.
5. **How does ZGC achieve sub-millisecond pauses?** Concurrent relocation; load barriers fix references on access using coloured pointers; pauses only scan roots.
6. **Soft vs weak vs phantom references?** Cleared under memory pressure / at the next GC / post-mortem notification only.
7. **Can Java have memory leaks? Give examples.** Yes: reachable-but-unused objects (static maps, listeners, ThreadLocals, class loaders).
8. **What does `System.gc()` do?** It *suggests* a full GC; the JVM may ignore it (`-XX:+DisableExplicitGC`).
9. **What's a TLAB?** A thread-local allocation buffer in Eden: allocation is a pointer bump without synchronisation.
10. **What is stop-the-world?** All application threads are paused at a safepoint while the GC (or another VM operation) works.

▶ Run: [`ReferencesGcDemo`](../src/main/java/com/javaprep/memorygcclassloading/ReferencesGcDemo.java) · [`MemoryLeaksDemo`](../src/main/java/com/javaprep/memorygcclassloading/MemoryLeaksDemo.java) · [`MyMiniGC`](../src/main/java/com/javaprep/memorygcclassloading/MyMiniGC.java)

➡️ Next: [24 — Class Loading & Modules](24-ClassLoading-Modules.md)
