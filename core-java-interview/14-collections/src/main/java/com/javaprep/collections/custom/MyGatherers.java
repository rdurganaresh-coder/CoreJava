package com.javaprep.collections.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import java.util.stream.*;

/**
 * MyGatherers — Stream Gatherers (JEP 461 preview in JDK 22, JEP 473 2nd preview in JDK 23, FINAL in JDK 24 via JEP 485)
 * re-implemented so the internals run (and can be read) on Java 21.
 *
 * A Gatherer<T, A, R> is a user-defined INTERMEDIATE operation (what Collector is for terminal operations):
 *     initializer()  Supplier<A>            creates the per-stream private state
 *     integrator()   (state, element, downstream) → boolean     false = "stop, I need no more input" (short-circuit)
 *     combiner()     BinaryOperator<A>      merges states for parallel streams (absent → sequential only)
 *     finisher()     (state, downstream)    flushes whatever is left at end of input
 * The downstream is a push-sink: downstream.push(r) returns false when the next stage no longer wants elements.
 *
 * Real JDK 24+ code:
 *     Stream.of(1,2,3,4,5).gather(Gatherers.windowFixed(2)).toList();        // [[1, 2], [3, 4], [5]]
 *     Stream.of(1,2,3).gather(Gatherers.scan(() -> 0, Integer::sum)).toList(); // [1, 3, 6]
 *     urls.stream().gather(Gatherers.mapConcurrent(16, this::fetch)).toList(); // virtual threads, order kept
 *
 * This file: a Gatherer interface, a LAZY driver (a Spliterator that pulls one upstream element at a time and
 * buffers what the integrator pushes — works on infinite streams and honours short-circuiting), the five built-in
 * gatherers (windowFixed, windowSliding, fold, scan, mapConcurrent) and three custom ones.
 *
 * Run: java MyGatherers.java
 */
public final class MyGatherers {

    // ============================================================ the API shape (mirrors java.util.stream.Gatherer)
    interface Downstream<R> { boolean push(R element); boolean isRejecting(); }

    @FunctionalInterface interface Integrator<A, T, R> { boolean integrate(A state, T element, Downstream<? super R> downstream); }

    interface Gatherer<T, A, R> {
        Supplier<A> initializer();
        Integrator<A, T, R> integrator();
        default BiConsumer<A, Downstream<? super R>> finisher() { return (a, d) -> { }; }

        static <T, A, R> Gatherer<T, A, R> ofSequential(Supplier<A> init, Integrator<A, T, R> integ, BiConsumer<A, Downstream<? super R>> fin) {
            return new Gatherer<>() {
                public Supplier<A> initializer() { return init; }
                public Integrator<A, T, R> integrator() { return integ; }
                public BiConsumer<A, Downstream<? super R>> finisher() { return fin; }
            };
        }
        static <T, R> Gatherer<T, Void, R> ofSequential(Integrator<Void, T, R> integ) { return ofSequential(() -> null, integ, (a, d) -> { }); }
    }

    // ============================================================ the lazy driver: stream.gather(g)
    static <T, A, R> Stream<R> gather(Stream<T> upstream, Gatherer<T, A, R> g) {
        Spliterator<T> src = upstream.spliterator();
        Spliterator<R> out = new Spliterators.AbstractSpliterator<>(Long.MAX_VALUE, Spliterator.ORDERED) {
            final A state = g.initializer().get();
            final ArrayDeque<R> buffer = new ArrayDeque<>();
            boolean upstreamDone, finished, integratorSaidStop;
            final Downstream<R> sink = new Downstream<>() {
                public boolean push(R r) { buffer.addLast(r); return true; }
                public boolean isRejecting() { return false; }
            };
            @Override public boolean tryAdvance(Consumer<? super R> action) {
                while (buffer.isEmpty()) {
                    if (!upstreamDone && !integratorSaidStop) {
                        // pull exactly ONE upstream element and integrate it
                        boolean had = src.tryAdvance(t -> { if (!g.integrator().integrate(state, t, sink)) integratorSaidStop = true; });
                        if (!had) upstreamDone = true;
                    } else if (!finished) {
                        finished = true;
                        g.finisher().accept(state, sink);             // flush partial windows, folded result, …
                    } else return false;
                }
                action.accept(buffer.pollFirst());
                return true;
            }
        };
        return StreamSupport.stream(out, false).onClose(upstream::close);
    }

    // ============================================================ built-in gatherers (java.util.stream.Gatherers)
    /** [1,2,3,4,5] windowFixed(2) → [[1,2],[3,4],[5]] */
    static <T> Gatherer<T, ArrayList<T>[], List<T>> windowFixed(int size) {
        if (size < 1) throw new IllegalArgumentException("'windowSize' must be greater than zero");
        @SuppressWarnings("unchecked") Supplier<ArrayList<T>[]> init = () -> new ArrayList[]{new ArrayList<>(size)};
        return Gatherer.ofSequential(init,
                (st, e, down) -> {
                    st[0].add(e);
                    if (st[0].size() < size) return true;
                    List<T> full = List.copyOf(st[0]);
                    st[0] = new ArrayList<>(size);
                    return down.push(full);
                },
                (st, down) -> { if (!st[0].isEmpty()) down.push(List.copyOf(st[0])); });
    }

    /** [1,2,3,4] windowSliding(3) → [[1,2,3],[2,3,4]]  (input shorter than the window → one partial window) */
    static <T> Gatherer<T, ArrayDeque<T>, List<T>> windowSliding(int size) {
        if (size < 1) throw new IllegalArgumentException("'windowSize' must be greater than zero");
        boolean[] emitted = {false};
        return Gatherer.ofSequential(ArrayDeque::new,
                (win, e, down) -> {
                    win.addLast(e);
                    if (win.size() > size) win.removeFirst();
                    if (win.size() < size) return true;
                    emitted[0] = true;
                    return down.push(List.copyOf(win));
                },
                (win, down) -> { if (!emitted[0] && !win.isEmpty()) down.push(List.copyOf(win)); });
    }

    /** Ordered many-to-one reduction emitted at the end: fold(() -> "", (acc, e) -> acc + e) */
    static <T, R> Gatherer<T, Object[], R> fold(Supplier<R> initial, BiFunction<? super R, ? super T, ? extends R> folder) {
        return Gatherer.ofSequential(() -> new Object[]{initial.get()},
                (st, e, down) -> { @SuppressWarnings("unchecked") R acc = (R) st[0]; st[0] = folder.apply(acc, e); return true; },
                (st, down) -> { @SuppressWarnings("unchecked") R acc = (R) st[0]; down.push(acc); });
    }

    /** Prefix scan: scan(() -> 0, Integer::sum) on [1,2,3] → [1,3,6] */
    static <T, R> Gatherer<T, Object[], R> scan(Supplier<R> initial, BiFunction<? super R, ? super T, ? extends R> scanner) {
        return Gatherer.ofSequential(() -> new Object[]{initial.get()},
                (st, e, down) -> { @SuppressWarnings("unchecked") R acc = (R) st[0]; R next = scanner.apply(acc, e); st[0] = next; return down.push(next); },
                (st, down) -> { });
    }

    /**
     * mapConcurrent(max, fn): runs fn on VIRTUAL THREADS, at most `max` in flight, and emits results IN INPUT ORDER.
     * State = a FIFO of futures. Integrate: submit; when `max` are in flight, wait for the OLDEST and push it.
     * Finisher: drain the rest in order.
     */
    static <T, R> Gatherer<T, ArrayDeque<Future<R>>, R> mapConcurrent(int max, Function<? super T, ? extends R> fn) {
        ExecutorService vts = Executors.newVirtualThreadPerTaskExecutor();
        Semaphore permits = new Semaphore(max);
        return Gatherer.ofSequential(ArrayDeque::new,
                (inFlight, e, down) -> {
                    permits.acquireUninterruptibly();
                    inFlight.addLast(vts.submit(() -> { try { return fn.apply(e); } finally { permits.release(); } }));
                    while (inFlight.size() >= max) if (!down.push(await(inFlight.pollFirst()))) return false;
                    return true;
                },
                (inFlight, down) -> {
                    while (!inFlight.isEmpty()) down.push(await(inFlight.pollFirst()));
                    vts.shutdown();
                });
    }
    static <R> R await(Future<R> f) {
        try { return f.get(); }
        catch (ExecutionException e) { throw new RuntimeException(e.getCause()); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); throw new RuntimeException(e); }
    }

    // ============================================================ custom gatherers (what you'd write yourself)
    /** distinctBy(key): keeps the first element per key — the classic "missing" stream op. State = a HashSet. */
    static <T, K> Gatherer<T, Set<K>, T> distinctBy(Function<? super T, ? extends K> key) {
        return Gatherer.ofSequential(HashSet::new, (seen, e, down) -> !seen.add(key.apply(e)) || down.push(e), (s, d) -> { });
    }
    /** takeWhileInclusive: like takeWhile but also emits the first failing element, then STOPS (short-circuit). */
    static <T> Gatherer<T, Void, T> takeWhileInclusive(Predicate<? super T> p) {
        return Gatherer.ofSequential((Void st, T e, Downstream<? super T> down) -> down.push(e) && p.test(e));
    }
    /** runningMax / deduplicate consecutive: emits only when the value changes. */
    static <T> Gatherer<T, Object[], T> dedupeConsecutive() {
        Object none = new Object();
        return Gatherer.ofSequential(() -> new Object[]{none},
                (st, e, down) -> { if (Objects.equals(st[0], e)) return true; st[0] = e; return down.push(e); },
                (st, down) -> { });
    }

    // ============================================================ demo + tests
    public static void main(String[] args) {
        List<Integer> nums = List.of(1, 2, 3, 4, 5);
        System.out.println("windowFixed(2)          " + gather(nums.stream(), windowFixed(2)).toList());
        System.out.println("windowSliding(3)        " + gather(nums.stream(), windowSliding(3)).toList());
        System.out.println("windowSliding(9) short  " + gather(nums.stream(), windowSliding(9)).toList());
        System.out.println("fold(\"\", acc+e)         " + gather(nums.stream(), fold(() -> "", (String acc, Integer e) -> acc + e)).toList());
        System.out.println("scan(0, sum)            " + gather(nums.stream(), scan(() -> 0, (Integer acc, Integer e) -> acc + e)).toList());

        record Person(String name, String city) {}
        List<Person> people = List.of(new Person("Asha", "Pune"), new Person("Ravi", "Delhi"), new Person("Kiran", "Pune"), new Person("Meera", "Goa"));
        System.out.println("distinctBy(city)        " + gather(people.stream(), distinctBy(Person::city)).map(Person::name).toList());
        System.out.println("dedupeConsecutive       " + gather(Stream.of(1, 1, 2, 2, 2, 1, 3, 3), dedupeConsecutive()).toList());

        int[] pulled = {0};
        List<Integer> tw = gather(Stream.iterate(1, i -> i + 1).peek(i -> pulled[0]++), takeWhileInclusive(i -> i < 4)).toList();
        System.out.println("takeWhileInclusive(<4)  " + tw + "   on an INFINITE stream; upstream elements pulled = " + pulled[0] + " (short-circuit ✔)");

        int[] pulled2 = {0};
        List<List<Integer>> firstTwo = gather(Stream.iterate(1, i -> i + 1).peek(i -> pulled2[0]++), windowFixed(3)).limit(2).toList();
        System.out.println("infinite → windowFixed(3).limit(2) " + firstTwo + "  pulled = " + pulled2[0] + " (lazy ✔)");

        long t0 = System.nanoTime();
        List<String> fetched = gather(IntStream.rangeClosed(1, 20).boxed(),
                mapConcurrent(10, (Integer i) -> { sleep(100); return "page-" + i; })).toList();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("mapConcurrent(10) 20×100ms tasks → " + ms + " ms (sequential would be ~2000 ms), order kept: "
                + fetched.equals(IntStream.rangeClosed(1, 20).mapToObj(i -> "page-" + i).toList()) + " ✔");

        // property tests against plain-Java reference implementations
        Random r = new Random(1);
        for (int t = 0; t < 2_000; t++) {
            List<Integer> in = r.ints(r.nextInt(30), 0, 6).boxed().toList();
            int w = 1 + r.nextInt(5);
            check(gather(in.stream(), windowFixed(w)).toList().equals(refFixed(in, w)));
            check(gather(in.stream(), windowSliding(w)).toList().equals(refSliding(in, w)));
            check(gather(in.stream(), scan(() -> 0, (Integer a, Integer e) -> a + e)).toList().equals(refScan(in)));
            check(gather(in.stream(), distinctBy(x -> x)).toList().equals(in.stream().distinct().toList()));
        }
        System.out.println("2,000 random inputs: windowFixed / windowSliding / scan / distinctBy match reference implementations ✔");
    }

    static List<List<Integer>> refFixed(List<Integer> in, int w) { List<List<Integer>> o = new ArrayList<>(); for (int i = 0; i < in.size(); i += w) o.add(in.subList(i, Math.min(in.size(), i + w))); return o; }
    static List<List<Integer>> refSliding(List<Integer> in, int w) {
        List<List<Integer>> o = new ArrayList<>();
        if (in.isEmpty()) return o;
        if (in.size() < w) { o.add(in); return o; }
        for (int i = 0; i + w <= in.size(); i++) o.add(in.subList(i, i + w));
        return o;
    }
    static List<Integer> refScan(List<Integer> in) { List<Integer> o = new ArrayList<>(); int s = 0; for (int x : in) o.add(s += x); return o; }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
