# 13 — ThreadLocal, InheritableThreadLocal and ScopedValue

## 1. `ThreadLocal<T>`: one value per thread
| Method | Description |
|---|---|
| `T get()` | this thread's value (calls `initialValue()` the first time) |
| `void set(T)` | |
| `void remove()` | delete this thread's entry. **Essential in thread pools** |
| `static <S> ThreadLocal<S> withInitial(Supplier<? extends S>)` | lazily initialised |
| `protected T initialValue()` | override (the old style) |

```java
private static final ThreadLocal<SimpleDateFormat> FMT =
        ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd"));   // SimpleDateFormat isn't thread-safe
String s = FMT.get().format(date);
```
Typical uses: per-thread caches of non-thread-safe objects, and request context (user, transaction, MDC logging ids) in thread-per-request servers.

## 2. Internals: the map lives in the **Thread**, not in the ThreadLocal
```
Thread T1                                     Thread T2
 └─ threadLocals: ThreadLocalMap               └─ threadLocals: ThreadLocalMap
     table: Entry[]  (open addressing)              table: Entry[]
      [3]  Entry(WeakRef→FMT,   value=sdf#1)          [3]  Entry(WeakRef→FMT,  value=sdf#2)
      [9]  Entry(WeakRef→USER,  value="ravi")
ThreadLocal object = just a KEY with a fixed hash (threadLocalHashCode)
```
| Detail | Value |
|---|---|
| Collision strategy | **open addressing with linear probing** (not chaining) |
| Hash | each ThreadLocal gets `nextHashCode += 0x61c88647` (the **golden-ratio / Fibonacci hashing** constant), which spreads consecutive ThreadLocals evenly over power-of-two tables |
| Initial capacity / resize | 16 / when size ≥ 2/3 of capacity (after first expunging stale entries) |
| Keys | `Entry extends WeakReference<ThreadLocal<?>>`: the **key is weak**, the **value is strong** |
| Cleanup | `expungeStaleEntry` / `cleanSomeSlots` remove entries whose key was GC'd, opportunistically during `get`/`set`/`remove` |

### The classic memory leak
```
static ThreadLocal is never removed + a pool thread lives forever
→ the Entry's VALUE stays strongly reachable from the Thread → leak
→ in app servers the value can pin a whole web-app ClassLoader → Metaspace leak on redeploy
```
**Rule:** in pools, always `try { tl.set(x); … } finally { tl.remove(); }`. Otherwise you also get **stale data bleeding between requests** (user A's context seen by user B), which is a security bug as well as a leak.

## 3. `InheritableThreadLocal`
The value is **copied into child threads at creation time** (`childValue(parent)` can transform it). It doesn't work with pools: pooled threads are created once, so they "inherit" whatever was there at that moment. For virtual threads it can be disabled per builder (`inheritInheritableThreadLocals(false)`).

## 4. ThreadLocal and virtual threads
Virtual threads **support** ThreadLocal, but with millions of virtual threads, a ThreadLocal cache of expensive objects means millions of copies, with no reuse because virtual threads aren't pooled. Prefer passing context explicitly, or use **ScopedValue**.

## 5. `ScopedValue` (preview in JDK 21–24, **final in JDK 25**, JEP 506)
An **immutable**, **bounded-lifetime** value bound for the duration of a call.
```java
static final ScopedValue<User> CURRENT_USER = ScopedValue.newInstance();

ScopedValue.where(CURRENT_USER, user).run(() -> handle(request));      // bound only inside run()
// deep inside handle(): no parameter passing
User u = CURRENT_USER.get();                                           // NoSuchElementException if unbound
CURRENT_USER.isBound();  CURRENT_USER.orElse(guest);
String r = ScopedValue.where(CURRENT_USER, admin).call(() -> audit()); // call() returns a value
```
| | ThreadLocal | ScopedValue |
|---|---|---|
| Mutability | `set()` anywhere, any time | **immutable** within a scope; **rebind** in a nested scope |
| Lifetime | until `remove()`, or until the thread dies | exactly the dynamic extent of `run`/`call`, so it **can't leak** |
| Inheritance | copied (InheritableThreadLocal) | **shared, no copying**, into threads forked by a `StructuredTaskScope` |
| Cost | a map lookup; memory per thread | designed to be cheap; the binding is shared |
| Good for | per-thread caches | request context, security principal, transaction id |

```java
ScopedValue.where(USER, alice).run(() -> {
    USER.get();                                    // alice
    ScopedValue.where(USER, bob).run(() -> USER.get());   // bob (nested rebinding)
    USER.get();                                    // alice again: rebinding is lexically scoped
});
```

▶️ Code: [`src/demos/ThreadLocalDemo.java`](../src/main/java/com/javaprep/concurrency/demos/ThreadLocalDemo.java). Build-your-own: [`src/custom/MyThreadLocal.java`](../src/main/java/com/javaprep/concurrency/custom/MyThreadLocal.java) (open addressing with weak keys), and `MyScopedValue` in [`src/custom/MyStructuredConcurrency.java`](../src/main/java/com/javaprep/concurrency/custom/MyStructuredConcurrency.java)
➡️ Next: [14 — Virtual Threads](14-Virtual-Threads.md)
