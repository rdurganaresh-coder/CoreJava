package com.javaprep.concurrency.practice;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Queue;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.IntStream;

import static com.javaprep.concurrency.practice.Waits.awaitState;

/**
 * concurrency-in-practice, part 3: producer–consumer, "find the bugs".
 *
 * <p>Ported from {@code producer_consumer/basic} (wait/notify on a shared LinkedList) and
 * {@code producer_consumer/advanced} (a ReentrantLock Buffer that rejects when full). The original
 * logic is reproduced exactly, with the Thread.sleep calls and println removed so the runs are fast and
 * deterministic, and each bug is made to happen on purpose. Two fixed versions follow.
 * For four more correct buffers (Conditions, Semaphores, …) see {@code solutions/ProducerConsumerVariants}.
 */
public class ProducerConsumerReview {

    // ======================= ORIGINAL basic (synchronized + wait/notify) =======================

    static final class BasicProducer extends Thread {
        final Queue<Integer> queue;
        final int maxSize, cycles;
        final List<Integer> printed = new ArrayList<>();               // what the original printed as "Producing value: n"
        volatile boolean running = true;                               // Producer.ProducerState

        BasicProducer(Queue<Integer> queue, int maxSize, int cycles) {
            super("Producer");
            this.queue = queue;
            this.maxSize = maxSize;
            this.cycles = cycles;
        }

        @Override public void run() {
            int startingValue = 0, currentCycle = 0;
            while (currentCycle < cycles) {
                currentCycle++;
                try { produce(startingValue++); } catch (InterruptedException e) { return; }   // original: printStackTrace() and carry on
            }
            running = false;
            synchronized (queue) { queue.notifyAll(); }
        }

        private void produce(int startingValue) throws InterruptedException {
            synchronized (queue) {
                if (queue.size() <= maxSize) {                         // BUG: <= lets the queue reach maxSize + 1
                    printed.add(startingValue++);                      // BUG: prints n …
                    queue.add(startingValue);                          // … but adds n + 1
                } else {
                    queue.notifyAll();
                    queue.wait();                                      // BUG: `if`, not `while`; the cycle is used up anyway
                }
            }
        }
    }

    static final class BasicConsumer extends Thread {
        final Queue<Integer> queue;
        final BasicProducer producer;
        final List<Integer> consumed = Collections.synchronizedList(new ArrayList<>());

        BasicConsumer(Queue<Integer> queue, BasicProducer producer) {
            super("Consumer");
            this.queue = queue;
            this.producer = producer;
        }

        @Override public void run() {
            while (producer.running) {                                 // BUG: stops when the PRODUCER stops, not when the queue is empty
                synchronized (queue) {
                    if (queue.isEmpty() && producer.running) {
                        queue.notifyAll();
                        try { queue.wait(); } catch (InterruptedException e) { return; }
                    } else {
                        consumed.add(queue.poll());                    // can be null if the producer stopped in between
                    }
                }
            }
        }
    }

    // ===================== ORIGINAL advanced (ReentrantLock Buffer that rejects) =====================

    static final class Buffer<T> {
        private final Queue<T> queue = new LinkedList<>();
        private final int capacity;
        private final ReentrantLock lock = new ReentrantLock(true);
        final AtomicBoolean isFull = new AtomicBoolean(false);        // written, never read
        final AtomicBoolean isEmpty = new AtomicBoolean(true);        // set to true, never back to false

        Buffer(int capacity) {
            if (capacity <= 0) throw new IllegalArgumentException("Buffer capacity can't be less or equal to 0");
            this.capacity = capacity;
        }

        boolean put(T e) {
            if (e == null) throw new IllegalArgumentException("Nulls not allowed");
            lock.lock();
            try {
                if (queue.size() == capacity) { isFull.set(true); return false; }   // "TODO here we lose value"
                queue.add(e);
                return true;
            } finally { lock.unlock(); }
        }

        T get() {
            lock.lock();
            try {
                T poll = queue.remove();                               // throws NoSuchElementException when empty
                if (queue.isEmpty()) isEmpty.set(true); else isFull.set(false);
                return poll;
            } finally { lock.unlock(); }
        }

        int size() { lock.lock(); try { return queue.size(); } finally { lock.unlock(); } }
    }

    static final class AdvancedProducer extends Thread {
        final Buffer<Integer> buffer;
        final int cycles;
        final AtomicBoolean isRunning = new AtomicBoolean();          // false until run() starts!
        int produced;

        AdvancedProducer(int cycles, Buffer<Integer> buffer) { super("Producer"); this.cycles = cycles; this.buffer = buffer; }

        @Override public void run() {
            int value = 0, currentCycle = 0;
            isRunning.set(true);
            while (currentCycle < cycles) {
                currentCycle++;
                boolean ok = buffer.put(value);
                value += ok ? 1 : 0;                                   // a failed put burns a cycle
                if (ok) produced++;
            }
            isRunning.set(false);
        }
    }

    static final class AdvancedConsumer extends Thread {
        final Buffer<Integer> buffer;
        final AdvancedProducer producer;
        final List<Integer> consumed = Collections.synchronizedList(new ArrayList<>());
        final AtomicInteger emptyPolls = new AtomicInteger();

        AdvancedConsumer(Buffer<Integer> buffer, AdvancedProducer producer) { super("Consumer"); this.buffer = buffer; this.producer = producer; }

        @Override public void run() {
            while (producer.isRunning.get()) {                         // producer::isRunning in the original
                try { consumed.add(buffer.get()); }
                catch (NoSuchElementException e) { emptyPolls.incrementAndGet(); }   // exception as control flow + busy polling
            }
        }
    }

    // ============================================ FIXES ============================================

    /** Fixed basic design: wait in a loop, exact capacity, and consumers drain after the producer finishes. */
    static final class FixedMonitorBuffer {
        private final Queue<Integer> queue = new LinkedList<>();
        private final int capacity;
        private boolean closed;
        int maxSeen;

        FixedMonitorBuffer(int capacity) { this.capacity = capacity; }

        synchronized void put(int x) throws InterruptedException {
            while (queue.size() == capacity) wait();                   // while, not if
            queue.add(x);
            maxSeen = Math.max(maxSeen, queue.size());
            notifyAll();
        }

        /** Returns null only when the producer has closed the buffer AND it is empty. */
        synchronized Integer take() throws InterruptedException {
            while (queue.isEmpty() && !closed) wait();
            Integer x = queue.poll();
            notifyAll();
            return x;
        }

        synchronized void close() { closed = true; notifyAll(); }
    }

    static List<Integer> sorted(List<Integer> l) { List<Integer> c = new ArrayList<>(l); Collections.sort(c); return c; }

    public static void main(String[] args) throws Exception {
        Check.section("1. Original basic: capacity and off-by-one bugs");
        Queue<Integer> q1 = new LinkedList<>();
        BasicProducer p1 = new BasicProducer(q1, 3, 10);
        p1.start();                                                    // no consumer: it fills up, then waits
        Check.eq("producer waits once the queue is 'full'", awaitState(p1, Thread.State.WAITING), true);
        synchronized (q1) {
            Check.eq("maxSize = 3, but the queue holds 4 (size <= maxSize)", q1.size(), 4);
            Check.eq("printed 'Producing value' 0,1,2,3", p1.printed, List.of(0, 1, 2, 3));
            Check.eq("…but actually added 1,2,3,4", new ArrayList<>(q1), List.of(1, 2, 3, 4));
        }
        p1.interrupt();
        p1.join();

        Check.section("2. Original basic: items lost when the producer finishes first");
        Queue<Integer> q2 = new LinkedList<>();
        BasicProducer p2 = new BasicProducer(q2, 3, 3);
        p2.run();                                                      // run to completion on this thread
        BasicConsumer c2 = new BasicConsumer(q2, p2);
        c2.start();
        c2.join();
        Check.eq("consumer sees running == false and exits", c2.consumed, List.of());
        Check.eq("3 produced items are never consumed", new ArrayList<>(q2), List.of(1, 2, 3));

        Check.section("3. Original advanced: the Buffer drops work and its flags lie");
        Buffer<Integer> b3 = new Buffer<>(3);
        AdvancedProducer p3 = new AdvancedProducer(5, b3);
        p3.run();                                                      // no consumer: puts 0,1,2 then fails twice
        Check.eq("5 cycles but only 3 values produced (failed puts burn cycles)", p3.produced, 3);
        Check.eq("isFull = true", b3.isFull.get(), true);
        Check.eq("isEmpty is STILL true with 3 items (never reset)", b3.isEmpty.get(), true);
        b3.get();
        Check.eq("after one get(): isFull false, isEmpty still true, size 2", b3.isFull.get() + "," + b3.isEmpty.get() + "," + b3.size(), "false,true,2");
        Check.throwsEx("get() on an empty buffer throws (used as control flow)", NoSuchElementException.class, () -> new Buffer<Integer>(1).get());
        Check.throwsEx("put(null)", IllegalArgumentException.class, () -> b3.put(null));

        Check.section("4. Original advanced: startup race on producer::isRunning");
        Buffer<Integer> b4 = new Buffer<>(3);
        AdvancedProducer p4 = new AdvancedProducer(10, b4);
        AdvancedConsumer c4 = new AdvancedConsumer(b4, p4);
        c4.start();                                                    // consumer checks BEFORE the producer's run() sets the flag
        c4.join();
        Check.eq("consumer exits immediately: isRunning is false until run() starts", c4.consumed.size(), 0);
        p4.start();
        p4.join();
        Check.eq("producer then fills the buffer that nobody reads", b4.size(), 3);
        // In the original, Main starts the producer first and the consumers right after, so this is a
        // real race: on a busy machine a consumer can see false and quit. Set the flag in the constructor
        // (or use a CountDownLatch) so "running" is true before any consumer can look.

        Check.section("5. Fix A: wait in a loop, exact capacity, drain after close()");
        int n = 10_000;
        FixedMonitorBuffer fixed = new FixedMonitorBuffer(3);
        List<Integer> gotA = Collections.synchronizedList(new ArrayList<>());
        Thread producerA = new Thread(() -> {
            try { for (int i = 0; i < n; i++) fixed.put(i); } catch (InterruptedException ignored) { }
            fixed.close();
        });
        List<Thread> consumersA = new ArrayList<>();
        for (int c = 0; c < 2; c++) consumersA.add(new Thread(() -> {
            try { for (Integer x; (x = fixed.take()) != null; ) gotA.add(x); } catch (InterruptedException ignored) { }
        }));
        consumersA.forEach(Thread::start);                             // consumers first: no startup race now
        producerA.start();
        producerA.join();
        for (Thread t : consumersA) t.join();
        Check.eq("every value 0..9999 consumed exactly once", sorted(gotA), IntStream.range(0, n).boxed().toList());
        Check.eq("queue never exceeded its capacity of 3", fixed.maxSeen <= 3, true);

        Check.section("6. Fix B: BlockingQueue + one poison pill per consumer");
        BlockingQueue<Integer> bq = new ArrayBlockingQueue<>(3);
        final int poison = -1;
        int consumers = 2;
        List<Integer> gotB = Collections.synchronizedList(new ArrayList<>());
        Thread producerB = new Thread(() -> {
            try {
                for (int i = 0; i < n; i++) bq.put(i);                 // blocks when full: nothing is dropped
                for (int c = 0; c < consumers; c++) bq.put(poison);    // tell every consumer to stop
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        });
        List<Thread> consumersB = new ArrayList<>();
        for (int c = 0; c < consumers; c++) consumersB.add(new Thread(() -> {
            try { for (int x; (x = bq.take()) != poison; ) gotB.add(x); }   // blocks when empty: no busy polling
            catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }));
        producerB.start();
        consumersB.forEach(Thread::start);
        producerB.join();
        for (Thread t : consumersB) t.join();
        Check.eq("every value consumed exactly once", sorted(gotB), IntStream.range(0, n).boxed().toList());
        Check.eq("queue empty at the end", bq.isEmpty(), true);
        Check.summary();
    }
}
