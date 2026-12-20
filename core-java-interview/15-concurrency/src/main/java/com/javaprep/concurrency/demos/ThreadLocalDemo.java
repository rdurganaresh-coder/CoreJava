package com.javaprep.concurrency.demos;

import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * ThreadLocal: per-thread values, withInitial, the pooled-thread data-bleed bug and remove(),
 * InheritableThreadLocal (works for new threads, not pools), SimpleDateFormat per thread,
 * the golden-ratio hash increment.
 * Run: java ThreadLocalDemo.java
 */
public class ThreadLocalDemo {
    static void p(String label, Object value) { System.out.printf("%-52s %s%n", label, value); }

    static final ThreadLocal<String> USER = new ThreadLocal<>();
    static final ThreadLocal<Integer> COUNTER = ThreadLocal.withInitial(() -> 0);
    static final ThreadLocal<SimpleDateFormat> FMT = ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd"));
    static final InheritableThreadLocal<String> TRACE = new InheritableThreadLocal<>();

    public static void main(String[] args) throws Exception {
        System.out.println("===== One value per thread =====");
        Thread[] ts = new Thread[3];
        Map<String, Integer> results = new ConcurrentSkipListMap<>();
        for (int i = 0; i < 3; i++) {
            final int n = i + 1;
            ts[i] = new Thread(() -> { for (int k = 0; k < n * 10; k++) COUNTER.set(COUNTER.get() + 1); results.put(Thread.currentThread().getName(), COUNTER.get()); }, "T" + n);
            ts[i].start();
        }
        for (Thread t : ts) t.join();
        p("each thread incremented its OWN counter", results);
        p("main thread's counter (withInitial)", COUNTER.get());

        System.out.println("\n===== Data bleed in a thread pool (no remove()) =====");
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            pool.submit(() -> USER.set("alice")).get();                       // request 1 forgets to clean up
            p("request 2 (anonymous) sees USER =", pool.submit(() -> USER.get()).get() + "  ← leaked from request 1 ✘");
            pool.submit(() -> { USER.set("bob"); try { /* handle */ } finally { USER.remove(); } }).get();
            p("with try/finally remove(): next request sees", pool.submit(() -> USER.get()).get() + " ✔");
        }

        System.out.println("\n===== SimpleDateFormat is not thread-safe =====");
        SimpleDateFormat shared = new SimpleDateFormat("yyyy-MM-dd");
        Date d1 = new SimpleDateFormat("yyyy-MM-dd").parse("2020-01-01"), d2 = new SimpleDateFormat("yyyy-MM-dd").parse("2026-12-20");
        p("shared instance, 4 threads × 20k formats → wrong", formatErrors(() -> shared, d1, d2));
        p("ThreadLocal<SimpleDateFormat> → wrong", formatErrors(FMT::get, d1, d2) + " ✔");

        System.out.println("\n===== InheritableThreadLocal =====");
        TRACE.set("trace-42");
        Thread child = new Thread(() -> p("new child thread sees TRACE", TRACE.get() + " ✔ (copied at creation)"));
        child.start(); child.join();
        try (ExecutorService pool = Executors.newFixedThreadPool(1)) {
            pool.submit(() -> { }).get();                                      // worker created now, inherits trace-42
            TRACE.set("trace-99");                                             // new request in main
            p("pooled worker sees TRACE", pool.submit(() -> TRACE.get()).get() + "  ← stale: inherited when the worker was created");
        }
        Thread vt = Thread.ofVirtual().inheritInheritableThreadLocals(false).start(() -> p("virtual thread with inheritance disabled", String.valueOf(TRACE.get())));
        vt.join();

        System.out.println("\n===== Internals: hash increment 0x61c88647 =====");
        StringBuilder sb = new StringBuilder();
        int h = 0;
        for (int i = 0; i < 16; i++) { sb.append(h & 15).append(' '); h += 0x61c88647; }
        p("slots of 16 consecutive ThreadLocals in a 16-slot table", sb + "← all distinct (Fibonacci hashing)");
    }

    interface FmtSource { SimpleDateFormat get(); }

    static int formatErrors(FmtSource src, Date d1, Date d2) throws InterruptedException {
        AtomicInteger errors = new AtomicInteger();
        Thread[] ts = new Thread[4];
        for (int i = 0; i < ts.length; i++) {
            final Date d = i % 2 == 0 ? d1 : d2;
            final String want = i % 2 == 0 ? "2020-01-01" : "2026-12-20";
            ts[i] = new Thread(() -> { for (int k = 0; k < 20_000; k++) { try { if (!src.get().format(d).equals(want)) errors.incrementAndGet(); } catch (RuntimeException e) { errors.incrementAndGet(); } } });
            ts[i].start();
        }
        for (Thread t : ts) t.join();
        return errors.get();
    }
}
