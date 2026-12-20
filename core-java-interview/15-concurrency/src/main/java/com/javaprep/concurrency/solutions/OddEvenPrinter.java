package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

/**
 * Two threads print 1..N alternately (odd thread, even thread) — the most-asked multithreading coding question.
 * Three solutions: (1) synchronized + wait/notify, (2) two Semaphores, (3) ReentrantLock + Condition.
 */
public class OddEvenPrinter {
    interface Printer { void run(int n, List<Integer> out) throws InterruptedException; }

    /** 1) monitor: a shared counter; each thread waits while it's not its turn. */
    static void waitNotify(int n, List<Integer> out) throws InterruptedException {
        Object lock = new Object();
        int[] next = {1};
        Thread odd = new Thread(() -> loop(lock, next, n, 1, out)), even = new Thread(() -> loop(lock, next, n, 0, out));
        odd.start(); even.start(); odd.join(); even.join();
    }
    static void loop(Object lock, int[] next, int n, int parity, List<Integer> out) {
        synchronized (lock) {
            while (next[0] <= n) {
                if (next[0] % 2 == parity) { out.add(next[0]++); lock.notifyAll(); }
                else try { lock.wait(); } catch (InterruptedException e) { return; }
            }
            lock.notifyAll();
        }
    }

    /** 2) semaphores: odd starts with 1 permit, even with 0; each releases the other's semaphore. */
    static void semaphores(int n, List<Integer> out) throws InterruptedException {
        Semaphore oddTurn = new Semaphore(1), evenTurn = new Semaphore(0);
        Thread odd = new Thread(() -> { try { for (int i = 1; i <= n; i += 2) { oddTurn.acquire(); out.add(i); evenTurn.release(); } } catch (InterruptedException ignored) { } });
        Thread even = new Thread(() -> { try { for (int i = 2; i <= n; i += 2) { evenTurn.acquire(); out.add(i); oddTurn.release(); } } catch (InterruptedException ignored) { } });
        odd.start(); even.start(); odd.join(); even.join();
    }

    /** 3) lock + one condition per thread: signal exactly the other thread (no thundering herd). */
    static void lockCondition(int n, List<Integer> out) throws InterruptedException {
        ReentrantLock lock = new ReentrantLock();
        Condition oddC = lock.newCondition(), evenC = lock.newCondition();
        int[] next = {1};
        Runnable odd = () -> worker(lock, oddC, evenC, next, n, 1, out), even = () -> worker(lock, evenC, oddC, next, n, 0, out);
        Thread a = new Thread(odd), b = new Thread(even);
        a.start(); b.start(); a.join(); b.join();
    }
    static void worker(ReentrantLock lock, Condition mine, Condition other, int[] next, int n, int parity, List<Integer> out) {
        lock.lock();
        try {
            while (next[0] <= n) {
                while (next[0] <= n && next[0] % 2 != parity) mine.await();
                if (next[0] <= n) { out.add(next[0]++); other.signal(); }
            }
            other.signal();
        } catch (InterruptedException ignored) {
        } finally { lock.unlock(); }
    }

    public static void main(String[] args) throws Exception {
        int n = 20_000;
        List<Integer> expected = new ArrayList<>(); for (int i = 1; i <= n; i++) expected.add(i);
        Map<String, Printer> impls = new LinkedHashMap<>();
        impls.put("synchronized + wait/notifyAll", OddEvenPrinter::waitNotify);
        impls.put("two Semaphores", OddEvenPrinter::semaphores);
        impls.put("ReentrantLock + 2 Conditions", OddEvenPrinter::lockCondition);
        for (var e : impls.entrySet()) {
            List<Integer> out = Collections.synchronizedList(new ArrayList<>());
            long t0 = System.nanoTime();
            e.getValue().run(n, out);
            boolean ok = out.equals(expected);
            System.out.printf("%-32s first 10 = %s … strictly 1..%d %s (%d ms)%n", e.getKey(), out.subList(0, 10), n, ok ? "✔" : "✘", (System.nanoTime() - t0) / 1_000_000);
            if (!ok) throw new AssertionError(e.getKey());
        }
    }
}
