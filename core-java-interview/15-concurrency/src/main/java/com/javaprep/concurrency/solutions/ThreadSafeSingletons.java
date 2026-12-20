package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;

/**
 * Six singleton implementations raced by 64 threads released at the same instant:
 *   1. unsynchronized lazy init           ✘ can create several instances
 *   2. synchronized getInstance()          ✔ correct, a lock on every call
 *   3. double-checked locking + volatile   ✔ correct, one volatile read on the fast path
 *   4. initialization-on-demand holder     ✔ lazy, no locks (JVM class-init guarantees)
 *   5. enum                                ✔ also serialization- and reflection-safe
 *   6. eager static final                  ✔ simplest, not lazy
 */
public class ThreadSafeSingletons {
    static class Unsafe { static Unsafe i; Unsafe() { slowConstructor(); } static Unsafe get() { if (i == null) i = new Unsafe(); return i; } }
    static class Synced { static Synced i; Synced() { slowConstructor(); } static synchronized Synced get() { if (i == null) i = new Synced(); return i; } }
    static class Dcl {
        private static volatile Dcl i;
        Dcl() { slowConstructor(); }
        static Dcl get() { Dcl r = i; if (r == null) synchronized (Dcl.class) { r = i; if (r == null) i = r = new Dcl(); } return r; }
    }
    static class Holder { Holder() { slowConstructor(); } private static class H { static final Holder I = new Holder(); } static Holder get() { return H.I; } }
    enum EnumSingleton { INSTANCE; EnumSingleton() { slowConstructor(); } }
    static class Eager { static final Eager I = new Eager(); Eager() { slowConstructor(); } static Eager get() { return I; } }

    static void slowConstructor() { try { Thread.sleep(5); } catch (InterruptedException ignored) { } }

    interface Getter { Object get(); }
    static int distinct(Getter g) throws Exception {
        int threads = 64;
        CountDownLatch go = new CountDownLatch(1);
        Set<Object> seen = ConcurrentHashMap.newKeySet();
        List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < threads; i++) { Thread t = new Thread(() -> { try { go.await(); } catch (InterruptedException ignored) { } seen.add(System.identityHashCode(g.get())); }); ts.add(t); t.start(); }
        go.countDown();
        for (Thread t : ts) t.join();
        return seen.size();
    }

    public static void main(String[] args) throws Exception {
        Map<String, Getter> impls = new LinkedHashMap<>();
        impls.put("1. unsynchronized lazy", Unsafe::get);
        impls.put("2. synchronized method", Synced::get);
        impls.put("3. double-checked + volatile", Dcl::get);
        impls.put("4. holder idiom", Holder::get);
        impls.put("5. enum", () -> EnumSingleton.INSTANCE);
        impls.put("6. eager static final", Eager::get);
        for (var e : impls.entrySet()) {
            int n = distinct(e.getValue());
            System.out.printf("%-30s distinct instances seen by 64 racing threads: %d %s%n", e.getKey(), n, n == 1 ? "✔" : "✘ BROKEN");
        }
    }
}
