package com.javaprep.concurrency.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * MyCyclicBarrier — the JDK design: ReentrantLock + one Condition + a Generation object per cycle.
 *   await(): count--; if 0 → run the barrier action, signalAll, start a NEW generation (that's the "cyclic" part)
 *            else wait on the condition until the generation changes or is broken
 *   Breaking: timeout / interrupt / barrier-action exception / reset() → generation.broken = true, everyone gets
 *            BrokenBarrierException (the one that caused it gets TimeoutException / InterruptedException)
 * Also: MyCountDownLatchMonitor — a CountDownLatch with plain synchronized/wait/notifyAll for comparison with
 * the AQS one in MyAQS.java.
 * Run: java MyCyclicBarrier.java
 */
public class MyCyclicBarrier {
    private static final class Generation { boolean broken; }

    private final ReentrantLock lock = new ReentrantLock();
    private final Condition trip = lock.newCondition();
    private final int parties;
    private final Runnable barrierCommand;
    private Generation generation = new Generation();
    private int count;

    public MyCyclicBarrier(int parties, Runnable action) {
        if (parties <= 0) throw new IllegalArgumentException();
        this.parties = parties; this.count = parties; this.barrierCommand = action;
    }

    public int await() throws InterruptedException, BrokenBarrierException {
        try { return dowait(false, 0L); } catch (TimeoutException e) { throw new Error(e); }
    }
    public int await(long timeout, TimeUnit unit) throws InterruptedException, BrokenBarrierException, TimeoutException {
        return dowait(true, unit.toNanos(timeout));
    }

    private int dowait(boolean timed, long nanos) throws InterruptedException, BrokenBarrierException, TimeoutException {
        lock.lock();
        try {
            final Generation g = generation;
            if (g.broken) throw new BrokenBarrierException();
            if (Thread.interrupted()) { breakBarrier(); throw new InterruptedException(); }
            int index = --count;
            if (index == 0) {                                     // last to arrive: trip the barrier
                boolean ranAction = false;
                try {
                    if (barrierCommand != null) barrierCommand.run();
                    ranAction = true;
                    nextGeneration();
                    return 0;
                } finally { if (!ranAction) breakBarrier(); }
            }
            for (;;) {
                try {
                    if (!timed) trip.await();
                    else if (nanos > 0L) nanos = trip.awaitNanos(nanos);
                } catch (InterruptedException ie) {
                    if (g == generation && !g.broken) { breakBarrier(); throw ie; }
                    Thread.currentThread().interrupt();           // barrier already tripped/broken: keep the flag
                }
                if (g.broken) throw new BrokenBarrierException();
                if (g != generation) return index;                // tripped normally
                if (timed && nanos <= 0L) { breakBarrier(); throw new TimeoutException(); }
            }
        } finally { lock.unlock(); }
    }
    private void nextGeneration() { trip.signalAll(); count = parties; generation = new Generation(); }
    private void breakBarrier() { generation.broken = true; count = parties; trip.signalAll(); }
    public void reset() { lock.lock(); try { breakBarrier(); nextGeneration(); } finally { lock.unlock(); } }
    public boolean isBroken() { lock.lock(); try { return generation.broken; } finally { lock.unlock(); } }
    public int getNumberWaiting() { lock.lock(); try { return parties - count; } finally { lock.unlock(); } }

    /** Monitor-based latch, for comparison. */
    static final class MyCountDownLatchMonitor {
        private int count;
        MyCountDownLatchMonitor(int count) { this.count = count; }
        synchronized void countDown() { if (count > 0 && --count == 0) notifyAll(); }
        synchronized void await() throws InterruptedException { while (count > 0) wait(); }
        synchronized long getCount() { return count; }
    }

    public static void main(String[] args) throws Exception {
        System.out.println("── 4 parties × 1,000 rounds: every round all 4 must arrive before anyone continues ──");
        int parties = 4, rounds = 1_000;
        AtomicInteger tripped = new AtomicInteger();
        int[] arrivals = new int[rounds];
        AtomicInteger violations = new AtomicInteger();
        MyCyclicBarrier barrier = new MyCyclicBarrier(parties, tripped::incrementAndGet);
        List<Thread> ts = new ArrayList<>();
        for (int p = 0; p < parties; p++) {
            Thread t = new Thread(() -> {
                try {
                    for (int r = 0; r < rounds; r++) {
                        synchronized (arrivals) { arrivals[r]++; }
                        barrier.await();
                        synchronized (arrivals) { if (arrivals[r] != parties) violations.incrementAndGet(); }   // all arrived?
                    }
                } catch (Exception e) { e.printStackTrace(); }
            });
            ts.add(t); t.start();
        }
        for (Thread t : ts) t.join();
        System.out.println("  barrier tripped " + tripped.get() + " times " + ok(tripped.get() == rounds) + ", early-release violations " + violations.get() + " " + ok(violations.get() == 0));

        System.out.println("── Timeout breaks the barrier for everyone ──");
        MyCyclicBarrier b2 = new MyCyclicBarrier(3, null);
        List<String> outcomes = Collections.synchronizedList(new ArrayList<>());
        Thread a = new Thread(() -> outcomes.add("A:" + outcome(() -> b2.await(100, TimeUnit.MILLISECONDS))));
        Thread b = new Thread(() -> outcomes.add("B:" + outcome(() -> b2.await(5, TimeUnit.SECONDS))));
        a.start(); b.start(); a.join(); b.join();
        Collections.sort(outcomes);
        System.out.println("  " + outcomes + " " + ok(outcomes.equals(List.of("A:TimeoutException", "B:BrokenBarrierException"))) + ", isBroken=" + b2.isBroken());
        b2.reset();
        System.out.println("  after reset(): isBroken=" + b2.isBroken() + " " + ok(!b2.isBroken()));

        System.out.println("── Barrier action throws → barrier broken ──");
        MyCyclicBarrier b3 = new MyCyclicBarrier(2, () -> { throw new IllegalStateException("action failed"); });
        List<String> o3 = Collections.synchronizedList(new ArrayList<>());
        Thread c = new Thread(() -> o3.add(outcome(() -> b3.await())));
        c.start(); Thread.sleep(50);
        o3.add(outcome(() -> b3.await()));
        c.join();
        Collections.sort(o3);
        System.out.println("  " + o3 + " " + ok(o3.contains("BrokenBarrierException") && o3.contains("IllegalStateException")));

        System.out.println("── Monitor-based latch ──");
        MyCountDownLatchMonitor latch = new MyCountDownLatchMonitor(3);
        AtomicInteger released = new AtomicInteger();
        List<Thread> ws = new ArrayList<>();
        for (int i = 0; i < 5; i++) { Thread w = new Thread(() -> { try { latch.await(); released.incrementAndGet(); } catch (InterruptedException ignored) { } }); ws.add(w); w.start(); }
        for (int i = 0; i < 3; i++) latch.countDown();
        for (Thread w : ws) w.join(1_000);
        System.out.println("  5 waiters released after 3 countDowns: " + released.get() + " " + ok(released.get() == 5));
        if (failures > 0) throw new AssertionError();
    }

    interface Waiter { Object run() throws Exception; }
    static String outcome(Waiter w) { try { w.run(); return "passed"; } catch (Exception e) { return e.getClass().getSimpleName(); } }
    static int failures;
    static String ok(boolean b) { if (!b) failures++; return b ? "✔" : "✘"; }
}
