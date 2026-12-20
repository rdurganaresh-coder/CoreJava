package com.javaprep.functionalstreams;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;

/** Lambda capture and identity, the function catalogue, composition, method references, currying, memoisation. */
public class LambdasDemo {

    private int field = 0;
    private final String label = "outer";

    Runnable fieldMutator() { return () -> field++; }                       // fields CAN be mutated
    Supplier<String> whatIsThis() { return () -> this.label; }              // this = enclosing instance

    static Runnable nonCapturing() { return () -> { }; }
    static Supplier<Integer> capturing(int x) { return () -> x; }

    @FunctionalInterface interface TriFunction<A, B, C, R> { R apply(A a, B b, C c); }

    static final Map<Integer, Long> MEMO = new HashMap<>();
    static long fib(int n) {
        if (n < 2) return n;
        Long cached = MEMO.get(n);
        if (cached != null) return cached;
        long v = fib(n - 1) + fib(n - 2);                                   // not computeIfAbsent: recursive modification → CME
        MEMO.put(n, v);
        return v;
    }

    public static void main(String[] args) {
        Check.section("1. Capture and identity");
        Check.eq("non-capturing lambda: same instance every time", nonCapturing() == nonCapturing(), true);
        Check.eq("capturing lambda: new instance per evaluation", capturing(1) == capturing(1), false);
        LambdasDemo outer = new LambdasDemo();
        Runnable inc = outer.fieldMutator();
        inc.run();
        inc.run();
        Check.eq("lambda mutates an instance field", outer.field, 2);
        Check.eq("this inside a lambda = enclosing object", outer.whatIsThis().get(), "outer");
        Check.eq("lambda class is hidden (spun by LambdaMetafactory)", nonCapturing().getClass().isHidden(), true);
        Object target = (Runnable) () -> { };
        Check.eq("a cast supplies the target type", target instanceof Runnable, true);

        Check.section("2. Core interfaces");
        Supplier<List<String>> sup = ArrayList::new;
        Consumer<List<String>> addX = l -> l.add("x");
        Function<String, Integer> len = String::length;
        BiFunction<Integer, Integer, Integer> add = Integer::sum;
        UnaryOperator<String> upper = String::toUpperCase;
        BinaryOperator<Integer> max = BinaryOperator.maxBy(Comparator.naturalOrder());
        Predicate<String> empty = String::isEmpty;
        List<String> l = sup.get();
        addX.andThen(x -> x.add("y")).accept(l);
        Check.eq("Consumer.andThen", l, List.of("x", "y"));
        Check.eq("Integer + Integer + String: numbers add FIRST (4+3), then concat", len.apply("four") + add.apply(1, 2) + upper.apply("a"), "7A");
        Check.eq("BinaryOperator.maxBy", max.apply(3, 9), 9);
        Check.eq("Predicate.not(String::isEmpty)", List.of("a", "", "b").stream().filter(Predicate.not(empty)).toList(), List.of("a", "b"));
        Predicate<Integer> positive = n -> n > 0, even = n -> n % 2 == 0;
        Check.eq("and / or / negate", positive.and(even).test(4) + "," + positive.or(even).test(-3) + "," + positive.negate().test(-1), "true,false,true");
        Check.eq("Predicate.isEqual(\"a\")", Predicate.isEqual("a").test("a"), true);
        ToIntFunction<String> toInt = Integer::parseInt;
        IntBinaryOperator mul = (a, b) -> a * b;
        Check.eq("primitive specialisations (no boxing)", mul.applyAsInt(toInt.applyAsInt("6"), 7), 42);

        Check.section("3. Composition");
        Function<Integer, Integer> plus1 = x -> x + 1, times2 = x -> x * 2;
        Check.eq("plus1.andThen(times2).apply(3) = (3+1)*2", plus1.andThen(times2).apply(3), 8);
        Check.eq("plus1.compose(times2).apply(3) = 3*2+1", plus1.compose(times2).apply(3), 7);
        Check.eq("Function.identity()", Function.<String>identity().apply("same"), "same");
        Comparator<String> byLenThenAlpha = Comparator.comparingInt(String::length).thenComparing(Comparator.reverseOrder());
        List<String> words = new ArrayList<>(List.of("bb", "a", "cc", "ddd", "c"));
        words.sort(byLenThenAlpha);
        Check.eq("comparingInt(length).thenComparing(reverseOrder())", words, List.of("c", "a", "cc", "bb", "ddd"));
        List<String> withNulls = new ArrayList<>(java.util.Arrays.asList("b", null, "a"));
        withNulls.sort(Comparator.nullsLast(Comparator.naturalOrder()));
        Check.eq("Comparator.nullsLast", withNulls, java.util.Arrays.asList("a", "b", null));

        Check.section("4. Method references: four kinds");
        Function<String, Integer> staticRef = Integer::parseInt;
        String prefix = "pre-";
        Function<String, String> boundRef = prefix::concat;
        BiFunction<String, String, Integer> unboundRef = String::compareToIgnoreCase;
        Function<Integer, int[]> arrayCtor = int[]::new;
        Check.eq("static Integer::parseInt", staticRef.apply("12"), 12);
        Check.eq("bound prefix::concat", boundRef.apply("fix"), "pre-fix");
        Check.eq("unbound String::compareToIgnoreCase", unboundRef.apply("A", "a"), 0);
        Check.eq("constructor int[]::new", arrayCtor.apply(5).length, 5);
        String nothing = null;
        Check.throwsEx("bound reference on null fails at CREATION time", NullPointerException.class, () -> { Supplier<Integer> s = nothing::length; return s; });
        Supplier<Integer> lazyLambda = () -> nothing.length();
        Check.that("an equivalent lambda only fails when called", lazyLambda != null);

        Check.section("5. Custom functional interface, currying, memoisation");
        TriFunction<Integer, Integer, Integer, Integer> vol = (a, b, c) -> a * b * c;
        Check.eq("TriFunction", vol.apply(2, 3, 4), 24);
        Function<Integer, Function<Integer, Integer>> curriedAdd = a -> b -> a + b;
        Function<Integer, Integer> add10 = curriedAdd.apply(10);
        Check.eq("currying: add10.apply(5)", add10.apply(5), 15);
        Check.eq("memoised fib(90)", fib(90), 2880067194370816120L);
        Map<Integer, Integer> m = new HashMap<>();
        Check.throwsEx("recursive computeIfAbsent on HashMap", java.util.ConcurrentModificationException.class, () -> recursiveCompute(m, 20));
        Check.summary();
    }

    static int recursiveCompute(Map<Integer, Integer> m, int n) {
        if (n < 2) return n;
        return m.computeIfAbsent(n, k -> recursiveCompute(m, k - 1) + recursiveCompute(m, k - 2));
    }
}
