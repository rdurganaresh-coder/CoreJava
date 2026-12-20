package com.javaprep.functionalstreams;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BinaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * A lazy stream pipeline built the way java.util.stream is:
 * <ul>
 *   <li>each intermediate op returns a NEW stage linked to its upstream; nothing runs yet</li>
 *   <li>the terminal op wraps the stages into a chain of {@link Sink}s (begin / accept / end / cancellationRequested)</li>
 *   <li>the source pushes elements one by one through the whole chain (vertical execution)</li>
 *   <li>short-circuiting ops (limit, findFirst, anyMatch, takeWhile) set a cancellation flag that stops the source</li>
 *   <li>stateful ops (sorted, distinct) buffer; sorted releases everything in end() — a barrier</li>
 *   <li>a stream can be consumed only once</li>
 * </ul>
 */
public final class MyStream<T> {

    /** The downstream receiver, like java.util.stream.Sink. */
    interface Sink<T> {
        default void begin() { }
        void accept(T t);
        default void end() { }
        default boolean cancellationRequested() { return false; }
    }

    /** Wraps the downstream sink: each stage contributes one of these. */
    private interface StageOp<IN, OUT> { Sink<IN> wrap(Sink<OUT> downstream); }

    private final Supplier<Iterator<?>> source;      // only the head stage has a source
    private final MyStream<?> upstream;
    private final StageOp<?, T> op;
    private boolean consumed;

    private MyStream(Supplier<Iterator<?>> source, MyStream<?> upstream, StageOp<?, T> op) {
        this.source = source; this.upstream = upstream; this.op = op;
    }

    @SafeVarargs
    public static <T> MyStream<T> of(T... items) { return from(List.of(items)); }

    public static <T> MyStream<T> from(Iterable<T> it) { return new MyStream<>(it::iterator, null, null); }

    /** Infinite: seed, f(seed), f(f(seed)), ... */
    public static <T> MyStream<T> iterate(T seed, UnaryOperator<T> f) {
        return new MyStream<>(() -> new Iterator<T>() {
            T next = seed;
            public boolean hasNext() { return true; }
            public T next() { T cur = next; next = f.apply(next); return cur; }
        }, null, null);
    }

    private <R> MyStream<R> then(StageOp<T, R> op) {
        if (consumed) throw new IllegalStateException("stream has already been operated upon or closed");
        consumed = true;
        return new MyStream<>(null, this, op);
    }

    // ------------------------------------------------------------ intermediate (stateless)
    public MyStream<T> filter(Predicate<? super T> p) {
        return then(down -> new ChainedSink<>(down) { public void accept(T t) { if (p.test(t)) down.accept(t); } });
    }

    public <R> MyStream<R> map(Function<? super T, ? extends R> f) {
        return then(down -> new ChainedSink<T, R>(down) { public void accept(T t) { down.accept(f.apply(t)); } });
    }

    public <R> MyStream<R> flatMap(Function<? super T, ? extends Iterable<? extends R>> f) {
        return then(down -> new ChainedSink<T, R>(down) {
            public void accept(T t) {
                for (R r : f.apply(t)) { if (down.cancellationRequested()) return; down.accept(r); }
            }
        });
    }

    public MyStream<T> peek(java.util.function.Consumer<? super T> action) {
        return then(down -> new ChainedSink<>(down) { public void accept(T t) { action.accept(t); down.accept(t); } });
    }

    // ------------------------------------------------------------ intermediate (short-circuiting)
    public MyStream<T> limit(long max) {
        return then(down -> new ChainedSink<>(down) {
            long seen;
            public void accept(T t) { if (seen++ < max) down.accept(t); }
            public boolean cancellationRequested() { return seen >= max || down.cancellationRequested(); }
        });
    }

    public MyStream<T> takeWhile(Predicate<? super T> p) {
        return then(down -> new ChainedSink<>(down) {
            boolean taking = true;
            public void accept(T t) { if (taking && (taking = p.test(t))) down.accept(t); }
            public boolean cancellationRequested() { return !taking || down.cancellationRequested(); }
        });
    }

    // ------------------------------------------------------------ intermediate (stateful)
    public MyStream<T> distinct() {
        return then(down -> new ChainedSink<>(down) {
            final Set<T> seen = new HashSet<>();
            public void accept(T t) { if (seen.add(t)) down.accept(t); }
        });
    }

    @SuppressWarnings("unchecked")
    public MyStream<T> sorted() { return sorted((Comparator<? super T>) Comparator.naturalOrder()); }

    public MyStream<T> sorted(Comparator<? super T> cmp) {
        return then(down -> new ChainedSink<>(down) {
            final List<T> buffer = new ArrayList<>();
            public void accept(T t) { buffer.add(t); }                       // collect everything...
            public boolean cancellationRequested() { return false; }         // ...a barrier can't short-circuit upstream
            public void end() {                                              // ...then release, honouring downstream cancellation
                buffer.sort(cmp);
                for (T t : buffer) { if (down.cancellationRequested()) break; down.accept(t); }
                down.end();
            }
        });
    }

    // ------------------------------------------------------------ terminal
    /** Builds the sink chain from the terminal back to the head and pumps the source. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void evaluate(Sink<T> terminal) {
        if (consumed) throw new IllegalStateException("stream has already been operated upon or closed");
        consumed = true;
        Sink sink = terminal;
        MyStream stage = this;
        while (stage.upstream != null) {                                     // wrap: terminal ← op_n ← ... ← op_1
            sink = stage.op.wrap(sink);
            stage = stage.upstream;
        }
        Iterator<?> it = (Iterator<?>) stage.source.get();
        sink.begin();
        while (it.hasNext() && !sink.cancellationRequested()) sink.accept(it.next());
        sink.end();
    }

    public List<T> toList() {
        List<T> out = new ArrayList<>();
        evaluate(out::add);
        return List.copyOf(out);
    }

    public void forEach(java.util.function.Consumer<? super T> action) { evaluate(action::accept); }

    public long count() {
        long[] n = {0};
        evaluate(t -> n[0]++);
        return n[0];
    }

    public T reduce(T identity, BinaryOperator<T> op) {
        Object[] acc = {identity};
        evaluate(t -> acc[0] = op.apply(castT(acc[0]), t));
        return castT(acc[0]);
    }

    public Optional<T> findFirst() {
        Object[] found = {null};
        boolean[] done = {false};
        evaluate(new Sink<>() {
            public void accept(T t) { if (!done[0]) { found[0] = t; done[0] = true; } }
            public boolean cancellationRequested() { return done[0]; }
        });
        return Optional.ofNullable(castT(found[0]));
    }

    public boolean anyMatch(Predicate<? super T> p) {
        boolean[] hit = {false};
        evaluate(new Sink<>() {
            public void accept(T t) { if (p.test(t)) hit[0] = true; }
            public boolean cancellationRequested() { return hit[0]; }
        });
        return hit[0];
    }

    @SuppressWarnings("unchecked")
    private static <T> T castT(Object o) { return (T) o; }

    /** Base class for stage sinks: forwards begin/end/cancellation downstream by default. */
    private abstract static class ChainedSink<IN, OUT> implements Sink<IN> {
        final Sink<OUT> down;
        ChainedSink(Sink<OUT> down) { this.down = down; }
        public void begin() { down.begin(); }
        public void end() { down.end(); }
        public boolean cancellationRequested() { return down.cancellationRequested(); }
    }

    public static void main(String[] args) {
        Check.section("MyStream: lazy, vertical, short-circuiting");
        List<String> trace = new ArrayList<>();
        MyStream<Integer> s = MyStream.of(1, 2, 3, 4, 5)
                .filter(n -> { trace.add("filter " + n); return n % 2 == 1; })
                .map(n -> { trace.add("map " + n); return n * n; });
        Check.eq("nothing ran yet", trace, List.of());
        Check.eq("findFirst()", s.findFirst().orElseThrow(), 1);
        Check.eq("only the first element was pulled", trace, List.of("filter 1", "map 1"));

        Check.eq("filter/map/toList", MyStream.of(1, 2, 3, 4, 5).filter(n -> n % 2 == 1).map(n -> n * n).toList(), List.of(1, 9, 25));
        Check.eq("infinite iterate + limit", MyStream.iterate(1, x -> x * 2).limit(6).toList(), List.of(1, 2, 4, 8, 16, 32));
        Check.eq("takeWhile on infinite stream", MyStream.iterate(1, x -> x + 1).takeWhile(x -> x < 5).toList(), List.of(1, 2, 3, 4));
        Check.eq("flatMap", MyStream.of(List.of(1, 2), List.of(3)).flatMap(l -> l).toList(), List.of(1, 2, 3));
        Check.eq("distinct keeps first occurrence", MyStream.of("b", "a", "b", "c").distinct().toList(), List.of("b", "a", "c"));
        Check.eq("sorted (stateful barrier)", MyStream.of(5, 3, 9, 1).sorted().toList(), List.of(1, 3, 5, 9));
        Check.eq("sorted then limit", MyStream.of(5, 3, 9, 1).sorted(Comparator.reverseOrder()).limit(2).toList(), List.of(9, 5));
        Check.eq("reduce", MyStream.of(1, 2, 3, 4).reduce(0, Integer::sum), 10);
        Check.eq("count", MyStream.of("a", "b", "c").count(), 3L);

        List<Integer> pulled = new ArrayList<>();
        boolean any = MyStream.iterate(1, x -> x + 1).peek(pulled::add).anyMatch(x -> x > 3);
        Check.eq("anyMatch stops the infinite source at the first hit", any + " pulled=" + pulled, "true pulled=[1, 2, 3, 4]");

        List<Integer> sortedPulled = new ArrayList<>();
        MyStream.of(4, 3, 2, 1).peek(sortedPulled::add).sorted().limit(1).toList();
        Check.eq("sorted() must pull ALL elements before limit(1)", sortedPulled.size(), 4);

        MyStream<Integer> once = MyStream.of(1);
        once.toList();
        Check.throwsEx("terminal op twice", IllegalStateException.class, once::toList);
        MyStream<Integer> branched = MyStream.of(1);
        branched.map(x -> x);
        Check.throwsEx("two pipelines from one stage", IllegalStateException.class, () -> branched.map(x -> x));

        Check.section("Same answers as java.util.stream");
        List<String> words = List.of("delta", "alpha", "charlie", "bravo", "alpha", "echo");
        Check.eq("distinct/sorted/map length/limit",
                MyStream.from(words).distinct().sorted().map(String::length).limit(3).toList(),
                words.stream().distinct().sorted().map(String::length).limit(3).toList());
        Check.summary();
    }
}
