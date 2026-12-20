package com.javaprep.concurrency.demos;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * Virtual threads (Java 21): creation APIs, 100k concurrent sleeping tasks vs a platform pool,
 * mounting on different carriers, Semaphore as a concurrency limiter, pinning with synchronized
 * (JDK 21–23) vs ReentrantLock, CPU-bound work gets no speed-up.
 * Run: java VirtualThreadsDemo.java
 */
public class VirtualThreadsDemo {
    static void p(String label, Object value) { System.out.printf("%-58s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== Creating virtual threads =====");
        Thread v1 = Thread.ofVirtual().name("vt-", 0).start(() -> { });
        Thread v2 = Thread.startVirtualThread(() -> { });
        Thread v3 = Thread.ofVirtual().unstarted(() -> { });
        v1.join(); v2.join();
        p("isVirtual / isDaemon / state of unstarted", v1.isVirtual() + " / " + v1.isDaemon() + " / " + v3.getState());
        Thread.ofVirtual().start(() -> p("toString() shows the carrier", Thread.currentThread())).join();

        System.out.println("\n===== 100,000 tasks that each block for 1 second =====");
        int n = 100_000;
        long t0 = System.nanoTime();
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < n; i++) exec.submit(() -> { Thread.sleep(Duration.ofSeconds(1)); return null; });
        }
        p("virtual threads: total time", ms(t0) + " ms ✔");
        t0 = System.nanoTime();
        int platformTasks = 2_000;
        try (ExecutorService exec = Executors.newFixedThreadPool(200)) {
            for (int i = 0; i < platformTasks; i++) exec.submit(() -> { Thread.sleep(Duration.ofSeconds(1)); return null; });
        }
        p("platform pool of 200, only 2,000 tasks: total time", ms(t0) + " ms  (≈ 2000/200 × 1s)");

        System.out.println("\n===== A virtual thread can resume on a DIFFERENT carrier =====");
        Set<String> carriersSeen = ConcurrentHashMap.newKeySet();
        Thread hopper = Thread.ofVirtual().start(() -> {
            for (int i = 0; i < 50; i++) {
                carriersSeen.add(carrierOf(Thread.currentThread()));
                try { Thread.sleep(5); } catch (InterruptedException ignored) { }   // unmount; remount later
            }
        });
        try (ExecutorService noise = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 1_000; i++) noise.submit(() -> { long x = 0; for (int k = 0; k < 200_000; k++) x += k; return x; });
            hopper.join();
        }
        p("carriers one virtual thread ran on during 50 sleeps", carriersSeen);

        System.out.println("\n===== Limit concurrency with a Semaphore (not with a pool) =====");
        Semaphore dbPermits = new Semaphore(10);
        AtomicInteger inFlight = new AtomicInteger(), maxInFlight = new AtomicInteger();
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 1_000; i++) exec.submit(() -> {
                dbPermits.acquire();
                try { maxInFlight.accumulateAndGet(inFlight.incrementAndGet(), Math::max); Thread.sleep(10); inFlight.decrementAndGet(); }
                finally { dbPermits.release(); }
                return null;
            });
        }
        p("1,000 virtual threads, max concurrent 'DB calls'", maxInFlight.get() + " ✔");

        System.out.println("\n===== Pinning: blocking inside synchronized (JDK 21–23) =====");
        int carriers = Runtime.getRuntime().availableProcessors();
        p("carrier threads (≈ cores)", carriers);
        p("synchronized + sleep(100ms), 8 × carriers tasks", pinningTime(true, carriers * 8) + " ms  ← carriers PINNED, tasks run in waves");
        p("ReentrantLock + sleep(100ms), same tasks", pinningTime(false, carriers * 8) + " ms  ← virtual threads unmount ✔");
        System.out.println("   (each task uses its OWN lock, so there is no contention: the slowdown is pure pinning.");
        System.out.println("    On JDK 24+ (JEP 491) both lines are fast. Detect pinning with JFR jdk.VirtualThreadPinned.)");

        System.out.println("\n===== CPU-bound work: no magic =====");
        long cpuVirtual = cpuBound(Executors.newVirtualThreadPerTaskExecutor());
        long cpuPlatform = cpuBound(Executors.newFixedThreadPool(carriers));
        p("16 CPU-heavy tasks: virtual / platform(cores)", cpuVirtual + " ms / " + cpuPlatform + " ms  (similar: still " + carriers + " cores)");
    }

    static String carrierOf(Thread vt) {
        String s = vt.toString();                    // VirtualThread[#29]/runnable@ForkJoinPool-1-worker-2
        int at = s.indexOf('@');
        return at < 0 ? "?" : s.substring(at + 1);
    }

    static long pinningTime(boolean useSynchronized, int tasks) throws InterruptedException {
        long t0 = System.nanoTime();
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < tasks; i++) {
                Object mon = new Object();
                ReentrantLock lock = new ReentrantLock();
                exec.submit(() -> {
                    if (useSynchronized) { synchronized (mon) { sleep(100); } }
                    else { lock.lock(); try { sleep(100); } finally { lock.unlock(); } }
                });
            }
        }
        return ms(t0);
    }

    static long cpuBound(ExecutorService exec) {
        long t0 = System.nanoTime();
        try (exec) {
            for (int i = 0; i < 16; i++) exec.submit(() -> { double x = 0; for (int k = 0; k < 20_000_000; k++) x += Math.sqrt(k); return x; });
        }
        return ms(t0);
    }

    static long ms(long t0) { return (System.nanoTime() - t0) / 1_000_000; }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
