package com.javaprep.concurrency.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * Five classic spin locks (from "The Art of Multiprocessor Programming"), each a working java.util.concurrent.locks.Lock:
 *
 *   TASLock      test-and-set: getAndSet(true) in a loop — every spin is a WRITE → cache-line ping-pong
 *   TTASLock     test-and-test-and-set + exponential back-off: spin on a READ (local cache), CAS only when it looks free
 *   TicketLock   FIFO fairness: take a ticket (getAndIncrement), wait until nowServing == my ticket
 *   CLHLock      queue lock: spin on the PREDECESSOR's node flag (implicit list, each thread spins on a different location)
 *   MCSLock      queue lock: spin on MY OWN node; the releaser hands over explicitly (best on NUMA)
 *
 * AQS (MyAQS.java) is a CLH variant that PARKS instead of spinning. Spinning only makes sense for very short
 * critical sections; with more threads than cores, spinning burns the CPU the lock holder needs.
 * Run: java MySpinLocks.java
 */
public class MySpinLocks {

    abstract static class SpinLock implements Lock {
        public void lockInterruptibly() { lock(); }
        public boolean tryLock(long t, TimeUnit u) { throw new UnsupportedOperationException(); }
        public Condition newCondition() { throw new UnsupportedOperationException(); }
    }

    static final class TASLock extends SpinLock {
        private final AtomicBoolean state = new AtomicBoolean();
        public void lock() { while (state.getAndSet(true)) Thread.onSpinWait(); }
        public boolean tryLock() { return !state.getAndSet(true); }
        public void unlock() { state.set(false); }
    }

    static final class TTASLock extends SpinLock {
        private final AtomicBoolean state = new AtomicBoolean();
        public void lock() {
            int backoff = 1;
            for (;;) {
                while (state.get()) Thread.onSpinWait();                   // spin on a cached READ
                if (!state.getAndSet(true)) return;                        // looked free → try to grab it
                for (int i = 0; i < backoff; i++) Thread.onSpinWait();     // lost the race → back off
                if (backoff < 1 << 10) backoff <<= 1;
            }
        }
        public boolean tryLock() { return !state.get() && !state.getAndSet(true); }
        public void unlock() { state.set(false); }
    }

    static final class TicketLock extends SpinLock {
        private final AtomicInteger nextTicket = new AtomicInteger();
        private volatile int nowServing;
        public void lock() { int my = nextTicket.getAndIncrement(); while (nowServing != my) Thread.onSpinWait(); }
        public boolean tryLock() { int s = nowServing; return nextTicket.compareAndSet(s, s + 1); }
        public void unlock() { nowServing = nowServing + 1; }              // only the holder writes it
    }

    static final class CLHLock extends SpinLock {
        private static final class QNode { volatile boolean locked; }
        private final AtomicReference<QNode> tail = new AtomicReference<>(new QNode());
        private final ThreadLocal<QNode> myNode = ThreadLocal.withInitial(QNode::new), myPred = new ThreadLocal<>();
        public void lock() {
            QNode node = myNode.get();
            node.locked = true;
            QNode pred = tail.getAndSet(node);                             // join the implicit queue
            myPred.set(pred);
            while (pred.locked) Thread.onSpinWait();                       // spin on the predecessor's flag
        }
        public boolean tryLock() { throw new UnsupportedOperationException(); }
        public void unlock() {
            QNode node = myNode.get();
            node.locked = false;                                           // successor stops spinning
            myNode.set(myPred.get());                                      // recycle the predecessor's node
        }
    }

    static final class MCSLock extends SpinLock {
        private static final class QNode { volatile boolean locked; volatile QNode next; }
        private final AtomicReference<QNode> tail = new AtomicReference<>();
        private final ThreadLocal<QNode> myNode = ThreadLocal.withInitial(QNode::new);
        public void lock() {
            QNode node = myNode.get();
            node.next = null;
            QNode pred = tail.getAndSet(node);
            if (pred != null) {
                node.locked = true;
                pred.next = node;                                          // tell the predecessor who we are
                while (node.locked) Thread.onSpinWait();                   // spin on MY OWN flag
            }
        }
        public boolean tryLock() { throw new UnsupportedOperationException(); }
        public void unlock() {
            QNode node = myNode.get();
            if (node.next == null) {
                if (tail.compareAndSet(node, null)) return;                // nobody waiting
                while (node.next == null) Thread.onSpinWait();             // a successor is linking itself in
            }
            node.next.locked = false;                                      // explicit hand-over
        }
    }

    static long counter;

    public static void main(String[] args) throws Exception {
        int threads = Math.max(2, Runtime.getRuntime().availableProcessors()), per = 200_000;
        System.out.printf("%d threads × %,d lock/unlock around counter++ (threads = cores, so spinning is reasonable)%n", threads, per);
        Map<String, Lock> locks = new LinkedHashMap<>();
        locks.put("TASLock", new TASLock());
        locks.put("TTASLock (+backoff)", new TTASLock());
        locks.put("TicketLock (FIFO)", new TicketLock());
        locks.put("CLHLock (queue)", new CLHLock());
        locks.put("MCSLock (queue)", new MCSLock());
        locks.put("ReentrantLock (parks)", new ReentrantLock());
        int failures = 0;
        for (Map.Entry<String, Lock> e : locks.entrySet()) {
            Lock lock = e.getValue();
            counter = 0;
            CountDownLatch go = new CountDownLatch(1);
            List<Thread> ts = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                Thread t = new Thread(() -> { try { go.await(); } catch (InterruptedException ignored) { } for (int k = 0; k < per; k++) { lock.lock(); try { counter++; } finally { lock.unlock(); } } });
                ts.add(t); t.start();
            }
            long t0 = System.nanoTime(); go.countDown(); for (Thread t : ts) t.join();
            long expected = (long) threads * per;
            boolean ok = counter == expected;
            if (!ok) failures++;
            System.out.printf("  %-24s counter=%,d %s  %4d ms%n", e.getKey(), counter, ok ? "✔ mutual exclusion holds" : "✘", (System.nanoTime() - t0) / 1_000_000);
        }
        if (failures > 0) throw new AssertionError();
    }
}
