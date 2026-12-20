package com.javaprep.collections.demos;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Concurrent collections: HashMap race vs ConcurrentHashMap, CopyOnWriteArrayList,
 * BlockingQueue producer/consumer, ConcurrentSkipListMap, ConcurrentLinkedQueue.
 * Run: java ConcurrentDemo.java
 */
public class ConcurrentDemo {
    static void p(String label, Object value) { System.out.printf("%-42s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== HashMap vs ConcurrentHashMap under 4 threads =====");
        Map<String, Integer> plain = new HashMap<>();
        Map<String, Integer> sync = Collections.synchronizedMap(new HashMap<>());
        ConcurrentHashMap<String, Integer> chm = new ConcurrentHashMap<>();
        runThreads(4, 10_000, () -> {
            plain.merge("k", 1, Integer::sum);   // NOT safe
            sync.merge("k", 1, Integer::sum);    // safe (wrapper locks each call)
            chm.merge("k", 1, Integer::sum);     // safe, atomic, fine-grained
        });
        p("expected", 40_000);
        p("HashMap (race, usually wrong)", plain.get("k"));
        p("synchronizedMap", sync.get("k"));
        p("ConcurrentHashMap.merge", chm.get("k"));

        System.out.println("\n===== ConcurrentHashMap API =====");
        ConcurrentHashMap<String, Integer> stock = new ConcurrentHashMap<>(Map.of("apple", 10, "pear", 5, "kiwi", 0));
        p("putIfAbsent(fig, 3)", stock.putIfAbsent("fig", 3));
        p("computeIfAbsent(plum, 7)", stock.computeIfAbsent("plum", k -> 7));
        p("replace(pear, 5, 6)", stock.replace("pear", 5, 6));
        p("mappingCount()", stock.mappingCount());
        p("search(first value > 6)", stock.search(1, (k, v) -> v > 6 ? k : null) + "  (some match)");
        p("reduceValues(sum)", stock.reduceValues(1, Integer::sum));
        try { stock.put("x", null); } catch (NullPointerException e) { p("put(x, null)", "NullPointerException"); }
        Set<String> concurrentSet = ConcurrentHashMap.newKeySet();
        concurrentSet.add("a"); concurrentSet.add("a");
        p("ConcurrentHashMap.newKeySet()", concurrentSet);

        System.out.println("\n===== CopyOnWriteArrayList =====");
        CopyOnWriteArrayList<String> listeners = new CopyOnWriteArrayList<>(List.of("L1", "L2"));
        for (String l : listeners) listeners.add(l + "-copy");     // snapshot iteration, no CME
        p("add while iterating", listeners);
        p("addIfAbsent(L1)", listeners.addIfAbsent("L1"));
        p("addIfAbsent(L3)", listeners.addIfAbsent("L3"));
        try { listeners.iterator().remove(); } catch (UnsupportedOperationException | IllegalStateException e) {
            p("iterator().remove()", e.getClass().getSimpleName());
        }

        System.out.println("\n===== BlockingQueue: producer / consumer =====");
        BlockingQueue<Integer> bq = new ArrayBlockingQueue<>(2);
        AtomicInteger consumed = new AtomicInteger();
        Thread producer = new Thread(() -> {
            try {
                for (int i = 1; i <= 5; i++) { bq.put(i); System.out.println("  produced " + i + "  (queue=" + bq + ")"); }
                bq.put(-1); // poison pill
            } catch (InterruptedException ignored) { }
        });
        Thread consumer = new Thread(() -> {
            try {
                while (true) {
                    int v = bq.take();
                    if (v == -1) break;
                    consumed.incrementAndGet();
                    System.out.println("  consumed " + v);
                    Thread.sleep(20);
                }
            } catch (InterruptedException ignored) { }
        });
        producer.start(); consumer.start(); producer.join(); consumer.join();
        p("total consumed", consumed.get());

        BlockingQueue<String> small = new ArrayBlockingQueue<>(1);
        p("offer(a)", small.offer("a"));
        p("offer(b) when full", small.offer("b"));
        p("offer(b, 100ms) when full", small.offer("b", 100, TimeUnit.MILLISECONDS));
        p("remainingCapacity()", small.remainingCapacity());
        List<String> drained = new ArrayList<>();
        small.drainTo(drained);
        p("drainTo(list)", drained);
        p("poll(50ms) on empty", small.poll(50, TimeUnit.MILLISECONDS));

        System.out.println("\n===== PriorityBlockingQueue & DelayQueue =====");
        PriorityBlockingQueue<Integer> pbq = new PriorityBlockingQueue<>(List.of(5, 1, 3));
        p("PriorityBlockingQueue.take()", pbq.take());
        DelayQueue<DelayedTask> dq = new DelayQueue<>();
        dq.put(new DelayedTask("later", 150));
        dq.put(new DelayedTask("soon", 50));
        p("DelayQueue.poll() immediately", dq.poll());
        p("DelayQueue.take() (waits)", dq.take());
        p("DelayQueue.take() (waits)", dq.take());

        System.out.println("\n===== ConcurrentSkipListMap / Set =====");
        ConcurrentSkipListMap<Integer, String> skip = new ConcurrentSkipListMap<>(Map.of(30, "c", 10, "a", 20, "b"));
        p("sorted", skip);
        p("ceilingKey(15)", skip.ceilingKey(15));
        p("headMap(25)", skip.headMap(25));
        ConcurrentSkipListSet<String> sks = new ConcurrentSkipListSet<>(List.of("m", "a", "z"));
        p("ConcurrentSkipListSet", sks);

        System.out.println("\n===== ConcurrentLinkedQueue / Deque =====");
        ConcurrentLinkedQueue<Integer> clq = new ConcurrentLinkedQueue<>();
        runThreads(4, 1000, () -> clq.offer(1));
        p("ConcurrentLinkedQueue size (4x1000)", clq.size());
        ConcurrentLinkedDeque<String> cld = new ConcurrentLinkedDeque<>();
        cld.offerFirst("b"); cld.offerFirst("a"); cld.offerLast("c");
        p("ConcurrentLinkedDeque", cld);
    }

    static void runThreads(int threads, int iterations, Runnable task) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch done = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                try { for (int i = 0; i < iterations; i++) task.run(); }
                catch (RuntimeException ignored) { }   // plain HashMap may even throw under races
                finally { done.countDown(); }
            });
        }
        done.await();
        pool.shutdown();
    }

    static class DelayedTask implements Delayed {
        final String name; final long readyAt;
        DelayedTask(String name, long delayMs) { this.name = name; this.readyAt = System.currentTimeMillis() + delayMs; }
        public long getDelay(TimeUnit unit) { return unit.convert(readyAt - System.currentTimeMillis(), TimeUnit.MILLISECONDS); }
        public int compareTo(Delayed o) { return Long.compare(getDelay(TimeUnit.MILLISECONDS), o.getDelay(TimeUnit.MILLISECONDS)); }
        public String toString() { return name; }
    }
}
