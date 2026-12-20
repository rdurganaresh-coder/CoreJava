package com.javaprep.concurrency.demos;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Concurrent collections from the concurrency angle: BlockingQueue method matrix, poison-pill shutdown,
 * SynchronousQueue hand-off, LinkedTransferQueue.transfer, DelayQueue, ConcurrentHashMap atomic ops vs
 * check-then-act race, CopyOnWriteArrayList snapshot iteration, synchronizedList iteration rule.
 * Run: java ConcurrentCollectionsDemo.java
 */
public class ConcurrentCollectionsDemo {
    static void p(String label, Object value) { System.out.printf("%-52s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== BlockingQueue method matrix (capacity 1) =====");
        BlockingQueue<String> q = new ArrayBlockingQueue<>(1);
        p("offer(a) / offer(b) when full", q.offer("a") + " / " + q.offer("b"));
        try { q.add("b"); } catch (IllegalStateException e) { p("add(b) when full", "IllegalStateException"); }
        p("offer(b, 100ms) when full", q.offer("b", 100, TimeUnit.MILLISECONDS));
        p("peek / poll / poll on empty", q.peek() + " / " + q.poll() + " / " + q.poll());
        try { q.remove(); } catch (NoSuchElementException e) { p("remove() on empty", "NoSuchElementException"); }
        p("poll(100ms) on empty", q.poll(100, TimeUnit.MILLISECONDS));
        try { q.put(null); } catch (NullPointerException e) { p("put(null)", "NullPointerException (null = 'empty' signal)"); }

        System.out.println("\n===== Producer/consumer with poison pills (2 producers, 3 consumers) =====");
        BlockingQueue<Integer> work = new LinkedBlockingQueue<>(50);
        final Integer POISON = Integer.MIN_VALUE;
        AtomicLong consumed = new AtomicLong();
        List<Thread> consumers = new ArrayList<>();
        for (int c = 0; c < 3; c++) {
            Thread t = new Thread(() -> {
                try { while (true) { Integer x = work.take(); if (x.equals(POISON)) return; consumed.addAndGet(x); } }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            consumers.add(t); t.start();
        }
        Thread p1 = new Thread(() -> put(work, 1, 5_000)), p2 = new Thread(() -> put(work, 5_001, 10_000));
        p1.start(); p2.start(); p1.join(); p2.join();
        for (int i = 0; i < 3; i++) work.put(POISON);
        for (Thread t : consumers) t.join();
        p("sum 1..10000 consumed by 3 consumers", consumed.get() + (consumed.get() == 50_005_000L ? " ✔" : " ✘"));

        System.out.println("\n===== SynchronousQueue: zero capacity hand-off =====");
        SynchronousQueue<String> sq = new SynchronousQueue<>();
        p("offer() with no waiting consumer", sq.offer("x") + ", size always " + sq.size());
        Thread taker = new Thread(() -> { try { p("consumer took", sq.take()); } catch (InterruptedException ignored) { } });
        taker.start(); Thread.sleep(50);
        long t0 = System.nanoTime(); sq.put("handed-off"); taker.join();
        p("put() blocked until taken (ms)", (System.nanoTime() - t0) / 1_000_000);

        System.out.println("\n===== LinkedTransferQueue.transfer() waits for a consumer =====");
        LinkedTransferQueue<String> tq = new LinkedTransferQueue<>();
        p("tryTransfer with no consumer", tq.tryTransfer("x") + "  hasWaitingConsumer=" + tq.hasWaitingConsumer());
        Thread lateConsumer = new Thread(() -> { sleep(200); try { tq.take(); } catch (InterruptedException ignored) { } });
        lateConsumer.start();
        t0 = System.nanoTime(); tq.transfer("msg");
        p("transfer() returned after consumer took it (ms)", (System.nanoTime() - t0) / 1_000_000);
        lateConsumer.join();

        System.out.println("\n===== DelayQueue =====");
        DelayQueue<Job> dq = new DelayQueue<>();
        dq.put(Job.in("in 300ms", 300)); dq.put(Job.in("in 100ms", 100)); dq.put(Job.in("in 200ms", 200));
        p("poll() immediately (nothing expired)", dq.poll());
        t0 = System.nanoTime();
        StringBuilder order = new StringBuilder();
        for (int i = 0; i < 3; i++) order.append(dq.take().name).append(" @").append((System.nanoTime() - t0) / 1_000_000).append("ms  ");
        p("take() order", order);

        System.out.println("\n===== ConcurrentHashMap: atomic ops vs check-then-act =====");
        ConcurrentHashMap<String, Integer> racy = new ConcurrentHashMap<>(), atomic = new ConcurrentHashMap<>();
        ConcurrentHashMap<String, LongAdder> adders = new ConcurrentHashMap<>();
        Thread[] ts = new Thread[4];
        for (int i = 0; i < ts.length; i++) {
            ts[i] = new Thread(() -> {
                for (int k = 0; k < 50_000; k++) {
                    String key = "k" + (k % 10);
                    Integer old = racy.get(key); racy.put(key, old == null ? 1 : old + 1);     // ✘ two atomic calls ≠ atomic
                    atomic.merge(key, 1, Integer::sum);                                         // ✔
                    adders.computeIfAbsent(key, x -> new LongAdder()).increment();              // ✔ and cheap
                }
            });
            ts[i].start();
        }
        for (Thread t : ts) t.join();
        p("expected total 200000: get+put / merge / LongAdder", sum(racy) + " / " + sum(atomic) + " / " + adders.values().stream().mapToLong(LongAdder::sum).sum());

        System.out.println("\n===== CopyOnWriteArrayList snapshot iteration =====");
        CopyOnWriteArrayList<String> listeners = new CopyOnWriteArrayList<>(List.of("L1", "L2"));
        int seen = 0;
        for (String l : listeners) { listeners.add(l + "'"); seen++; }
        p("iterated " + seen + " elements while adding; list now", listeners);

        System.out.println("\n===== synchronizedList: iteration must hold the lock =====");
        List<Integer> sync = Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < 1000; i++) sync.add(i);
        Thread writer = new Thread(() -> { for (int i = 0; i < 10_000; i++) { sync.add(i); sync.remove(sync.size() - 1); } });
        writer.start();
        String unsafe = "no exception (lucky)";
        try { for (int i = 0; i < 200; i++) { long s = 0; for (Integer x : sync) s += x; } } catch (ConcurrentModificationException e) { unsafe = "ConcurrentModificationException ✘"; }
        p("iterating WITHOUT synchronized(list)", unsafe);
        long s = 0; synchronized (sync) { for (Integer x : sync) s += x; }
        p("iterating inside synchronized(list)", "safe ✔");
        writer.join();
    }

    record Job(String name, long readyAtNanos) implements Delayed {
        static Job in(String name, long delayMs) { return new Job(name, System.nanoTime() + delayMs * 1_000_000); }
        public long getDelay(TimeUnit unit) { return unit.convert(readyAtNanos - System.nanoTime(), TimeUnit.NANOSECONDS); }
        public int compareTo(Delayed o) { return Long.compare(getDelay(TimeUnit.NANOSECONDS), o.getDelay(TimeUnit.NANOSECONDS)); }
    }

    static long sum(Map<String, Integer> m) { return m.values().stream().mapToLong(Integer::longValue).sum(); }
    static void put(BlockingQueue<Integer> q, int from, int to) { try { for (int i = from; i <= to; i++) q.put(i); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
