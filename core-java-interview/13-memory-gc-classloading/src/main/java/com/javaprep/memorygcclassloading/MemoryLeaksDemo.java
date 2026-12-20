package com.javaprep.memorygcclassloading;

import com.javaprep.common.Check;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EmptyStackException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Five classic leaks in a garbage-collected language, each shown leaking (object stays reachable)
 * and fixed (object becomes collectable). Reachability is checked with WeakReferences + GC.
 */
public class MemoryLeaksDemo {

    static boolean collectable(Supplier<WeakReference<?>> setup) throws InterruptedException {
        WeakReference<?> ref = setup.get();
        for (int i = 0; i < 20 && ref.get() != null; i++) { System.gc(); Thread.sleep(15); }
        return ref.get() == null;
    }

    // ---- Leak 1: obsolete references in an array-backed stack (Effective Java item 7) ----
    static final class LeakyStack {
        Object[] elements = new Object[16];
        int size;
        void push(Object o) { elements[size++] = o; }
        Object pop() { if (size == 0) throw new EmptyStackException(); return elements[--size]; }          // slot still references it
    }
    static final class FixedStack {
        Object[] elements = new Object[16];
        int size;
        void push(Object o) { elements[size++] = o; }
        Object pop() { Object o = elements[--size]; elements[size] = null; return o; }
    }

    // ---- Leak 2: listeners never unregistered ----
    static final class EventBus {
        final List<Runnable> listeners = new ArrayList<>();
        void register(Runnable r) { listeners.add(r); }
        void unregister(Runnable r) { listeners.remove(r); }
    }
    static final class Screen {
        final byte[] bitmap = new byte[100_000];
        final Runnable onEvent = () -> System.identityHashCode(bitmap);   // captures this screen
    }

    // ---- Leak 3: ThreadLocal in a pooled thread ----
    static final ThreadLocal<Object> CONTEXT = new ThreadLocal<>();

    // ---- Leak 4: unbounded static cache vs bounded LRU ----
    static final Map<Integer, byte[]> UNBOUNDED = new HashMap<>();
    static final Map<Integer, byte[]> LRU = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Integer, byte[]> eldest) { return size() > 100; }
    };

    // ---- Leak 5: inner class keeps outer alive ----
    static final class Outer {
        final byte[] big = new byte[500_000];
        class Inner { int bigSize() { return big.length; } }   // uses Outer.this → holds a this$0 reference
        class UnusedInner { }               // javac 18+ omits this$0 when the outer instance is never used
        static class Nested { }             // doesn't
    }

    public static void main(String[] args) throws Exception {
        Check.section("Leak 1: obsolete reference in pop()");
        LeakyStack leaky = new LeakyStack();
        Check.eq("leaky pop(): popped object still reachable", collectable(() -> { Object o = new Object(); leaky.push(o); leaky.pop(); return new WeakReference<>(o); }), false);
        FixedStack fixed = new FixedStack();
        Check.eq("fixed pop() nulls the slot → collectable", collectable(() -> { Object o = new Object(); fixed.push(o); fixed.pop(); return new WeakReference<>(o); }), true);

        Check.section("Leak 2: listener not unregistered");
        EventBus bus = new EventBus();
        Check.eq("screen closed but still registered", collectable(() -> { Screen s = new Screen(); bus.register(s.onEvent); return new WeakReference<>(s); }), false);
        EventBus bus2 = new EventBus();
        Check.eq("unregister on close → collectable", collectable(() -> { Screen s = new Screen(); bus2.register(s.onEvent); bus2.unregister(s.onEvent); return new WeakReference<>(s); }), true);

        Check.section("Leak 3: ThreadLocal in a thread pool");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        WeakReference<?>[] holder = new WeakReference<?>[1];
        pool.submit(() -> { Object req = new byte[100_000]; CONTEXT.set(req); holder[0] = new WeakReference<>(req); }).get();
        Check.eq("value set and never removed survives in the pooled thread", collectable(() -> holder[0]), false);
        pool.submit(() -> { Object req = new byte[100_000]; try { CONTEXT.set(req); holder[0] = new WeakReference<>(req); } finally { CONTEXT.remove(); } }).get();
        Check.eq("try/finally remove() → collectable", collectable(() -> holder[0]), true);
        pool.submit(CONTEXT::remove).get();
        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.SECONDS);

        Check.section("Leak 4: unbounded static cache");
        for (int i = 0; i < 1_000; i++) { UNBOUNDED.put(i, new byte[100]); LRU.put(i, new byte[100]); }
        Check.eq("unbounded cache size after 1000 puts", UNBOUNDED.size(), 1000);
        Check.eq("LRU (removeEldestEntry) stays bounded", LRU.size(), 100);
        Check.eq("LRU kept the most recent keys", LRU.keySet().iterator().next(), 900);

        Check.section("Leak 5: inner class instance pins its outer object");
        List<Object> retained = new ArrayList<>();
        Check.eq("keeping an Inner keeps the 500 KB Outer", collectable(() -> { Outer o = new Outer(); retained.add(o.new Inner()); return new WeakReference<>(o); }), false);
        Check.eq("a static Nested doesn't", collectable(() -> { Outer o = new Outer(); retained.add(new Outer.Nested()); return new WeakReference<>(o); }), true);
        Check.eq("an inner class that never uses Outer.this doesn't either (javac 18+ omits this$0)",
                collectable(() -> { Outer o = new Outer(); retained.add(o.new UnusedInner()); return new WeakReference<>(o); }), true);
        Check.show("retained objects (kept on purpose)", retained.size());
        Check.eq("sanity: arrays of the leaky stack still hold the reference", Arrays.stream(leaky.elements).anyMatch(e -> e != null), true);
        Check.summary();
    }
}
