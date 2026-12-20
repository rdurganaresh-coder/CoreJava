package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Function;

/**
 * Memoizer (Java Concurrency in Practice, §5.6): a concurrent cache where each key is computed EXACTLY ONCE,
 * concurrent callers for the same key wait for the same computation, and failures are not cached.
 *   cache: ConcurrentHashMap<K, Future<V>>; putIfAbsent(FutureTask) decides the single computing thread.
 * Compared with naive versions:
 *   synchronized compute()       → correct but serialises ALL keys
 *   map.get / map.put            → duplicate computations under concurrency
 */
public class Memoizer<K, V> {
    private final ConcurrentHashMap<K, Future<V>> cache = new ConcurrentHashMap<>();
    private final Function<K, V> fn;
    Memoizer(Function<K, V> fn) { this.fn = fn; }

    V compute(K key) throws InterruptedException {
        while (true) {
            Future<V> f = cache.get(key);
            if (f == null) {
                FutureTask<V> ft = new FutureTask<>(() -> fn.apply(key));
                f = cache.putIfAbsent(key, ft);
                if (f == null) { f = ft; ft.run(); }               // we won: compute in THIS thread, outside any lock
            }
            try { return f.get(); }
            catch (CancellationException e) { cache.remove(key, f); }
            catch (ExecutionException e) {
                cache.remove(key, f);                              // don't cache failures: the next caller retries
                throw new RuntimeException(e.getCause());
            }
        }
    }

    public static void main(String[] args) throws Exception {
        AtomicInteger computations = new AtomicInteger();
        Function<Integer, Integer> expensive = n -> { computations.incrementAndGet(); try { Thread.sleep(100); } catch (InterruptedException ignored) { } return n * n; };
        Memoizer<Integer, Integer> m = new Memoizer<>(expensive);

        int threads = 50;
        CountDownLatch go = new CountDownLatch(1);
        List<Thread> ts = new ArrayList<>();
        Set<Integer> results = ConcurrentHashMap.newKeySet();
        for (int i = 0; i < threads; i++) { Thread t = new Thread(() -> { try { go.await(); results.add(m.compute(7)); } catch (InterruptedException ignored) { } }); ts.add(t); t.start(); }
        long t0 = System.nanoTime(); go.countDown(); for (Thread t : ts) t.join();
        System.out.printf("50 threads ask for key 7 at once: computations=%d %s, results=%s, %d ms (one 100 ms computation shared)%n",
                computations.get(), computations.get() == 1 ? "✔" : "✘", results, (System.nanoTime() - t0) / 1_000_000);

        computations.set(0);
        ConcurrentHashMap<Integer, Integer> naive = new ConcurrentHashMap<>();
        ts.clear();
        CountDownLatch go2 = new CountDownLatch(1);
        for (int i = 0; i < threads; i++) { Thread t = new Thread(() -> { try { go2.await(); } catch (InterruptedException ignored) { } Integer v = naive.get(7); if (v == null) naive.put(7, expensive.apply(7)); }); ts.add(t); t.start(); }
        go2.countDown(); for (Thread t : ts) t.join();
        System.out.println("naive get-then-put: computations=" + computations.get() + "  ← duplicated work ✘");

        AtomicInteger attempts = new AtomicInteger();
        Memoizer<String, String> flaky = new Memoizer<>(k -> { if (attempts.incrementAndGet() == 1) throw new IllegalStateException("transient"); return k.toUpperCase(); });
        try { flaky.compute("x"); } catch (RuntimeException e) { System.out.println("first call failed: " + e.getCause().getMessage() + " (failure NOT cached)"); }
        System.out.println("second call: " + flaky.compute("x") + " ✔");
        if (computations.get() < 1) throw new AssertionError();
    }
}
