package com.javaprep.functionalstreams;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.IntSummaryStatistics;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static java.util.stream.Collectors.averagingDouble;
import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.filtering;
import static java.util.stream.Collectors.flatMapping;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.maxBy;
import static java.util.stream.Collectors.partitioningBy;
import static java.util.stream.Collectors.teeing;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

/** Laziness, every intermediate and terminal operation, every collector family, reduce rules, parallel pitfalls. */
public class StreamsDemo {

    record Emp(String name, String dept, double salary, List<String> skills) { }

    static final List<Emp> EMPS = List.of(
            new Emp("Asha", "ENG", 120, List.of("java", "k8s")),
            new Emp("Bala", "ENG", 100, List.of("java")),
            new Emp("Chitra", "HR", 70, List.of("excel")),
            new Emp("Dev", "SALES", 90, List.of("excel", "crm")),
            new Emp("Esha", "HR", 80, List.of()));

    public static void main(String[] args) {
        Check.section("1. Laziness and vertical execution");
        List<String> trace = new ArrayList<>();
        Stream<Integer> pipeline = Stream.of(1, 2, 3, 4).filter(n -> { trace.add("f" + n); return n % 2 == 0; }).map(n -> { trace.add("m" + n); return n * 10; });
        Check.eq("nothing runs before the terminal op", trace, List.of());
        Optional<Integer> first = pipeline.findFirst();
        Check.eq("findFirst: element-by-element, stops early", trace, List.of("f1", "f2", "m2"));
        Check.eq("result", first.orElseThrow(), 20);
        Stream<String> once = Stream.of("a");
        once.count();
        Check.throwsEx("reusing a stream", IllegalStateException.class, once::count);
        List<String> peeked = new ArrayList<>();
        long cnt = List.of("a", "b").stream().peek(peeked::add).count();
        Check.eq("count() on a SIZED source may skip peek (JDK 9+)", cnt + " peeked=" + peeked.size(), "2 peeked=0");
        Check.eq("infinite stream + limit", Stream.iterate(1, x -> x * 2).limit(5).toList(), List.of(1, 2, 4, 8, 16));
        Check.eq("iterate(seed, hasNext, next)", Stream.iterate(1, x -> x < 50, x -> x * 3).toList(), List.of(1, 3, 9, 27));

        Check.section("2. Intermediate operations");
        Check.eq("flatMap skills", EMPS.stream().flatMap(e -> e.skills().stream()).distinct().sorted().toList(), List.of("crm", "excel", "java", "k8s"));
        Check.eq("mapMulti (expand each n into n copies)", Stream.of(1, 2, 3).<Integer>mapMulti((n, sink) -> { for (int i = 0; i < n; i++) sink.accept(n); }).toList(), List.of(1, 2, 2, 3, 3, 3));
        Check.eq("distinct keeps first occurrence", Stream.of("b", "a", "b", "c", "a").distinct().toList(), List.of("b", "a", "c"));
        Check.eq("sorted(comparing salary desc)", EMPS.stream().sorted(Comparator.comparingDouble(Emp::salary).reversed()).map(Emp::name).limit(2).toList(), List.of("Asha", "Bala"));
        Check.eq("skip(2).limit(2)", IntStream.rangeClosed(1, 10).skip(2).limit(2).boxed().toList(), List.of(3, 4));
        Check.eq("takeWhile(< 4) on 1,2,5,3", Stream.of(1, 2, 5, 3).takeWhile(n -> n < 4).toList(), List.of(1, 2));
        Check.eq("dropWhile(< 4) on 1,2,5,3", Stream.of(1, 2, 5, 3).dropWhile(n -> n < 4).toList(), List.of(5, 3));
        Check.eq("filter vs takeWhile on 1,2,5,3", Stream.of(1, 2, 5, 3).filter(n -> n < 4).toList(), List.of(1, 2, 3));
        Check.eq("mapToInt + sum", EMPS.stream().mapToInt(e -> e.skills().size()).sum(), 6);
        Check.throwsEx("sorted() on non-Comparable elements", ClassCastException.class, () -> Stream.of(new Object(), new Object()).sorted().toList());

        Check.section("3. Terminal operations");
        Check.eq("reduce(0, Integer::sum)", Stream.of(1, 2, 3, 4).reduce(0, Integer::sum), 10);
        Check.eq("reduce(BinaryOperator) on empty → Optional.empty", Stream.<Integer>empty().reduce(Integer::sum), Optional.empty());
        Check.eq("3-arg reduce: total characters", Stream.of("ab", "cde").reduce(0, (acc, s) -> acc + s.length(), Integer::sum), 5);
        Check.eq("WRONG identity in parallel: reduce(10, sum)", Stream.of(1, 2, 3).parallel().reduce(10, Integer::sum) != 16, true);
        Check.eq("min / max", Stream.of(5, 1, 9).min(Integer::compare).get() + "/" + Stream.of(5, 1, 9).max(Integer::compare).get(), "1/9");
        Check.eq("allMatch on EMPTY stream", Stream.<Integer>empty().allMatch(n -> n > 100), true);
        Check.eq("anyMatch on EMPTY stream", Stream.<Integer>empty().anyMatch(n -> n > 100), false);
        Check.eq("noneMatch", Stream.of(1, 3, 5).noneMatch(n -> n % 2 == 0), true);
        Check.eq("toArray(String[]::new)", Stream.of("x", "y").toArray(String[]::new).getClass().getSimpleName(), "String[]");
        IntSummaryStatistics stats = IntStream.of(4, 8, 15, 16, 23, 42).summaryStatistics();
        Check.eq("summaryStatistics", stats.getMin() + "," + stats.getMax() + "," + stats.getAverage() + "," + stats.getSum(), "4,42,18.0,108");
        Check.throwsEx("Stream.toList() is unmodifiable", UnsupportedOperationException.class, () -> Stream.of(1).toList().add(2));
        Check.eq("Collectors.toList() is mutable (ArrayList in practice)", Stream.of(1).collect(toList()).add(2), true);

        Check.section("4. Collectors");
        Check.eq("joining(\", \", \"[\", \"]\")", EMPS.stream().map(Emp::name).collect(joining(", ", "[", "]")), "[Asha, Bala, Chitra, Dev, Esha]");
        Check.eq("groupingBy dept → counting (TreeMap)", EMPS.stream().collect(groupingBy(Emp::dept, TreeMap::new, counting())), Map.of("ENG", 2L, "HR", 2L, "SALES", 1L));
        Check.eq("groupingBy dept → averagingDouble salary", EMPS.stream().collect(groupingBy(Emp::dept, TreeMap::new, averagingDouble(Emp::salary))).toString(), "{ENG=110.0, HR=75.0, SALES=90.0}");
        Check.eq("groupingBy dept → mapping(name)", EMPS.stream().collect(groupingBy(Emp::dept, TreeMap::new, mapping(Emp::name, toList()))).get("HR"), List.of("Chitra", "Esha"));
        Check.eq("groupingBy dept → maxBy salary", EMPS.stream().collect(groupingBy(Emp::dept, maxBy(Comparator.comparingDouble(Emp::salary)))).get("HR").map(Emp::name).orElse(""), "Esha");
        Check.eq("filtering keeps empty groups (vs filter before)", EMPS.stream().collect(groupingBy(Emp::dept, TreeMap::new, filtering(e -> e.salary() > 95, counting()))).toString(), "{ENG=2, HR=0, SALES=0}");
        Check.eq("flatMapping skills per dept", EMPS.stream().collect(groupingBy(Emp::dept, TreeMap::new, flatMapping(e -> e.skills().stream(), Collectors.toCollection(TreeSet::new)))).get("ENG").toString(), "[java, k8s]");
        Check.eq("partitioningBy always has both keys", EMPS.stream().filter(e -> e.salary() > 1000).collect(partitioningBy(e -> true)).keySet().size(), 2);
        Check.throwsEx("toMap with duplicate keys", IllegalStateException.class, () -> EMPS.stream().collect(toMap(Emp::dept, Emp::name)));
        Check.eq("toMap with merge function", EMPS.stream().collect(toMap(Emp::dept, Emp::name, (a, b) -> a + "+" + b, TreeMap::new)).get("ENG"), "Asha+Bala");
        Check.throwsEx("toMap with a null value", NullPointerException.class, () -> Stream.of("a").collect(toMap(Function.identity(), s -> (String) null)));
        Check.eq("teeing(min, max)", Stream.of(3, 9, 1).collect(teeing(Collectors.minBy(Integer::compare), Collectors.maxBy(Integer::compare), (mn, mx) -> mn.get() + ".." + mx.get())), "1..9");
        Check.eq("collectingAndThen(toList, unmodifiable)", Stream.of(1).collect(Collectors.collectingAndThen(toList(), Collections::unmodifiableList)).getClass().getSimpleName().contains("Unmodifiable"), true);
        Collector<String, StringBuilder, String> concat = Collector.of(StringBuilder::new, StringBuilder::append, StringBuilder::append, StringBuilder::toString);
        Check.eq("custom Collector.of", Stream.of("a", "b", "c").collect(concat), "abc");
        Map<Character, Long> freq = "mississippi".chars().mapToObj(c -> (char) c).collect(groupingBy(Function.identity(), LinkedHashMap::new, counting()));
        Check.eq("char frequency in insertion order", freq.toString(), "{m=1, i=4, s=4, p=2}");

        Check.section("5. Parallel streams");
        List<Integer> unsafe = new ArrayList<>();
        try { IntStream.range(0, 20_000).parallel().forEach(unsafe::add); } catch (RuntimeException e) { /* may throw AIOOBE */ }
        Check.show("forEach(list::add) in parallel lost or crashed: size", unsafe.size() + " (expected 20000)");
        List<Integer> safe = IntStream.range(0, 20_000).parallel().boxed().toList();
        Check.eq("collect/toList in parallel is correct and ordered", safe.size() == 20_000 && safe.get(19_999) == 19_999, true);
        Check.eq("common pool parallelism = cores - 1 (min 1)", java.util.concurrent.ForkJoinPool.commonPool().getParallelism(), Math.max(1, Runtime.getRuntime().availableProcessors() - 1));
        Set<String> threads = Collections.synchronizedSet(new TreeSet<>());
        IntStream.range(0, 1000).parallel().forEach(i -> threads.add(Thread.currentThread().getName().replaceAll("\\d+$", "N")));
        Check.show("threads used by a parallel stream", threads);
        Check.eq("Arrays.stream range", Arrays.stream(new int[]{1, 2, 3, 4}, 1, 3).sum(), 5);
        Check.summary();
    }
}
