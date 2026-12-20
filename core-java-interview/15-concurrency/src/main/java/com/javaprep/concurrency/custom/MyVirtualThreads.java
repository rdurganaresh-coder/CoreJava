package com.javaprep.concurrency.custom;

import jdk.internal.vm.Continuation;
import jdk.internal.vm.ContinuationScope;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * MyVirtualThreads — a working mini virtual-thread runtime built on the SAME internal class the JDK uses:
 * jdk.internal.vm.Continuation (a one-shot delimited continuation: run() mounts it, Continuation.yield() unmounts it).
 *
 *   MyVThread        = a Continuation + a state machine (RUNNABLE, RUNNING, PARKING, PARKED, TERMINATED)
 *   carriers         = N platform threads taking runnable MyVThreads from a scheduler queue (JDK: a ForkJoinPool)
 *   park()           = state PARKING → Continuation.yield → the carrier, after the yield returns, sets PARKED
 *                      (an unpark that raced in during PARKING makes the carrier resubmit instead) — the same
 *                      "yield first, publish PARKED afterwards" protocol as java.lang.VirtualThread
 *   sleep(ms)        = schedule unpark(this) on a timer, then park()
 *   join()/MyVLatch  = park until a condition, unparked by whoever completes it
 *   pinning          = yielding while holding a monitor throws "Pinned: MONITOR"; like JDK 21–23, we then
 *                      block the CARRIER instead (Thread.sleep) — watch throughput collapse
 *
 * Compile & run (the internal package must be exported):
 *   javac --add-exports java.base/jdk.internal.vm=ALL-UNNAMED MyVirtualThreads.java
 *   java  --add-exports java.base/jdk.internal.vm=ALL-UNNAMED MyVirtualThreads
 */
public class MyVirtualThreads {

    static final ContinuationScope SCOPE = new ContinuationScope("MyVirtualThreads");

    // ============================================================ scheduler
    static final class Scheduler {
        final LinkedBlockingQueue<MyVThread> runQueue = new LinkedBlockingQueue<>();
        final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "timer"); t.setDaemon(true); return t; });
        final Thread[] carriers;
        final AtomicLong mounts = new AtomicLong(), pinnedBlocks = new AtomicLong();
        static final ThreadLocal<MyVThread> CURRENT = new ThreadLocal<>();

        Scheduler(int n) {
            carriers = new Thread[n];
            for (int i = 0; i < n; i++) {
                carriers[i] = new Thread(this::carrierLoop, "carrier-" + i);
                carriers[i].setDaemon(true);
                carriers[i].start();
            }
        }
        void submit(MyVThread vt) { runQueue.add(vt); }

        private void carrierLoop() {
            while (true) {
                MyVThread vt;
                try { vt = runQueue.take(); } catch (InterruptedException e) { return; }
                vt.state.set(MyVThread.RUNNING);
                CURRENT.set(vt);
                mounts.incrementAndGet();
                vt.cont.run();                                  // MOUNT: runs until the body yields or finishes
                CURRENT.remove();
                if (vt.cont.isDone()) vt.terminate();
                else vt.afterYield();                           // UNMOUNTED: publish PARKED (or resubmit if unparked meanwhile)
            }
        }
    }

    // ============================================================ the virtual thread
    static final class MyVThread {
        static final int RUNNABLE = 0, RUNNING = 1, PARKING = 2, PARKED = 3, UNPARKED_WHILE_PARKING = 4, TERMINATED = 5;
        final Scheduler sched;
        final Continuation cont;
        final String name;
        final AtomicInteger state = new AtomicInteger(RUNNABLE);
        final AtomicBoolean permit = new AtomicBoolean();
        final List<MyVThread> joiners = new CopyOnWriteArrayList<>();
        final List<String> carriersUsed = new CopyOnWriteArrayList<>();

        MyVThread(Scheduler s, String name, Runnable body) {
            this.sched = s; this.name = name;
            this.cont = new Continuation(SCOPE, body);
        }
        static MyVThread start(Scheduler s, String name, Runnable body) { MyVThread vt = new MyVThread(s, name, body); s.submit(vt); return vt; }
        static MyVThread current() { return Scheduler.CURRENT.get(); }

        /** Block the virtual thread (not the carrier) until unpark(). */
        static void park() {
            MyVThread me = current();
            if (me.permit.getAndSet(false)) return;             // an unpark already arrived
            me.state.set(PARKING);
            boolean yielded;
            try { yielded = Continuation.yield(SCOPE); }        // UNMOUNT
            catch (IllegalStateException pinned) {              // e.g. "Pinned: MONITOR" (holding a synchronized lock)
                me.state.set(RUNNING);
                throw pinned;
            }
            // we are mounted again (maybe on another carrier)
            me.state.set(RUNNING);
            me.carriersUsed.add(Thread.currentThread().getName());
        }
        /** Called by the carrier after the continuation yielded. */
        void afterYield() {
            if (!state.compareAndSet(PARKING, PARKED)) {        // unpark() came in while we were still parking
                state.set(RUNNABLE);
                sched.submit(this);
            }
        }
        void unpark() {
            for (;;) {
                int s = state.get();
                if (s == PARKED) { if (state.compareAndSet(PARKED, RUNNABLE)) { sched.submit(this); return; } }
                else if (s == PARKING) { if (state.compareAndSet(PARKING, UNPARKED_WHILE_PARKING)) return; }   // carrier will resubmit
                else { permit.set(true); return; }              // running / runnable: remember the permit
            }
        }
        void terminate() { state.set(TERMINATED); synchronized (this) { notifyAll(); } for (MyVThread j : joiners) j.unpark(); }

        /** sleep = timer + park. If we're pinned we have to block the carrier itself (JDK 21–23 behaviour). */
        static void sleep(long ms) {
            MyVThread me = current();
            try {
                me.sched.timer.schedule(me::unpark, ms, TimeUnit.MILLISECONDS);
                park();
            } catch (IllegalStateException pinned) {
                me.sched.pinnedBlocks.incrementAndGet();
                me.permit.set(false);
                try { Thread.sleep(ms); } catch (InterruptedException ignored) { }   // CARRIER is blocked
            }
        }
        /** Join from another MyVThread (parks) or from a platform thread (waits on the monitor). */
        void join() throws InterruptedException {
            MyVThread me = current();
            if (me != null) { joiners.add(me); while (state.get() != TERMINATED) park(); }
            else synchronized (this) { while (state.get() != TERMINATED) wait(); }
        }
    }

    /** A count-down latch for MyVThreads: await() parks the virtual thread, not the carrier. */
    static final class MyVLatch {
        private final AtomicInteger count;
        private final ConcurrentLinkedQueue<MyVThread> waiters = new ConcurrentLinkedQueue<>();
        MyVLatch(int n) { count = new AtomicInteger(n); }
        void countDown() { if (count.decrementAndGet() == 0) { MyVThread w; while ((w = waiters.poll()) != null) w.unpark(); } }
        void await() {
            MyVThread me = MyVThread.current();
            while (count.get() > 0) {
                waiters.add(me);
                if (count.get() == 0) { waiters.remove(me); return; }   // re-check after enqueueing (no lost wake-up)
                MyVThread.park();
            }
        }
    }

    // ============================================================ demos
    public static void main(String[] args) throws Exception {
        System.out.println("── 1. A continuation keeps its stack across yields (and can resume on another carrier) ──");
        Scheduler s2 = new Scheduler(2);
        MyVThread walker = MyVThread.start(s2, "walker", () -> {
            int localSum = 0;                                         // a LOCAL variable survives every unmount
            for (int i = 1; i <= 5; i++) { localSum += i; MyVThread.sleep(20); }
            System.out.println("   walker finished: localSum = " + localSum + " (stack frames were saved on the heap between yields)");
        });
        walker.join();
        System.out.println("   carriers it was remounted on: " + walker.carriersUsed);

        System.out.println("── 2. 10,000 virtual threads sleeping 1 s each on 2 carrier threads ──");
        Scheduler s = new Scheduler(2);
        int n = 10_000;
        long t0 = System.nanoTime();
        List<MyVThread> all = new ArrayList<>(n);
        AtomicInteger done = new AtomicInteger();
        for (int i = 0; i < n; i++) all.add(MyVThread.start(s, "v" + i, () -> { MyVThread.sleep(1_000); done.incrementAndGet(); }));
        for (MyVThread v : all) v.join();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.printf("   %,d finished in %d ms on %d carriers (blocking each carrier would take %,d s), mounts=%,d %s%n",
                done.get(), ms, s.carriers.length, n / s.carriers.length, s.mounts.get(), done.get() == n && ms < 5_000 ? "✔" : "✘");

        System.out.println("── 3. Coordination by parking: 1,000 waiters on a MyVLatch, released by one countDown ──");
        MyVLatch latch = new MyVLatch(1);
        AtomicInteger released = new AtomicInteger();
        List<MyVThread> waiters = new ArrayList<>();
        for (int i = 0; i < 1_000; i++) waiters.add(MyVThread.start(s, "w" + i, () -> { latch.await(); released.incrementAndGet(); }));
        Thread.sleep(200);
        System.out.println("   before countDown: released=" + released.get() + ", carriers still free (only 2 exist, 1,000 waiters are parked)");
        MyVThread.start(s, "opener", latch::countDown).join();
        for (MyVThread w : waiters) w.join();
        System.out.println("   after countDown: released=" + released.get() + " " + (released.get() == 1_000 ? "✔" : "✘"));

        System.out.println("── 4. PINNING: sleeping while holding a monitor ──");
        int tasks = 8;
        long tFree = timeTasks(s, tasks, false), tPinned = timeTasks(s, tasks, true);
        System.out.printf("   %d tasks × sleep(200ms), no lock held:          %4d ms (all unmount, run concurrently)%n", tasks, tFree);
        System.out.printf("   %d tasks × sleep(200ms) inside synchronized:    %4d ms (yield fails \"Pinned: MONITOR\" → carrier blocked; %d pinned blocks)%n", tasks, tPinned, s.pinnedBlocks.get());
        System.out.println("   That is exactly the JDK 21–23 problem that JEP 491 (JDK 24) removed for synchronized.");
        if (done.get() != n || released.get() != 1_000 || tPinned < tFree * 2) throw new AssertionError();
    }

    static long timeTasks(Scheduler s, int tasks, boolean holdMonitor) throws InterruptedException {
        long t0 = System.nanoTime();
        List<MyVThread> vs = new ArrayList<>();
        for (int i = 0; i < tasks; i++) {
            Object lock = new Object();                                 // private lock: no contention, pure pinning
            vs.add(MyVThread.start(s, "p" + i, () -> {
                if (holdMonitor) { synchronized (lock) { MyVThread.sleep(200); } }
                else MyVThread.sleep(200);
            }));
        }
        for (MyVThread v : vs) v.join();
        return (System.nanoTime() - t0) / 1_000_000;
    }
}
