package com.javaprep.concurrency.demos;

import java.util.concurrent.*;
import java.util.concurrent.locks.*;

/**
 * Interrupts: flag semantics, interrupted() vs isInterrupted(), which calls are interruptible,
 * restoring the flag, cooperative cancellation, Future.cancel(true), shutdownNow().
 * Run: java InterruptDemo.java
 */
public class InterruptDemo {
    static void p(String label, Object value) { System.out.printf("%-52s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== Flag semantics =====");
        Thread.currentThread().interrupt();
        p("isInterrupted() (does not clear)", Thread.currentThread().isInterrupted());
        p("isInterrupted() again", Thread.currentThread().isInterrupted());
        p("Thread.interrupted() (reads AND clears)", Thread.interrupted());
        p("Thread.interrupted() again", Thread.interrupted());

        System.out.println("\n===== Interrupting a sleeping thread =====");
        Thread sleeper = new Thread(() -> {
            try { Thread.sleep(10_000); }
            catch (InterruptedException e) {
                p("sleep threw InterruptedException; flag now", Thread.currentThread().isInterrupted() + "  (cleared!)");
                Thread.currentThread().interrupt();          // restore
                p("after restoring", Thread.currentThread().isInterrupted());
            }
        });
        sleeper.start(); Thread.sleep(100); sleeper.interrupt(); sleeper.join();

        System.out.println("\n===== Interrupt before sleep: sleep throws immediately =====");
        Thread.currentThread().interrupt();
        long t0 = System.nanoTime();
        try { Thread.sleep(5_000); } catch (InterruptedException e) { p("sleep(5000) with flag already set threw after", (System.nanoTime() - t0) / 1_000_000 + " ms"); }

        System.out.println("\n===== Cooperative cancellation of a CPU loop =====");
        Thread cruncher = new Thread(() -> {
            long n = 0;
            while (!Thread.currentThread().isInterrupted()) n++;
            p("loop saw the flag and stopped after", n + " iterations");
        });
        cruncher.start(); Thread.sleep(50); cruncher.interrupt(); cruncher.join();

        System.out.println("\n===== Which waits are interruptible? =====");
        Object mon = new Object();
        ReentrantLock lock = new ReentrantLock();
        BlockingQueue<Integer> q = new ArrayBlockingQueue<>(1);
        p("BlockingQueue.take()", interruptOutcome(() -> q.take()));
        p("Object.wait()", interruptOutcome(() -> { synchronized (mon) { mon.wait(); } return null; }));
        lock.lock();
        try {
            p("ReentrantLock.lockInterruptibly() (lock held by main)", interruptOutcome(() -> { lock.lockInterruptibly(); lock.unlock(); return null; }));
            p("ReentrantLock.lock() (NOT interruptible)", interruptOutcome(() -> { lock.lock(); lock.unlock(); return null; }));
        } finally { lock.unlock(); }
        synchronized (mon) {
            p("entering synchronized (NOT interruptible)", interruptOutcome(() -> { synchronized (mon) { } return null; }));
        }
        p("LockSupport.park() (returns, no exception)", interruptOutcome(() -> { LockSupport.park(); return "returned, flag=" + Thread.currentThread().isInterrupted(); }));

        System.out.println("\n===== Future.cancel(true) and shutdownNow() interrupt tasks =====");
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            Future<?> f = pool.submit(() -> {
                try { Thread.sleep(10_000); } catch (InterruptedException e) { p("task interrupted by cancel(true)", "✔"); }
            });
            Thread.sleep(100);
            p("cancel(true) returned", f.cancel(true) + ", isCancelled=" + f.isCancelled());
            try { f.get(); } catch (CancellationException e) { p("get() on cancelled future", "CancellationException"); }
            pool.submit(() -> { try { Thread.sleep(10_000); } catch (InterruptedException e) { p("task interrupted by shutdownNow()", "✔"); } });
            Thread.sleep(100);
            p("shutdownNow() returned queued tasks", pool.shutdownNow().size());
        }

        System.out.println("\n===== Anti-pattern: swallowing the interrupt =====");
        Thread swallow = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try { Thread.sleep(50); } catch (InterruptedException ignored) { /* flag cleared, loop continues forever! */ break; }
            }
        });
        swallow.start(); swallow.interrupt(); swallow.join(1000);
        p("(demo breaks out; without 'break' it would loop forever)", "always restore or propagate");
    }

    /** Starts a thread running the action, interrupts it after 100 ms, reports what happened. */
    static String interruptOutcome(Callable<Object> action) throws InterruptedException {
        String[] result = {"still blocked after interrupt ✘"};
        Thread t = new Thread(() -> {
            try { Object r = action.call(); result[0] = r == null ? "completed" : r.toString(); }
            catch (InterruptedException e) { result[0] = "InterruptedException ✔"; }
            catch (Exception e) { result[0] = e.toString(); }
        });
        t.setDaemon(true);
        t.start();
        Thread.sleep(100);
        t.interrupt();
        t.join(300);
        return t.isAlive() ? "still blocked after interrupt (not interruptible)" : result[0];
    }
}
