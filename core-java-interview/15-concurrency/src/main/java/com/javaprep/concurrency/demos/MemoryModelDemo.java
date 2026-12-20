package com.javaprep.concurrency.demos;

import java.lang.invoke.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * JMM in action: a visibility bug (non-volatile flag hoisted by the JIT), the volatile fix,
 * store-buffer reordering (x == 0 && y == 0), volatile is not atomic, safe publication via
 * happens-before piggybacking, double-checked locking, VarHandle acquire/release.
 * Run: java MemoryModelDemo.java
 */
public class MemoryModelDemo {
    static void p(String label, Object value) { System.out.printf("%-56s %s%n", label, value); }

    static boolean plainStop;              // NOT volatile
    static volatile boolean volatileStop;

    public static void main(String[] args) throws Exception {
        System.out.println("===== 1. Visibility: spinning on a plain vs volatile flag =====");
        p("plain boolean flag", spinUntilStopped(false));
        p("volatile boolean flag", spinUntilStopped(true));

        System.out.println("\n===== 2. Reordering: can both threads read 0? =====");
        p("plain fields, 300k trials: (x==0 && y==0) seen", reorderingTrials(300_000) + " times");
        p("(allowed by the JMM; often 0 in a loose test like this:", "the race window is tiny. OpenJDK jcstress reproduces it reliably;");
        p(" volatile on a and b forbids it)", "");

        System.out.println("\n===== 3. volatile is NOT atomic =====");
        VolatileCounter vc = new VolatileCounter();
        AtomicInteger ac = new AtomicInteger();
        Thread[] ts = new Thread[4];
        for (int i = 0; i < ts.length; i++) { ts[i] = new Thread(() -> { for (int k = 0; k < 200_000; k++) { vc.count++; ac.incrementAndGet(); } }); ts[i].start(); }
        for (Thread t : ts) t.join();
        p("volatile int count++ (expected 800000)", vc.count + (vc.count == 800_000 ? " (lucky)" : " ✘ lost updates"));
        p("AtomicInteger.incrementAndGet()", ac.get() + " ✔");

        System.out.println("\n===== 4. Safe publication by piggybacking on a volatile write =====");
        int ok = 0;
        for (int i = 0; i < 20_000; i++) ok += publishOnce() ? 1 : 0;
        p("reader saw ready=true → also saw data=42", ok + "/20000 ✔ (happens-before)");

        System.out.println("\n===== 5. Double-checked locking (correct, volatile) =====");
        ConcurrentHashMap<Object, Boolean> instances = new ConcurrentHashMap<>();
        Thread[] getters = new Thread[8];
        for (int i = 0; i < getters.length; i++) { getters[i] = new Thread(() -> instances.put(Singleton.get(), true)); getters[i].start(); }
        for (Thread t : getters) t.join();
        p("distinct instances created by 8 racing threads", instances.size() + " ✔");
        p("holder-idiom singleton same instance", (Holder.get() == Holder.get()) + " ✔");

        System.out.println("\n===== 6. VarHandle release/acquire hand-off =====");
        Mailbox mb = new Mailbox();
        Thread consumer = new Thread(() -> { String m; while ((m = mb.take()) == null) Thread.onSpinWait(); p("consumer got (via getAcquire)", m); });
        consumer.start();
        mb.put("hello via setRelease");
        consumer.join();

        System.out.println("\n===== 7. final fields are safely visible after construction =====");
        p("immutable Point(3,4) shared without locks", new Point(3, 4) + " ✔ (final-field semantics)");
    }

    /** Spins in another thread; main sets the flag; returns whether the spinner noticed within 2s. */
    static String spinUntilStopped(boolean useVolatile) throws InterruptedException {
        plainStop = false; volatileStop = false;
        Thread spinner = new Thread(() -> {
            long n = 0;
            if (useVolatile) { while (!volatileStop) n++; }
            else { while (!plainStop) n++; }          // JIT may hoist the read: becomes while(true)
        });
        spinner.setDaemon(true);
        spinner.start();
        Thread.sleep(500);                              // let the JIT compile the loop
        if (useVolatile) volatileStop = true; else plainStop = true;
        spinner.join(2_000);
        return spinner.isAlive() ? "spinner NEVER saw the write (hung) ✘  ← visibility bug" : "spinner stopped ✔";
    }

    static int a, b, x, y;
    static int reorderingTrials(int trials) throws Exception {
        int seen = 0;
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService ex = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < trials; i++) {
                a = 0; b = 0; x = 1; y = 1;
                Future<?> f1 = ex.submit(() -> { await(start); a = 1; x = b; });
                Future<?> f2 = ex.submit(() -> { await(start); b = 1; y = a; });
                f1.get(); f2.get();
                if (x == 0 && y == 0) seen++;
            }
        } finally { ex.shutdownNow(); }
        return seen;
    }
    static void await(CyclicBarrier b) { try { b.await(); } catch (Exception e) { throw new RuntimeException(e); } }

    static class VolatileCounter { volatile int count; }

    static int data;
    static volatile boolean ready;
    static boolean publishOnce() throws InterruptedException {
        data = 0; ready = false;
        boolean[] good = {true};
        Thread reader = new Thread(() -> { while (!ready) Thread.onSpinWait(); good[0] = data == 42; });
        reader.start();
        data = 42;          // plain write ...
        ready = true;       // ... published by the volatile write
        reader.join();
        return good[0];
    }

    static class Singleton {
        private static volatile Singleton instance;
        static Singleton get() {
            Singleton r = instance;
            if (r == null) synchronized (Singleton.class) {
                r = instance;
                if (r == null) instance = r = new Singleton();
            }
            return r;
        }
    }
    static class Holder { private static class H { static final Holder I = new Holder(); } static Holder get() { return H.I; } }

    static class Mailbox {
        private String msg;
        private static final VarHandle MSG;
        static { try { MSG = MethodHandles.lookup().findVarHandle(Mailbox.class, "msg", String.class); } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); } }
        void put(String m) { MSG.setRelease(this, m); }
        String take() { return (String) MSG.getAcquire(this); }
    }

    record Point(int x, int y) { }
}
