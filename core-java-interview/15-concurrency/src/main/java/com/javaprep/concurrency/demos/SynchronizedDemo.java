package com.javaprep.concurrency.demos;

import java.util.*;
import java.util.concurrent.*;

/**
 * Race conditions, synchronized (method / static / block), reentrancy, static vs instance locks,
 * wait/notify ping-pong, IllegalMonitorStateException, notify vs notifyAll.
 * Run: java SynchronizedDemo.java
 */
public class SynchronizedDemo {
    static void p(String label, Object value) { System.out.printf("%-48s %s%n", label, value); }

    static class Counter {
        int unsafe;
        int safe;
        private final Object lock = new Object();
        void incUnsafe() { unsafe++; }
        void incSafe() { synchronized (lock) { safe++; } }
    }

    static class Reentrant {
        synchronized int outer(int depth) { return depth == 0 ? 0 : 1 + inner(depth - 1); }
        synchronized int inner(int depth) { return outer(depth); }   // re-enters the same monitor
    }

    static class StaticVsInstance {
        static synchronized void staticMethod(CountDownLatch inside, CountDownLatch release) throws InterruptedException { inside.countDown(); release.await(); }
        synchronized boolean instanceMethod() { return true; }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("===== Race condition on count++ =====");
        Counter c = new Counter();
        int threads = 4, per = 250_000;
        runConcurrently(threads, () -> { for (int i = 0; i < per; i++) { c.incUnsafe(); c.incSafe(); } });
        p("expected", threads * per);
        p("unsynchronized count++", c.unsafe + (c.unsafe == threads * per ? " (got lucky)" : "  ← lost updates ✘"));
        p("synchronized count++", c.safe + " ✔");

        System.out.println("\n===== Reentrancy =====");
        p("synchronized outer→inner→outer… depth 10", new Reentrant().outer(10) + " (no self-deadlock ✔)");

        System.out.println("\n===== Static and instance locks are DIFFERENT locks =====");
        CountDownLatch inside = new CountDownLatch(1), release = new CountDownLatch(1);
        StaticVsInstance obj = new StaticVsInstance();
        Thread holder = new Thread(() -> { try { StaticVsInstance.staticMethod(inside, release); } catch (InterruptedException ignored) { } });
        holder.start(); inside.await();
        p("instance method while static lock is held", obj.instanceMethod() + " (not blocked ✔)");
        release.countDown(); holder.join();

        System.out.println("\n===== wait/notify ping-pong (strict alternation) =====");
        PingPong pp = new PingPong();
        Thread ping = new Thread(() -> pp.play("ping", true, 3));
        Thread pong = new Thread(() -> pp.play("pong", false, 3));
        ping.start(); pong.start(); ping.join(); pong.join();
        System.out.println();

        System.out.println("\n===== wait()/notify() without holding the lock =====");
        Object o = new Object();
        try { o.wait(); } catch (IllegalMonitorStateException e) { p("o.wait() outside synchronized(o)", "IllegalMonitorStateException"); }
        try { o.notify(); } catch (IllegalMonitorStateException e) { p("o.notify() outside synchronized(o)", "IllegalMonitorStateException"); }

        System.out.println("\n===== sleep() keeps the lock, wait() releases it =====");
        Object mon = new Object();
        p("other thread could enter while holder sleep()s?", canEnterWhile(mon, () -> Thread.sleep(300)));
        p("other thread could enter while holder wait()s?", canEnterWhile(mon, () -> mon.wait(300)));

        System.out.println("\n===== Bounded buffer with wait/notifyAll =====");
        BoundedBuffer<Integer> buf = new BoundedBuffer<>(4);
        long[] sum = {0};
        Thread prod = new Thread(() -> { try { for (int i = 1; i <= 10_000; i++) buf.put(i); } catch (InterruptedException ignored) { } });
        Thread cons = new Thread(() -> { try { for (int i = 0; i < 10_000; i++) sum[0] += buf.take(); } catch (InterruptedException ignored) { } });
        prod.start(); cons.start(); prod.join(); cons.join();
        p("sum of 1..10000 passed through capacity-4 buffer", sum[0] + (sum[0] == 50_005_000L ? " ✔" : " ✘"));
    }

    static class PingPong {
        private boolean pingTurn = true;
        synchronized void play(String word, boolean isPing, int times) {
            for (int i = 0; i < times; i++) {
                while (pingTurn != isPing) { try { wait(); } catch (InterruptedException e) { return; } }   // WHILE
                System.out.print(word + " ");
                pingTurn = !pingTurn;
                notifyAll();
            }
        }
    }

    static class BoundedBuffer<T> {
        private final Object[] items; private int head, tail, count;
        BoundedBuffer(int cap) { items = new Object[cap]; }
        synchronized void put(T x) throws InterruptedException {
            while (count == items.length) wait();
            items[tail] = x; tail = (tail + 1) % items.length; count++;
            notifyAll();
        }
        @SuppressWarnings("unchecked")
        synchronized T take() throws InterruptedException {
            while (count == 0) wait();
            T x = (T) items[head]; items[head] = null; head = (head + 1) % items.length; count--;
            notifyAll();
            return x;
        }
    }

    interface Blocking { void run() throws InterruptedException; }

    static boolean canEnterWhile(Object mon, Blocking holderAction) throws InterruptedException {
        CountDownLatch holding = new CountDownLatch(1);
        Thread holder = new Thread(() -> { synchronized (mon) { holding.countDown(); try { holderAction.run(); } catch (InterruptedException ignored) { } } });
        holder.start(); holding.await();
        boolean[] entered = {false};
        Thread other = new Thread(() -> { synchronized (mon) { entered[0] = true; } });
        other.start(); other.join(100);
        boolean result = entered[0];
        holder.join(); other.join();
        return result;
    }

    static void runConcurrently(int n, Runnable r) throws InterruptedException {
        CountDownLatch start = new CountDownLatch(1);
        List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < n; i++) { Thread t = new Thread(() -> { try { start.await(); } catch (InterruptedException ignored) { } r.run(); }); ts.add(t); t.start(); }
        start.countDown();
        for (Thread t : ts) t.join();
    }
}
