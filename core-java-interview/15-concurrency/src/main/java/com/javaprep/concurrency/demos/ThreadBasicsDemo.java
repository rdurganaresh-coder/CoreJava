package com.javaprep.concurrency.demos;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/**
 * Thread creation (6 ways), lifecycle states, join, daemon, names/ids/priority, uncaught handlers,
 * Java 21 Thread.Builder, start() vs run(), starting twice.
 * Run: java ThreadBasicsDemo.java
 */
public class ThreadBasicsDemo {
    static void p(String label, Object value) { System.out.printf("%-44s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== 6 ways to run code on another thread =====");
        class MyThread extends Thread { public void run() { System.out.println("  1. subclass Thread → " + getName()); } }
        Thread t1 = new MyThread(); t1.start(); t1.join();
        Thread t2 = new Thread(() -> System.out.println("  2. Runnable lambda → " + Thread.currentThread().getName()), "worker-2");
        t2.start(); t2.join();
        try (ExecutorService pool = Executors.newFixedThreadPool(1)) {
            Future<String> f = pool.submit(() -> "  3. Callable via ExecutorService → " + Thread.currentThread().getName());
            System.out.println(f.get());
        }
        Thread t4 = Thread.ofPlatform().name("builder-", 7).start(() -> System.out.println("  4. Thread.ofPlatform() → " + Thread.currentThread().getName()));
        t4.join();
        Thread t5 = Thread.ofVirtual().name("vt-", 1).start(() -> System.out.println("  5. Thread.ofVirtual() → " + Thread.currentThread()));
        t5.join();
        System.out.println(CompletableFuture.supplyAsync(() -> "  6. CompletableFuture.supplyAsync → " + Thread.currentThread().getName()).join());

        System.out.println("\n===== start() vs run() =====");
        Thread r = new Thread(() -> System.out.println("  running on: " + Thread.currentThread().getName()), "the-new-thread");
        r.run();      // runs on main!
        r.start(); r.join();
        try { r.start(); } catch (IllegalThreadStateException e) { p("start() a second time", "IllegalThreadStateException"); }

        System.out.println("\n===== Lifecycle states =====");
        Object lock = new Object();
        Thread s = new Thread(() -> {
            synchronized (lock) { try { lock.wait(); } catch (InterruptedException ignored) { } }   // WAITING
            try { Thread.sleep(200); } catch (InterruptedException ignored) { }                      // TIMED_WAITING
            synchronized (lock) { }                                                                   // maybe BLOCKED
        });
        p("after new", s.getState());
        s.start();
        Thread.sleep(100);
        p("inside lock.wait()", s.getState());
        synchronized (lock) { lock.notify(); }
        Thread.sleep(100);
        p("inside sleep(200)", s.getState());
        synchronized (lock) {
            Thread.sleep(250);                                   // s finishes sleeping and tries to enter → BLOCKED
            p("trying to enter a held monitor", s.getState());
        }
        s.join();
        p("after run() returns", s.getState());

        System.out.println("\n===== join with timeout =====");
        Thread slow = new Thread(() -> sleep(500));
        slow.start();
        p("join(Duration.ofMillis(100)) returned", slow.join(Duration.ofMillis(100)) + "  (still alive=" + slow.isAlive() + ")");
        slow.join();

        System.out.println("\n===== Properties =====");
        Thread x = new Thread(() -> { });
        p("default name / threadId", x.getName() + " / " + x.threadId());
        p("priority (MIN/NORM/MAX = 1/5/10)", x.getPriority());
        p("daemon inherited from main?", x.isDaemon());
        x.setDaemon(true);
        p("setDaemon(true) before start → isDaemon", x.isDaemon());
        Thread v = Thread.ofVirtual().unstarted(() -> { });
        p("virtual: isDaemon / priority / isVirtual", v.isDaemon() + " / " + v.getPriority() + " / " + v.isVirtual());
        p("Thread.holdsLock(lock) outside sync", Thread.holdsLock(lock));
        synchronized (lock) { p("Thread.holdsLock(lock) inside sync", Thread.holdsLock(lock)); }

        System.out.println("\n===== Uncaught exceptions =====");
        Thread bad = new Thread(() -> { throw new IllegalStateException("boom"); }, "bad-thread");
        bad.setUncaughtExceptionHandler((th, ex) -> p("handler caught in " + th.getName(), ex));
        bad.start(); bad.join();
        try (ExecutorService pool = Executors.newSingleThreadExecutor()) {
            Future<?> f = pool.submit(() -> { throw new IllegalStateException("hidden in Future"); });
            try { f.get(); } catch (ExecutionException e) { p("submit(): exception only visible via get()", e.getCause()); }
        }

        System.out.println("\n===== Daemon threads die with the JVM =====");
        Thread d = new Thread(() -> { while (true) sleep(1_000); }, "daemon-cleaner");
        d.setDaemon(true);
        d.start();
        p("daemon thread running, main finishing", "JVM exits anyway ✔");
    }

    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
