package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * Producer–consumer, the four classic implementations behind one interface, each verified with
 * 3 producers × 3 consumers × 30,000 items (sum must be exact, nothing lost or duplicated):
 *   1. synchronized + wait/notifyAll
 *   2. ReentrantLock + notFull/notEmpty Conditions
 *   3. Semaphores (empty slots / full slots) + a mutex
 *   4. java.util.concurrent BlockingQueue (what you should actually use)
 */
public class ProducerConsumerVariants {
    interface Buffer { void put(int x) throws InterruptedException; int take() throws InterruptedException; }

    static final class MonitorBuffer implements Buffer {
        private final int[] a; private int h, t, n;
        MonitorBuffer(int cap) { a = new int[cap]; }
        public synchronized void put(int x) throws InterruptedException { while (n == a.length) wait(); a[t] = x; t = (t + 1) % a.length; n++; notifyAll(); }
        public synchronized int take() throws InterruptedException { while (n == 0) wait(); int x = a[h]; h = (h + 1) % a.length; n--; notifyAll(); return x; }
    }
    static final class ConditionBuffer implements Buffer {
        private final int[] a; private int h, t, n;
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition notFull = lock.newCondition(), notEmpty = lock.newCondition();
        ConditionBuffer(int cap) { a = new int[cap]; }
        public void put(int x) throws InterruptedException { lock.lock(); try { while (n == a.length) notFull.await(); a[t] = x; t = (t + 1) % a.length; n++; notEmpty.signal(); } finally { lock.unlock(); } }
        public int take() throws InterruptedException { lock.lock(); try { while (n == 0) notEmpty.await(); int x = a[h]; h = (h + 1) % a.length; n--; notFull.signal(); return x; } finally { lock.unlock(); } }
    }
    static final class SemaphoreBuffer implements Buffer {
        private final int[] a; private int h, t;
        private final Semaphore empty, full = new Semaphore(0), mutex = new Semaphore(1);
        SemaphoreBuffer(int cap) { a = new int[cap]; empty = new Semaphore(cap); }
        public void put(int x) throws InterruptedException { empty.acquire(); mutex.acquire(); try { a[t] = x; t = (t + 1) % a.length; } finally { mutex.release(); } full.release(); }
        public int take() throws InterruptedException { full.acquire(); int x; mutex.acquire(); try { x = a[h]; h = (h + 1) % a.length; } finally { mutex.release(); } empty.release(); return x; }
    }
    static final class QueueBuffer implements Buffer {
        private final BlockingQueue<Integer> q;
        QueueBuffer(int cap) { q = new ArrayBlockingQueue<>(cap); }
        public void put(int x) throws InterruptedException { q.put(x); }
        public int take() throws InterruptedException { return q.take(); }
    }

    public static void main(String[] args) throws Exception {
        int producers = 3, consumers = 3, perProducer = 30_000;
        long total = (long) producers * perProducer, expectedSum = total * (total + 1) / 2;
        Map<String, Buffer> impls = new LinkedHashMap<>();
        impls.put("synchronized + wait/notifyAll", new MonitorBuffer(8));
        impls.put("ReentrantLock + 2 Conditions", new ConditionBuffer(8));
        impls.put("Semaphores (empty/full/mutex)", new SemaphoreBuffer(8));
        impls.put("ArrayBlockingQueue", new QueueBuffer(8));
        for (var e : impls.entrySet()) {
            Buffer buf = e.getValue();
            AtomicLong sum = new AtomicLong();
            boolean[] seen = new boolean[(int) total + 1];
            AtomicInteger dupes = new AtomicInteger();
            List<Thread> ts = new ArrayList<>();
            for (int p = 0; p < producers; p++) { final int base = p * perProducer; ts.add(new Thread(() -> { try { for (int i = 1; i <= perProducer; i++) buf.put(base + i); } catch (InterruptedException ignored) { } })); }
            for (int c = 0; c < consumers; c++) ts.add(new Thread(() -> { try { for (int i = 0; i < perProducer; i++) { int x = buf.take(); sum.addAndGet(x); synchronized (seen) { if (seen[x]) dupes.incrementAndGet(); seen[x] = true; } } } catch (InterruptedException ignored) { } }));
            long t0 = System.nanoTime();
            for (Thread t : ts) t.start();
            for (Thread t : ts) t.join();
            boolean ok = sum.get() == expectedSum && dupes.get() == 0;
            System.out.printf("%-32s sum exact, no duplicates %s  (%d ms)%n", e.getKey(), ok ? "✔" : "✘", (System.nanoTime() - t0) / 1_000_000);
            if (!ok) throw new AssertionError(e.getKey());
        }
    }
}
