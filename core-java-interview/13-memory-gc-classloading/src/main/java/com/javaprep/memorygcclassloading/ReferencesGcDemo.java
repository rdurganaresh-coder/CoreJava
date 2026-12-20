package com.javaprep.memorygcclassloading;

import com.javaprep.common.Check;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.ref.Cleaner;
import java.lang.ref.PhantomReference;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.SoftReference;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Strong, soft, weak and phantom references, ReferenceQueue, WeakHashMap, Cleaner, cycles, and GC counters.
 * GC timing is never guaranteed: the demo retries System.gc() a few times and reports what it saw.
 */
public class ReferencesGcDemo {

    static boolean gcUntil(java.util.function.BooleanSupplier condition) throws InterruptedException {
        for (int i = 0; i < 20 && !condition.getAsBoolean(); i++) { System.gc(); Thread.sleep(20); }
        return condition.getAsBoolean();
    }

    static final class Node { Node other; byte[] payload = new byte[1024]; }

    static final class NativeResource implements AutoCloseable {
        private static final Cleaner CLEANER = Cleaner.create();
        private final Cleaner.Cleanable cleanable;
        NativeResource(AtomicBoolean freed) {
            cleanable = CLEANER.register(this, () -> freed.set(true));   // the action must not capture 'this'
        }
        @Override public void close() { cleanable.clean(); }
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. Strong vs weak");
        Object strong = new Object();
        WeakReference<Object> weakToStrong = new WeakReference<>(strong);
        WeakReference<Object> weakOnly = new WeakReference<>(new Object());
        boolean cleared = gcUntil(() -> weakOnly.get() == null);
        Check.eq("weakly reachable object cleared after GC", cleared, true);
        Check.eq("object still strongly referenced survives", weakToStrong.get() != null, true);
        Reference.reachabilityFence(strong);

        Check.section("2. ReferenceQueue tells you when");
        ReferenceQueue<Object> queue = new ReferenceQueue<>();
        WeakReference<Object> tracked = new WeakReference<>(new Object(), queue);
        gcUntil(() -> tracked.get() == null);
        Reference<?> polled = queue.remove(2000);
        Check.eq("cleared reference was enqueued", polled == tracked, true);

        Check.section("3. Phantom references: get() is always null");
        ReferenceQueue<Object> pq = new ReferenceQueue<>();
        PhantomReference<Object> phantom = new PhantomReference<>(new Object(), pq);
        Check.eq("phantom.get()", phantom.get(), null);
        gcUntil(() -> false);
        Check.eq("phantom enqueued after the object died", pq.remove(2000) == phantom, true);

        Check.section("4. Soft references survive ordinary GCs");
        SoftReference<byte[]> soft = new SoftReference<>(new byte[1024 * 1024]);
        System.gc();
        Check.eq("soft reference kept when memory is plentiful", soft.get() != null, true);
        System.out.println("    (soft refs are cleared only before an OutOfMemoryError — unpredictable as a cache policy)");

        Check.section("5. WeakHashMap: entries vanish when keys are unreachable");
        Map<Object, String> cache = new WeakHashMap<>();
        Object key = new Object();
        cache.put(key, "kept");
        cache.put(new Object(), "dropped");
        boolean shrank = gcUntil(() -> cache.size() == 1);
        Check.eq("entry with an unreachable key removed", shrank, true);
        Check.eq("entry with a live key kept", cache.get(key), "kept");
        Map<String, String> literalKeys = new WeakHashMap<>();
        literalKeys.put("literal", "never removed");
        gcUntil(() -> false);
        Check.eq("TRAP: String literal keys are interned → never collected", literalKeys.size(), 1);

        Check.section("6. Cycles are collected (no reference counting)");
        Node a = new Node(), b = new Node();
        a.other = b;
        b.other = a;
        WeakReference<Node> watchA = new WeakReference<>(a);
        a = null;
        b = null;
        Check.eq("an unreachable cycle is collected", gcUntil(() -> watchA.get() == null), true);

        Check.section("7. Cleaner: deterministic close + safety net");
        AtomicBoolean freed1 = new AtomicBoolean();
        try (NativeResource r = new NativeResource(freed1)) { }
        Check.eq("close() runs the cleanup immediately", freed1.get(), true);
        AtomicBoolean freed2 = new AtomicBoolean();
        new NativeResource(freed2);                                      // forgot to close
        Check.eq("Cleaner frees it after GC (safety net)", gcUntil(freed2::get), true);

        Check.section("8. GC activity counters");
        long before = ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionCount).sum();
        List<byte[]> churn = new ArrayList<>();
        for (int i = 0; i < 2_000; i++) { churn.add(new byte[10_000]); if (churn.size() > 100) churn.clear(); }
        long after = ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(GarbageCollectorMXBean::getCollectionCount).sum();
        Check.show("collections triggered by allocating ~20 MB of short-lived arrays", after - before);
        for (GarbageCollectorMXBean gc : ManagementFactory.getGarbageCollectorMXBeans())
            System.out.printf("    %-26s count=%d time=%d ms%n", gc.getName(), gc.getCollectionCount(), gc.getCollectionTime());
        Check.summary();
    }
}
