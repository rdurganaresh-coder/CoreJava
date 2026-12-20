package com.javaprep.concurrency.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.*;

/**
 * MyDeadlockDetector — what jstack / ThreadMXBean.findDeadlockedThreads() do, built by hand:
 *   • TrackedLock records owner and waiters in a global registry
 *   • the WAIT-FOR GRAPH has an edge  T_waiting → T_owner  for every blocked acquisition
 *   • a deadlock is a CYCLE in that graph (DFS with a recursion stack)
 *   • recovery: the detector interrupts one victim (possible because TrackedLock uses lockInterruptibly)
 * Run: java MyDeadlockDetector.java
 */
public class MyDeadlockDetector {

    static final ConcurrentHashMap<TrackedLock, Thread> OWNERS = new ConcurrentHashMap<>();
    static final ConcurrentHashMap<Thread, TrackedLock> WAITING_FOR = new ConcurrentHashMap<>();

    static final class TrackedLock {
        final String name;
        private final ReentrantLock lock = new ReentrantLock();
        TrackedLock(String name) { this.name = name; }
        void lock() throws InterruptedException {
            WAITING_FOR.put(Thread.currentThread(), this);
            try { lock.lockInterruptibly(); }
            finally { WAITING_FOR.remove(Thread.currentThread()); }
            OWNERS.put(this, Thread.currentThread());
        }
        void unlock() { if (lock.getHoldCount() == 1) OWNERS.remove(this); lock.unlock(); }
        public String toString() { return name; }
    }

    /** Build the wait-for graph and return one cycle (list of threads), or an empty list. */
    static List<Thread> findCycle() {
        Map<Thread, Thread> waitsFor = new HashMap<>();
        WAITING_FOR.forEach((t, lock) -> { Thread owner = OWNERS.get(lock); if (owner != null && owner != t) waitsFor.put(t, owner); });
        Set<Thread> done = new HashSet<>();
        for (Thread start : waitsFor.keySet()) {
            List<Thread> path = new ArrayList<>();
            Set<Thread> onPath = new HashSet<>();
            Thread cur = start;
            while (cur != null && !done.contains(cur)) {
                if (onPath.contains(cur)) return path.subList(path.indexOf(cur), path.size());   // cycle found
                onPath.add(cur); path.add(cur);
                cur = waitsFor.get(cur);                                    // each thread waits for at most one owner
            }
            done.addAll(path);
        }
        return List.of();
    }

    public static void main(String[] args) throws Exception {
        TrackedLock a = new TrackedLock("A"), b = new TrackedLock("B"), c = new TrackedLock("C");
        CyclicBarrier allHoldFirst = new CyclicBarrier(3);
        List<String> results = Collections.synchronizedList(new ArrayList<>());
        Thread t1 = worker("T1", a, b, allHoldFirst, results);
        Thread t2 = worker("T2", b, c, allHoldFirst, results);
        Thread t3 = worker("T3", c, a, allHoldFirst, results);             // A → B → C → A : a 3-way cycle
        Thread.sleep(300);

        List<Thread> cycle = findCycle();
        StringBuilder sb = new StringBuilder();
        for (Thread t : cycle) sb.append(t.getName()).append(" (holds ").append(heldBy(t)).append(", waits for ").append(WAITING_FOR.get(t)).append(") → ");
        System.out.println("wait-for cycle: " + sb + (cycle.isEmpty() ? "" : cycle.get(0).getName()));
        System.out.println("my detector found " + cycle.size() + " threads " + (cycle.size() == 3 ? "✔" : "✘"));
        long[] jdk = java.lang.management.ManagementFactory.getThreadMXBean().findDeadlockedThreads();
        System.out.println("ThreadMXBean.findDeadlockedThreads() agrees: " + (jdk == null ? 0 : jdk.length) + " threads " + (jdk != null && jdk.length == 3 ? "✔" : "✘"));

        Thread victim = cycle.get(0);
        System.out.println("recovery: interrupting victim " + victim.getName());
        victim.interrupt();
        t1.join(2_000); t2.join(2_000); t3.join(2_000);
        Collections.sort(results);
        System.out.println("outcomes: " + results);
        System.out.println("all threads finished: " + (!t1.isAlive() && !t2.isAlive() && !t3.isAlive() ? "✔" : "✘") + ", cycle now: " + findCycle());
        if (cycle.size() != 3 || t1.isAlive() || t2.isAlive() || t3.isAlive()) throw new AssertionError();
    }

    static String heldBy(Thread t) { StringBuilder s = new StringBuilder(); OWNERS.forEach((l, o) -> { if (o == t) s.append(l); }); return s.toString(); }

    static Thread worker(String name, TrackedLock first, TrackedLock second, CyclicBarrier barrier, List<String> results) {
        Thread t = new Thread(() -> {
            try {
                first.lock();
                try {
                    barrier.await();
                    second.lock();
                    try { results.add(name + " finished normally"); } finally { second.unlock(); }
                } finally { first.unlock(); }
            } catch (InterruptedException e) { results.add(name + " interrupted (victim) → released " + first); }
            catch (BrokenBarrierException e) { results.add(name + " barrier broken"); }
        }, name);
        t.setDaemon(true);
        t.start();
        return t;
    }
}
