package com.javaprep.concurrency.forkjoin;

import com.javaprep.common.Check;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountedCompleter;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.RecursiveAction;
import java.util.concurrent.RecursiveTask;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * fork-and-join-examples (logicbig.com): one problem, "factorials of 3..19", solved six ways with
 * RecursiveTask, RecursiveAction, a Spliterator and three CountedCompleter styles.
 *
 * <p>Ported from CalcUtil, RecursiveTaskExample, RecursiveActionExample, RecursiveActionSpliteratorExample,
 * CountedCompleterExample, CountedCompleterExample2 and CountedCompleterExample3. Every version is checked
 * against a plain sequential loop. Fixes are listed in notes/Ported-Fork-And-Join-Examples.md.
 */
@SuppressWarnings("serial")                                           // ForkJoinTask is Serializable; these tasks never are
public class ForkJoinExamples {

    static final int THRESHOLD = 5;                                    // original: a mutable `private static int`

    /** CalcUtil.calculateFactorial. */
    static BigInteger factorial(BigInteger n) {
        BigInteger f = BigInteger.ONE;
        for (BigInteger i = BigInteger.TWO; i.compareTo(n) <= 0; i = i.add(BigInteger.ONE)) f = f.multiply(i);
        return f;
    }

    static List<BigInteger> inputs() {
        return IntStream.range(3, 20).mapToObj(BigInteger::valueOf).toList();
    }

    static String threadName() { return Thread.currentThread().getName().replaceAll("\\d+$", "N"); }

    // -------------------------------- 1. RecursiveTask: returns a value --------------------------------

    /** RecursiveTaskExample: fork the right half, compute the left half here, then join. */
    static final class SumTask extends RecursiveTask<BigInteger> {
        private final List<BigInteger> list;
        SumTask(List<BigInteger> list) { this.list = list; }

        @Override protected BigInteger compute() {
            if (list.size() <= THRESHOLD) {
                BigInteger sum = BigInteger.ZERO;
                for (BigInteger i : list) sum = sum.add(factorial(i));
                return sum;
            }
            int mid = list.size() / 2;
            SumTask right = new SumTask(list.subList(mid, list.size()));
            right.fork();                                              // 1. fork one half
            BigInteger left = new SumTask(list.subList(0, mid)).compute();   // 2. compute the other half yourself
            return left.add(right.join());                             // 3. join LAST (join first = no parallelism)
        }
    }

    // ------------------------------ 2. RecursiveAction: no return value ------------------------------

    /** RecursiveActionExample: writes each factorial into a results map instead of printing it. */
    static final class FillTask extends RecursiveAction {
        private final List<BigInteger> list;
        private final ConcurrentHashMap<BigInteger, BigInteger> out;
        private final Set<String> threads;
        FillTask(List<BigInteger> list, ConcurrentHashMap<BigInteger, BigInteger> out, Set<String> threads) {
            this.list = list; this.out = out; this.threads = threads;
        }

        @Override protected void compute() {
            if (list.size() <= THRESHOLD) {
                threads.add(threadName());
                for (BigInteger i : list) out.put(i, factorial(i));
                return;
            }
            int mid = list.size() / 2;
            invokeAll(new FillTask(list.subList(0, mid), out, threads), new FillTask(list.subList(mid, list.size()), out, threads));
        }
    }

    // ------------------------- 3. RecursiveAction over a Spliterator (null-safe) -------------------------

    /** RecursiveActionSpliteratorExample, fixed: trySplit() may return null, so fall back to sequential. */
    static final class SpliteratorTask extends RecursiveAction {
        private final Spliterator<BigInteger> spliterator;
        private final Consumer<BigInteger> action;
        SpliteratorTask(Spliterator<BigInteger> s, Consumer<BigInteger> action) { this.spliterator = s; this.action = action; }

        @Override protected void compute() {
            List<SpliteratorTask> forked = new ArrayList<>();
            Spliterator<BigInteger> prefix;
            while (spliterator.estimateSize() > THRESHOLD && (prefix = spliterator.trySplit()) != null) {
                SpliteratorTask t = new SpliteratorTask(prefix, action);
                t.fork();
                forked.add(t);
            }
            spliterator.forEachRemaining(action);                     // what is left (or everything, if it can't split)
            for (SpliteratorTask t : forked) t.join();                 // original never joined: invoke() returned early
        }
    }

    /** A Spliterator that refuses to split (trySplit() == null), like many I/O-backed sources. */
    static Spliterator<BigInteger> unsplittable(List<BigInteger> list) {
        Spliterator<BigInteger> s = list.spliterator();
        return new Spliterators.AbstractSpliterator<>(list.size(), Spliterator.SIZED) {
            @Override public boolean tryAdvance(Consumer<? super BigInteger> a) { return s.tryAdvance(a); }
            @Override public Spliterator<BigInteger> trySplit() { return null; }
        };
    }

    // -------------- 4. CountedCompleter, style 1: two forked children + tryComplete (Example) --------------

    /** CountedCompleterExample, fixed: the root now reports the total count, not one leaf's count. */
    static final class CountingCompleter extends CountedCompleter<Integer> {
        private final List<BigInteger> list;
        private final AtomicInteger total;                             // shared by the whole tree
        private final List<String> completions;
        CountingCompleter(CountedCompleter<?> parent, List<BigInteger> list, AtomicInteger total, List<String> completions) {
            super(parent);
            this.list = list; this.total = total; this.completions = completions;
        }

        @Override public void compute() {
            if (list.size() <= THRESHOLD) {
                for (BigInteger i : list) { factorial(i); total.incrementAndGet(); }
            } else {
                int mid = list.size() / 2;
                addToPendingCount(2);                                  // two children must complete…
                new CountingCompleter(this, list.subList(0, mid), total, completions).fork();
                new CountingCompleter(this, list.subList(mid, list.size()), total, completions).fork();
            }
            tryComplete();                                             // …plus this call: pending 2 → 1
        }

        @Override public void onCompletion(CountedCompleter<?> caller) {
            if (getCompleter() == null) completions.add("root completed, total = " + total.get());
        }

        @Override public Integer getRawResult() { return total.get(); }
    }

    // ---------- 5. CountedCompleter, style 2: fork one half, recurse on the other (Example2) ----------

    static final class SumCompleter extends CountedCompleter<BigInteger> {
        private List<BigInteger> list;
        private final AtomicReference<BigInteger> result;
        SumCompleter(CountedCompleter<?> parent, AtomicReference<BigInteger> result, List<BigInteger> list) {
            super(parent);
            this.result = result; this.list = list;
        }

        @Override public void compute() {
            while (list.size() > THRESHOLD) {                          // loop instead of this.compute() recursion
                int mid = list.size() / 2;
                addToPendingCount(1);
                new SumCompleter(this, result, list.subList(mid, list.size())).fork();
                list = list.subList(0, mid);
            }
            BigInteger local = BigInteger.ZERO;
            for (BigInteger i : list) local = local.add(factorial(i));
            final BigInteger add = local;
            result.accumulateAndGet(add, BigInteger::add);             // one CAS per leaf, not one per factorial
            propagateCompletion();
        }

        @Override public BigInteger getRawResult() { return result.get(); }
    }

    // ----------- 6. CountedCompleter, style 3: peel off fixed-size chunks in a loop (Example3) -----------

    static final class ChunkCompleter extends CountedCompleter<BigInteger> {
        private List<BigInteger> list;
        private final AtomicReference<BigInteger> result;
        ChunkCompleter(CountedCompleter<?> parent, AtomicReference<BigInteger> result, List<BigInteger> list) {
            super(parent);
            this.result = result; this.list = list;
        }

        @Override public void compute() {
            while (list.size() > THRESHOLD) {
                List<BigInteger> chunk = list.subList(list.size() - THRESHOLD, list.size());
                list = list.subList(0, list.size() - THRESHOLD);
                addToPendingCount(1);
                new ChunkCompleter(this, result, chunk).fork();
            }
            BigInteger local = BigInteger.ZERO;
            for (BigInteger i : list) local = local.add(factorial(i));
            result.accumulateAndGet(local, BigInteger::add);
            propagateCompletion();
        }

        @Override public BigInteger getRawResult() { return result.get(); }
    }

    public static void main(String[] args) {
        List<BigInteger> in = inputs();
        BigInteger expected = BigInteger.ZERO;
        for (BigInteger i : in) expected = expected.add(factorial(i));
        ForkJoinPool pool = ForkJoinPool.commonPool();

        Check.section("0. The problem (CalcUtil)");
        Check.eq("19! (BigInteger: overflows long at 21!)", factorial(BigInteger.valueOf(19)), new BigInteger("121645100408832000"));
        Check.eq("0! and 1! are 1", factorial(BigInteger.ZERO).add(factorial(BigInteger.ONE)), BigInteger.TWO);
        Check.show("sum of 3! .. 19! (sequential)", expected);

        Check.section("1. RecursiveTask: fork / compute / join (RecursiveTaskExample)");
        Check.eq("pool.invoke(new SumTask(list))", pool.invoke(new SumTask(in)), expected);
        Check.eq("same result on a custom 3-thread pool", invokeOn(3, new SumTask(in)), expected);

        Check.section("2. RecursiveAction + invokeAll (RecursiveActionExample)");
        ConcurrentHashMap<BigInteger, BigInteger> table = new ConcurrentHashMap<>();
        Set<String> threads = ConcurrentHashMap.newKeySet();
        pool.invoke(new FillTask(in, table, threads));
        Check.eq("all 17 factorials computed", table.size(), 17);
        Check.eq("10! = 3628800", table.get(BigInteger.TEN), BigInteger.valueOf(3_628_800));
        Check.show("threads that ran leaves (machine dependent)", new TreeSet<>(threads));

        Check.section("3. RecursiveAction over a Spliterator (RecursiveActionSpliteratorExample)");
        List<BigInteger> seen = Collections.synchronizedList(new ArrayList<>());
        pool.invoke(new SpliteratorTask(in.spliterator(), seen::add));
        Check.eq("ArrayList spliterator: every element visited once", new TreeSet<>(seen).size() + "/" + seen.size(), "17/17");
        List<BigInteger> seen2 = Collections.synchronizedList(new ArrayList<>());
        pool.invoke(new SpliteratorTask(unsplittable(in), seen2::add));
        Check.eq("trySplit() == null: falls back to sequential (original threw NPE)", seen2.size(), 17);

        Check.section("4. CountedCompleter: two children + tryComplete (CountedCompleterExample)");
        List<String> completions = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger total = new AtomicInteger();
        Integer counted = pool.invoke(new CountingCompleter(null, in, total, completions));
        Check.eq("invoke() returns after the WHOLE tree completed", counted, 17);
        Check.eq("onCompletion on the root fires exactly once", completions, List.of("root completed, total = 17"));

        Check.section("5. CountedCompleter: fork one half, keep the other (CountedCompleterExample2)");
        Check.eq("sum via propagateCompletion()", pool.invoke(new SumCompleter(null, new AtomicReference<>(BigInteger.ZERO), in)), expected);

        Check.section("6. CountedCompleter: fixed-size chunks (CountedCompleterExample3)");
        Check.eq("sum via chunks of " + THRESHOLD, pool.invoke(new ChunkCompleter(null, new AtomicReference<>(BigInteger.ZERO), in)), expected);

        Check.section("7. The same in one line");
        Check.eq("in.parallelStream().map(factorial).reduce(ZERO, add)", in.parallelStream().map(ForkJoinExamples::factorial).reduce(BigInteger.ZERO, BigInteger::add), expected);
        Check.summary();
    }

    static BigInteger invokeOn(int threads, RecursiveTask<BigInteger> task) {
        try (ForkJoinPool p = new ForkJoinPool(threads)) { return p.invoke(task); }
    }
}
