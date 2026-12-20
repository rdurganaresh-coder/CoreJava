package com.javaprep.concurrency.practice;

import com.javaprep.common.Check;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

import static com.javaprep.concurrency.practice.Waits.awaitState;

/**
 * concurrency-in-practice, part 2: the Dining Philosophers, the original Table / Fork design.
 *
 * <p>Ported from {@code dining_philosophers} (Main, Table, Fork, Pair, Philosopher, StupidPhilosopher,
 * ResourcePriorityAwarePhilosopher). The original's Table.java did not compile (a dangling
 * {@code stream().} line), and its "deadlock" version deadlocked only sometimes. Here:
 * <ul>
 *   <li>the StupidPhilosopher deadlock is <b>forced</b> with a barrier and detected with ThreadMXBean;</li>
 *   <li>the ResourcePriorityAwarePhilosopher fix (one philosopher picks up forks in the opposite order) is verified;</li>
 *   <li>the original's bugs (fork numbering, uninterruptible lock(), stopping) are shown.</li>
 * </ul>
 * For four more strategies (global ordering, butler semaphore, tryLock + back-off) see
 * {@code solutions/DiningPhilosophers}.
 */
public class PhilosophersReview {

    static final String[] NAMES = {"Diogenes", "Aquinas", "Bacon", "Emerson", "Chomsky"};

    /** dining_philosophers/Fork, with the release race fixed (owner cleared BEFORE unlock). */
    static final class Fork {
        final int number;
        final ReentrantLock lock = new ReentrantLock();
        volatile String owner;
        Fork(int number) { this.number = number; }

        void take(String who, boolean interruptible) throws InterruptedException {
            if (interruptible) lock.lockInterruptibly(); else lock.lock();   // the original used lock()
            owner = who;
        }
        void release() {
            owner = null;                                              // original: unlock() THEN owner = null, which can
            lock.unlock();                                             // wipe the NEXT owner's name
        }
    }

    /** dining_philosophers/Pair as a record. */
    record Pair<L, R>(L left, R right) { }

    /** A table of 5: philosopher p has left = fork p, right = fork p+1 (mod 5). */
    static final class Table {
        final java.util.SequencedMap<String, Pair<Fork, Fork>> seats = new LinkedHashMap<>();
        Table() {
            Fork[] forks = new Fork[NAMES.length];
            for (int i = 0; i < forks.length; i++) forks[i] = new Fork(i + 1);
            for (int p = 0; p < NAMES.length; p++) seats.put(NAMES[p], new Pair<>(forks[p], forks[(p + 1) % forks.length]));
        }
    }

    /** Reproduces the original Table.addFirst / addNotLast / addLast wiring and returns each fork's number. */
    static List<Integer> originalForkNumbers() {
        final class OFork { final int n; OFork(int n) { this.n = n; } }
        LinkedHashMap<String, Pair<OFork, OFork>> map = new LinkedHashMap<>();
        for (int i = 0; i < NAMES.length; i++) {
            if (map.isEmpty()) {
                map.put(NAMES[i], new Pair<>(new OFork(1), new OFork(2)));                                    // addFirst
            } else if (i < NAMES.length - 1) {
                Pair<OFork, OFork> last = map.lastEntry().getValue();
                map.put(NAMES[i], new Pair<>(new OFork(last.left().n + 1), last.left()));                     // addNotLast
            } else {
                map.put(NAMES[i], new Pair<>(map.firstEntry().getValue().right(), map.lastEntry().getValue().left())); // addLast
            }
        }
        List<OFork> distinct = new ArrayList<>();
        for (Pair<OFork, OFork> p : map.values()) {
            if (distinct.stream().noneMatch(f -> f == p.left())) distinct.add(p.left());
            if (distinct.stream().noneMatch(f -> f == p.right())) distinct.add(p.right());
        }
        return distinct.stream().map(f -> f.n).sorted().toList();
    }

    /** StupidPhilosopher: left then right. The barrier makes all five hold their left fork first. */
    static Thread stupid(String name, Table table, CyclicBarrier allHoldLeft, boolean interruptible) {
        Pair<Fork, Fork> forks = table.seats.get(name);
        Thread t = new Thread(() -> {
            try {
                forks.left().take(name, interruptible);
                allHoldLeft.await();
                forks.right().take(name, interruptible);                // circular wait: never succeeds
            } catch (Exception e) {
                if (forks.left().lock.isHeldByCurrentThread()) forks.left().release();
            }
        }, name);
        t.setDaemon(true);                                              // a deadlocked thread must not keep the JVM alive
        return t;
    }

    /** ResourcePriorityAwarePhilosopher: the first one takes left→right, everyone else right→left. */
    static Thread priorityAware(String name, boolean isFirst, Table table, int meals, AtomicInteger eaten) {
        Pair<Fork, Fork> forks = table.seats.get(name);
        Fork first = isFirst ? forks.left() : forks.right();
        Fork second = isFirst ? forks.right() : forks.left();
        return new Thread(() -> {
            try {
                for (int m = 0; m < meals && !Thread.currentThread().isInterrupted(); m++) {
                    first.take(name, true);
                    try {
                        second.take(name, true);
                        try { eaten.incrementAndGet(); } finally { second.release(); }   // eat(), then think()
                    } finally { first.release(); }
                }
            } catch (InterruptedException ignored) { }
        }, name);
    }

    public static void main(String[] args) throws Exception {
        ThreadMXBean jmx = ManagementFactory.getThreadMXBean();

        Check.section("1. StupidPhilosopher: everyone takes LEFT then RIGHT → deadlock");
        Table table = new Table();
        CyclicBarrier barrier = new CyclicBarrier(NAMES.length);
        List<Thread> stupid = new ArrayList<>();
        for (String n : NAMES) stupid.add(stupid(n, table, barrier, true));
        stupid.forEach(Thread::start);
        java.util.Set<Long> ours = new java.util.HashSet<>();
        stupid.forEach(t -> ours.add(t.threadId()));
        long found = 0;
        for (int i = 0; i < 500 && found < 5; i++) {
            long[] ids = jmx.findDeadlockedThreads();                   // null when there is no deadlock
            found = ids == null ? 0 : java.util.Arrays.stream(ids).filter(ours::contains).count();
            if (found < 5) Thread.sleep(10);
        }
        Check.eq("ThreadMXBean.findDeadlockedThreads() finds all 5", found, 5L);
        Check.eq("every philosopher holds their own LEFT fork",
                table.seats.values().stream().map(p -> p.left().owner).toList(), List.of(NAMES));
        stupid.forEach(Thread::interrupt);                              // works because the port uses lockInterruptibly()
        for (Thread t : stupid) t.join(5_000);
        Check.eq("with lockInterruptibly(), interrupt() breaks the deadlock", stupid.stream().noneMatch(Thread::isAlive), true);

        Check.section("2. Original bug: lock() ignores interrupt(), so Main could never stop them");
        Fork held = new Fork(1);
        held.take("main", false);
        AtomicInteger flagSeen = new AtomicInteger(-1);
        Thread waiter = new Thread(() -> {
            try {
                held.take("waiter", false);                            // lock(): uninterruptible
                flagSeen.set(Thread.currentThread().isInterrupted() ? 1 : 0);
                held.release();
            } catch (InterruptedException impossible) { }
        }, "waiter");
        waiter.start();
        awaitState(waiter, Thread.State.WAITING);
        waiter.interrupt();
        Thread.sleep(100);
        Check.eq("after interrupt(), a thread in lock() is still parked", waiter.getState(), Thread.State.WAITING);
        held.release();                                                 // only releasing the lock frees it
        waiter.join();
        Check.eq("…it gets the lock, with the interrupt flag still set", flagSeen.get(), 1);
        // In a real deadlock nobody releases, so Main's interrupt() calls could never stop the StupidPhilosophers.
        // Use lockInterruptibly() or tryLock(timeout) for anything that must be cancellable.

        Check.section("3. ResourcePriorityAwarePhilosopher: one picks up forks in reverse → no cycle");
        Table table3 = new Table();
        int meals = 2_000;
        Map<String, AtomicInteger> stats = new LinkedHashMap<>();
        List<Thread> diners = new ArrayList<>();
        for (int p = 0; p < NAMES.length; p++) {
            stats.put(NAMES[p], new AtomicInteger());
            diners.add(priorityAware(NAMES[p], p == 0, table3, meals, stats.get(NAMES[p])));
        }
        long start = System.nanoTime();
        diners.forEach(Thread::start);
        for (Thread t : diners) t.join(TimeUnit.SECONDS.toMillis(10));  // visualiseStats() AFTER join (the original didn't join)
        Check.eq("all finished (no deadlock)", diners.stream().noneMatch(Thread::isAlive), true);
        Map<String, Integer> eaten = new LinkedHashMap<>();
        stats.forEach((n, c) -> eaten.put(n, c.get()));
        Check.eq("every philosopher ate " + meals + " times", eaten.values().stream().allMatch(c -> c == meals), true);
        Check.show("stats", eaten + " in " + (System.nanoTime() - start) / 1_000_000 + " ms");
        Check.eq("no fork left locked", table3.seats.values().stream().noneMatch(p -> p.left().lock.isLocked()), true);

        Check.section("4. Original bug: Table numbered the forks wrongly");
        Check.eq("original addFirst/addNotLast/addLast fork numbers", originalForkNumbers(), List.of(1, 2, 2, 3, 4));
        Check.eq("fixed table: forks 1..5", table.seats.values().stream().map(p -> p.left().number).sorted().toList(), List.of(1, 2, 3, 4, 5));
        // Harmless for ResourcePriorityAwarePhilosopher (it uses an isFirst flag), but it breaks any
        // "take the lower-numbered fork first" strategy: two forks share the number 2.
        Check.eq("Java 21 SequencedMap.lastEntry() replaces entrySet().toArray()[size-1]",
                table.seats.lastEntry().getKey(), "Chomsky");
        Check.summary();
    }
}
