package com.javaprep.collections.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;

/**
 * MyLazyCollections — the newest collection API in the JDK, re-implemented so it runs on Java 21.
 *
 *   JDK 25  JEP 502  StableValue (preview)                 StableValue.list(...), StableValue.map(...)
 *   JDK 26  JEP 526  renamed LazyConstant (2nd preview)    List.ofLazy(size, IntFunction), Map.ofLazy(keys, Function)
 *                                                          computed null values are NOT allowed
 *   JDK 27  JEP 531  3rd preview                           Set.ofLazy(candidates, Predicate);
 *                                                          LazyConstant.isInitialized() / orElse() REMOVED
 *
 * Real API (needs JDK 26/27 + --enable-preview):
 *     static final LazyConstant<Config> CONFIG = LazyConstant.of(Config::load);
 *     static final List<Worker> WORKERS = List.ofLazy(8, i -> new Worker(i));
 *     static final Map<String, Controller> CTRL = Map.ofLazy(Set.of("a", "b"), k -> new Controller(k));
 *     static final Set<String> ENABLED = Set.ofLazy(Set.of("x", "y", "z"), f -> featureFlagService.isOn(f));   // JDK 27
 *
 * Internal ideas reproduced here:
 *   • one slot per element; a slot is computed AT MOST ONCE even when many threads race for it
 *     (fast path: one volatile read; slow path: lock just that slot, re-check, compute, publish)
 *   • creation does no work — nothing is computed until first access (better startup time)
 *   • the collections are UNMODIFIABLE; null results are rejected (JDK 26+ rule)
 *   • a failing computation leaves the slot unset, so a later access retries  (behaviour of this implementation)
 *   • re-entrant initialisation (the function asking for its own slot) → IllegalStateException instead of a hang
 *   What only the JVM can do: the JDK marks the backing fields @Stable, so once set the JIT constant-folds them
 *   like `static final` — this pure-Java version can't do that part.
 *
 * Run: java MyLazyCollections.java
 */
public final class MyLazyCollections {

    /** One lazily computed value — like java.lang.LazyConstant. */
    static final class MyLazyConstant<T> implements Supplier<T> {
        private volatile T value;                       // published with a volatile write → safe for all readers
        private Supplier<? extends T> computing;        // dropped after success so its captures can be GC'd
        private Thread initializer;                     // detects re-entrant initialisation

        MyLazyConstant(Supplier<? extends T> computing) { this.computing = Objects.requireNonNull(computing); }
        static <T> MyLazyConstant<T> of(Supplier<? extends T> s) { return new MyLazyConstant<>(s); }

        @Override public T get() {
            T v = value;                                // fast path: one volatile read
            if (v != null) return v;
            synchronized (this) {                       // slow path: only while uninitialised
                if ((v = value) != null) return v;
                if (initializer == Thread.currentThread()) throw new IllegalStateException("Recursive initialization of a lazy constant");
                initializer = Thread.currentThread();
                try {
                    v = Objects.requireNonNull(computing.get(), "computing function returned null");
                    value = v;
                    computing = null;
                    return v;
                } finally { initializer = null; }      // on exception: stays unset, next get() retries
            }
        }
        @Override public String toString() { T v = value; return v == null ? ".unset" : String.valueOf(v); }
    }

    /** List.ofLazy(size, fn): fixed size, element i computed on first get(i), at most once. */
    static final class LazyList<E> extends AbstractList<E> implements RandomAccess {
        private final AtomicReferenceArray<E> slots;
        private final Object[] locks;                    // one monitor per slot → contention only on the same index
        private final IntFunction<? extends E> fn;
        private final ThreadLocal<BitSet> inProgress = ThreadLocal.withInitial(BitSet::new);

        LazyList(int size, IntFunction<? extends E> fn) {
            if (size < 0) throw new IllegalArgumentException();
            this.slots = new AtomicReferenceArray<>(size);
            this.locks = new Object[size];
            for (int i = 0; i < size; i++) locks[i] = new Object();
            this.fn = Objects.requireNonNull(fn);
        }
        @Override public int size() { return slots.length(); }
        @Override public E get(int i) {
            Objects.checkIndex(i, slots.length());
            E v = slots.get(i);
            if (v != null) return v;
            synchronized (locks[i]) {
                if ((v = slots.get(i)) != null) return v;
                BitSet mine = inProgress.get();
                if (mine.get(i)) throw new IllegalStateException("Recursive initialization of index " + i);
                mine.set(i);
                try {
                    v = Objects.requireNonNull(fn.apply(i), "computing function returned null");
                    slots.set(i, v);
                    return v;
                } finally { mine.clear(i); }
            }
        }
        // unmodifiable: AbstractList's add/set/remove already throw UnsupportedOperationException
        String state() { StringBuilder sb = new StringBuilder("["); for (int i = 0; i < slots.length(); i++) sb.append(i > 0 ? ", " : "").append(slots.get(i) == null ? ".unset" : slots.get(i)); return sb.append(']').toString(); }
    }

    /** Map.ofLazy(keys, fn): key set fixed at creation; each value computed on first get(key). */
    static final class LazyMap<K, V> extends AbstractMap<K, V> {
        private final Map<K, Integer> index;             // key → slot (immutable, built once)
        private final LazyList<V> values;
        private final List<K> keys;

        LazyMap(Set<K> keySet, Function<? super K, ? extends V> fn) {
            this.keys = List.copyOf(keySet);
            Map<K, Integer> idx = new HashMap<>();
            for (int i = 0; i < keys.size(); i++) idx.put(keys.get(i), i);
            this.index = Map.copyOf(idx);
            this.values = new LazyList<>(keys.size(), i -> fn.apply(keys.get(i)));
        }
        @Override public V get(Object key) { Integer i = index.get(Objects.requireNonNull(key)); return i == null ? null : values.get(i); }
        @Override public boolean containsKey(Object key) { return index.containsKey(Objects.requireNonNull(key)); }   // NO computation
        @Override public int size() { return keys.size(); }
        @Override public Set<Map.Entry<K, V>> entrySet() {            // iterating forces every value
            return new AbstractSet<>() {
                @Override public int size() { return keys.size(); }
                @Override public Iterator<Map.Entry<K, V>> iterator() {
                    Iterator<K> it = keys.iterator();
                    return new Iterator<>() {
                        public boolean hasNext() { return it.hasNext(); }
                        public Map.Entry<K, V> next() { K k = it.next(); return new SimpleImmutableEntry<>(k, get(k)); }
                    };
                }
            };
        }
        String state() { StringBuilder sb = new StringBuilder("{"); for (int i = 0; i < keys.size(); i++) sb.append(i > 0 ? ", " : "").append(keys.get(i)).append('=').append(values.slots.get(i) == null ? ".unset" : values.slots.get(i)); return sb.append('}').toString(); }
    }

    /**
     * Set.ofLazy(candidates, predicate)  (JDK 27): the set contains exactly the candidates for which the predicate
     * is true; the predicate for an element runs at most once, on first contains(e). Non-candidates → false, no call.
     */
    static final class LazySet<E> extends AbstractSet<E> {
        private final Map<E, Integer> index;
        private final List<E> candidates;
        private final LazyList<Boolean> membership;

        LazySet(Set<E> cands, Predicate<? super E> p) {
            this.candidates = List.copyOf(cands);
            Map<E, Integer> idx = new HashMap<>();
            for (int i = 0; i < candidates.size(); i++) idx.put(candidates.get(i), i);
            this.index = Map.copyOf(idx);
            this.membership = new LazyList<>(candidates.size(), i -> p.test(candidates.get(i)));
        }
        @Override public boolean contains(Object o) { Integer i = index.get(Objects.requireNonNull(o)); return i != null && membership.get(i); }
        @Override public Iterator<E> iterator() { return candidates.stream().filter(this::contains).iterator(); }   // forces all
        @Override public int size() { int n = 0; for (E e : candidates) if (contains(e)) n++; return n; }
    }

    static <E> List<E> listOfLazy(int size, IntFunction<? extends E> fn) { return new LazyList<>(size, fn); }
    static <K, V> Map<K, V> mapOfLazy(Set<K> keys, Function<? super K, ? extends V> fn) { return new LazyMap<>(keys, fn); }
    static <E> Set<E> setOfLazy(Set<E> candidates, Predicate<? super E> p) { return new LazySet<>(candidates, p); }

    // ============================================================ demo + tests
    public static void main(String[] args) throws Exception {
        AtomicInteger calls = new AtomicInteger();

        System.out.println("── LazyConstant ──");
        MyLazyConstant<String> config = MyLazyConstant.of(() -> { calls.incrementAndGet(); return "loaded-config"; });
        System.out.println("created: " + config + "   (nothing computed yet, calls=" + calls.get() + ")");
        System.out.println("get(): " + config.get() + ", get(): " + config.get() + "   calls=" + calls.get());
        MyLazyConstant<String> nul = MyLazyConstant.of(() -> null);
        try { nul.get(); } catch (NullPointerException e) { System.out.println("computing function returned null → NullPointerException ✔ (JDK 26+ rule)"); }
        AtomicInteger attempts = new AtomicInteger();
        MyLazyConstant<String> flaky = MyLazyConstant.of(() -> { if (attempts.incrementAndGet() == 1) throw new IllegalStateException("db down"); return "ok"; });
        try { flaky.get(); } catch (IllegalStateException e) { System.out.println("first get() threw '" + e.getMessage() + "' → constant stays " + flaky); }
        System.out.println("second get() → " + flaky.get() + "   (retried)");
        MyLazyConstant<Integer>[] self = new MyLazyConstant[1];
        self[0] = MyLazyConstant.of(() -> self[0].get() + 1);
        try { self[0].get(); } catch (IllegalStateException e) { System.out.println("re-entrant initialisation → IllegalStateException ✔"); }

        System.out.println("\n── List.ofLazy ──");
        calls.set(0);
        List<String> workers = listOfLazy(5, i -> { calls.incrementAndGet(); return "worker-" + i; });
        System.out.println("created, size=" + workers.size() + ", state=" + ((LazyList<String>) workers).state() + ", calls=" + calls.get());
        workers.get(3); workers.get(3); workers.get(1);
        System.out.println("after get(3), get(3), get(1): state=" + ((LazyList<String>) workers).state() + ", calls=" + calls.get());
        try { workers.set(0, "x"); } catch (UnsupportedOperationException e) { System.out.println("set(0, x) → UnsupportedOperationException (unmodifiable) ✔"); }

        System.out.println("\n── Map.ofLazy ──");
        calls.set(0);
        Map<String, String> ctrl = mapOfLazy(new LinkedHashSet<>(List.of("orders", "billing", "admin")), k -> { calls.incrementAndGet(); return k.toUpperCase(); });
        System.out.println("containsKey(admin)=" + ctrl.containsKey("admin") + " (no computation), get(missing)=" + ctrl.get("missing") + ", calls=" + calls.get());
        System.out.println("get(billing)=" + ctrl.get("billing") + " → state " + ((LazyMap<String, String>) ctrl).state());

        System.out.println("\n── Set.ofLazy (JDK 27) ──");
        calls.set(0);
        Set<String> enabled = setOfLazy(Set.of("alice", "bob", "charlie"), name -> { calls.incrementAndGet(); return name.length() > 3; });
        System.out.println("contains(bob)=" + enabled.contains("bob") + " contains(bob)=" + enabled.contains("bob") + " contains(zed)=" + enabled.contains("zed") + "  predicate calls=" + calls.get());
        System.out.println("size()=" + enabled.size() + " (forces the rest)  predicate calls=" + calls.get() + "  ← at most once per candidate");

        System.out.println("\n── At-most-once under contention: 16 threads × all indexes ──");
        AtomicInteger perIndexCalls = new AtomicInteger();
        List<Object> pool = listOfLazy(1_000, i -> { perIndexCalls.incrementAndGet(); return new Object(); });
        ExecutorService ex = Executors.newFixedThreadPool(16);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Object[]>> seen = new ArrayList<>();
        for (int t = 0; t < 16; t++) seen.add(ex.submit(() -> { go.await(); Object[] got = new Object[1_000]; for (int i = 0; i < 1_000; i++) got[i] = pool.get(i); return got; }));
        go.countDown();
        Object[] first = seen.get(0).get();
        boolean sameInstances = true;
        for (Future<Object[]> f : seen) { Object[] g = f.get(); for (int i = 0; i < 1_000; i++) sameInstances &= g[i] == first[i]; }
        ex.shutdown();
        System.out.println("computations=" + perIndexCalls.get() + " (expected 1000) " + (perIndexCalls.get() == 1_000 ? "✔" : "✘")
                + ", every thread saw the same instance per index " + (sameInstances ? "✔" : "✘"));
        if (perIndexCalls.get() != 1_000 || !sameInstances) throw new AssertionError();
    }
}
