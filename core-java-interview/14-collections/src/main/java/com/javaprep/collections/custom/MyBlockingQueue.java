package com.javaprep.collections.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.*;

/**
 * MyBlockingQueue — bounded blocking queue, the same design as ArrayBlockingQueue:
 *   one ReentrantLock + two Conditions (notEmpty, notFull) over a circular array.
 *
 *   put(e)   : while (full)  notFull.await();  enqueue;  notEmpty.signal();
 *   take()   : while (empty) notEmpty.await(); dequeue;  notFull.signal();
 *
 * Why `while` and not `if`?  Spurious wake-ups, and another consumer may grab the item first.
 * Also included: a version using synchronized + wait/notifyAll (the pre-Java-5 way).
 *
 * Run: java MyBlockingQueue.java
 */
public class MyBlockingQueue<E> {
    private final Object[] items;
    private int takeIndex, putIndex, count;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition notEmpty = lock.newCondition();
    private final Condition notFull = lock.newCondition();

    public MyBlockingQueue(int capacity) { items = new Object[capacity]; }

    private void enqueue(E e) {
        items[putIndex] = e;
        if (++putIndex == items.length) putIndex = 0;   // wrap
        count++;
        notEmpty.signal();
    }
    @SuppressWarnings("unchecked")
    private E dequeue() {
        E e = (E) items[takeIndex];
        items[takeIndex] = null;
        if (++takeIndex == items.length) takeIndex = 0;
        count--;
        notFull.signal();
        return e;
    }

    public void put(E e) throws InterruptedException {
        Objects.requireNonNull(e);
        lock.lockInterruptibly();
        try {
            while (count == items.length) notFull.await();
            enqueue(e);
        } finally { lock.unlock(); }
    }

    public E take() throws InterruptedException {
        lock.lockInterruptibly();
        try {
            while (count == 0) notEmpty.await();
            return dequeue();
        } finally { lock.unlock(); }
    }

    public boolean offer(E e) {
        Objects.requireNonNull(e);
        lock.lock();
        try { if (count == items.length) return false; enqueue(e); return true; }
        finally { lock.unlock(); }
    }

    public boolean offer(E e, long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            while (count == items.length) {
                if (nanos <= 0) return false;
                nanos = notFull.awaitNanos(nanos);
            }
            enqueue(e);
            return true;
        } finally { lock.unlock(); }
    }

    public E poll(long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = unit.toNanos(timeout);
        lock.lockInterruptibly();
        try {
            while (count == 0) {
                if (nanos <= 0) return null;
                nanos = notEmpty.awaitNanos(nanos);
            }
            return dequeue();
        } finally { lock.unlock(); }
    }

    public int size() { lock.lock(); try { return count; } finally { lock.unlock(); } }

    // ------------- classic monitor version -------------
    static final class MonitorQueue<E> {
        private final Deque<E> q = new ArrayDeque<>();
        private final int cap;
        MonitorQueue(int cap) { this.cap = cap; }
        synchronized void put(E e) throws InterruptedException {
            while (q.size() == cap) wait();
            q.addLast(e);
            notifyAll();             // notifyAll: producers & consumers share ONE wait-set
        }
        synchronized E take() throws InterruptedException {
            while (q.isEmpty()) wait();
            E e = q.removeFirst();
            notifyAll();
            return e;
        }
    }

    public static void main(String[] args) throws Exception {
        MyBlockingQueue<Integer> q = new MyBlockingQueue<>(3);
        System.out.println("offer x4 on capacity 3: " + q.offer(1) + " " + q.offer(2) + " " + q.offer(3) + " " + q.offer(4));
        System.out.println("offer(5, 100ms) when full: " + q.offer(5, 100, TimeUnit.MILLISECONDS));
        System.out.println("take x3: " + q.take() + " " + q.take() + " " + q.take());
        System.out.println("poll(100ms) when empty: " + q.poll(100, TimeUnit.MILLISECONDS));

        // 4 producers, 4 consumers, 200k items, tiny buffer → lots of blocking
        MyBlockingQueue<Integer> bq = new MyBlockingQueue<>(16);
        int producers = 4, consumers = 4, perProducer = 50_000;
        AtomicLong sum = new AtomicLong();
        ExecutorService pool = Executors.newFixedThreadPool(producers + consumers);
        for (int p = 0; p < producers; p++) pool.submit(() -> {
            for (int i = 1; i <= perProducer; i++) bq.put(i);
            return null;
        });
        List<Future<?>> cs = new ArrayList<>();
        for (int c = 0; c < consumers; c++) cs.add(pool.submit(() -> {
            for (int i = 0; i < perProducer; i++) sum.addAndGet(bq.take());
            return null;
        }));
        for (Future<?> f : cs) f.get(60, TimeUnit.SECONDS);
        pool.shutdown();
        long expected = (long) producers * perProducer * (perProducer + 1) / 2;
        System.out.println("producer/consumer: sum=" + sum.get() + " expected=" + expected + (sum.get() == expected ? " ✔" : " ✘") + " remaining=" + bq.size());

        MonitorQueue<String> mq = new MonitorQueue<>(1);
        Thread t = new Thread(() -> { try { mq.put("a"); mq.put("b"); } catch (InterruptedException ignored) {} });
        t.start();
        System.out.println("monitor queue take: " + mq.take() + " " + mq.take() + " ✔");
        t.join();
    }
}
