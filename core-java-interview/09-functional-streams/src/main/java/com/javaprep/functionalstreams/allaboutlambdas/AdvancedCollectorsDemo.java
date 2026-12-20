package com.javaprep.functionalstreams.allaboutlambdas;

import com.javaprep.common.Check;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Employee;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Trade;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ForkJoinPool;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Collector;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.partitioningBy;
import static java.util.stream.Collectors.toList;

/**
 * AllAboutLambdas, part 6: custom collection, grouping and partitioning, statistics, and parallel
 * streams.
 *
 * <p>Ported from {@code advancedstreams} (CustomCollector, GroupingAndPartitioning, Stats),
 * {@code parallellstreams} (ParallelStreams, PerformanceMeasurement) and
 * {@code newfeatures/ParallelStreamsFeature}.
 *
 * <p>Maps are collected into {@link TreeMap} and employees are mapped to names, so the printed
 * output is deterministic. The original printed HashMaps of Employee objects.
 */
public class AdvancedCollectorsDemo {

    /** groupingBy(classifier) with the values reduced to sorted names. */
    static Collector<Employee, ?, Map<String, List<String>>> namesBy(java.util.function.Function<Employee, String> key) {
        return groupingBy(key, TreeMap::new, mapping(Employee::name, toList()));
    }

    public static void main(String[] args) throws Exception {
        List<Trade> trades = SampleData.trades();
        List<Employee> emps = SampleData.detailedEmployees();

        Check.section("1. collect(supplier, accumulator, combiner) (CustomCollector)");
        Supplier<StringBuilder> supplier = StringBuilder::new;
        BiConsumer<StringBuilder, Trade> accumulator = (sb, trade) -> sb.append(trade.instrument()).append(",");
        BiConsumer<StringBuilder, StringBuilder> combiner = (s1, s2) -> s1.append(s2);   // used only in parallel
        Check.eq("three-function collect", trades.stream().collect(supplier, accumulator, combiner).toString(), "GOOG,APPL,IBM,IBM,");
        Check.eq("same result in parallel: the combiner merges partial builders",
                trades.parallelStream().collect(supplier, accumulator, combiner).toString(), "GOOG,APPL,IBM,IBM,");
        Check.eq("modern equivalent: map + joining (no trailing comma)", trades.stream().map(Trade::instrument).collect(joining(",")), "GOOG,APPL,IBM,IBM");
        Collector<Trade, int[], Integer> totalQuantity = Collector.of(() -> new int[1], (a, t) -> a[0] += t.quantity(),
                (a, b) -> { a[0] += b[0]; return a; }, a -> a[0]);
        Check.eq("Collector.of with a finisher", trades.stream().collect(totalQuantity), 9_200_000);

        Check.section("2. groupingBy (GroupingAndPartitioning)");
        Check.eq("by department", emps.stream().collect(namesBy(Employee::department)).toString(),
                "{Finance=[Harry Barry], IT=[Hasro Biko], Marketing=[John Bhaijan, Kirk Carlos], Strategy=[Ram Nivas]}");
        Check.eq("by city", emps.stream().collect(namesBy(Employee::city)).toString(),
                "{Hyderabad=[John Bhaijan], London=[Harry Barry, Ram Nivas], New York=[Hasro Biko, Kirk Carlos]}");
        Map<String, Map<String, List<String>>> deptCity = emps.stream()
                .collect(groupingBy(Employee::department, TreeMap::new, namesBy(Employee::city)));
        Check.eq("two levels: department → city", deptCity.get("Marketing").toString(), "{Hyderabad=[John Bhaijan], New York=[Kirk Carlos]}");
        Check.eq("groupingBy + counting", emps.stream().collect(groupingBy(Employee::city, TreeMap::new, Collectors.counting())).toString(),
                "{Hyderabad=1, London=2, New York=2}");

        Check.section("3. partitioningBy (GroupingAndPartitioning)");
        Map<Boolean, List<String>> execs = emps.stream().collect(partitioningBy(Employee::isExecutive, mapping(Employee::name, toList())));
        Check.eq("executives vs the rest", execs.toString(), "{false=[Hasro Biko, Kirk Carlos], true=[Harry Barry, Ram Nivas, John Bhaijan]}");
        Map<Boolean, Map<String, List<String>>> execByDept = emps.stream().collect(partitioningBy(Employee::isExecutive, namesBy(Employee::department)));
        Check.eq("partition, then group by department", execByDept.get(false).toString(), "{IT=[Hasro Biko], Marketing=[Kirk Carlos]}");
        Map<Boolean, Map<Boolean, List<String>>> multi = emps.stream()
                .collect(partitioningBy(Employee::isExecutive, partitioningBy(Employee::isSenior, mapping(Employee::name, toList()))));
        Check.eq("multi-level partition: executive → senior", multi.toString(),
                "{false={false=[Hasro Biko], true=[Kirk Carlos]}, true={false=[], true=[Harry Barry, Ram Nivas, John Bhaijan]}}");
        Check.eq("partitioningBy always has BOTH keys, even when one is empty", multi.get(true).get(false), List.of());

        Check.section("4. Statistics, range, rangeClosed (Stats)");
        IntSummaryStatistics s = trades.stream().collect(Collectors.summarizingInt(Trade::quantity));
        Check.eq("summarizingInt: count, sum, min, avg, max in ONE pass", s.toString(),
                "IntSummaryStatistics{count=4, sum=9200000, min=200000, average=2300000.000000, max=4000000}");
        Check.eq("IntStream.range(10, 20): end exclusive", IntStream.range(10, 20).count(), 10L);
        Check.eq("IntStream.rangeClosed(10, 20): end inclusive", IntStream.rangeClosed(10, 20).count(), 11L);
        Check.eq("max / min / average of 10..20",
                IntStream.rangeClosed(10, 20).max().getAsInt() + "," + IntStream.rangeClosed(10, 20).min().getAsInt() + "," + IntStream.rangeClosed(10, 20).average().getAsDouble(),
                "20,10,15.0");
        IntSummaryStatistics once = IntStream.rangeClosed(10, 20).summaryStatistics();
        Check.eq("…or all of them from one stream", once.getMax() + "," + once.getMin() + "," + once.getAverage(), "20,10,15.0");

        Check.section("5. Parallel streams (ParallelStreams, ParallelStreamsFeature)");
        int serialSum = trades.stream().filter(Trade::isBigTrade).map(Trade::quantity).reduce(Integer::sum).orElse(0);
        int parallelSum = trades.stream().parallel().filter(Trade::isBigTrade).map(Trade::quantity).reduce(Integer::sum).orElse(0);
        Check.eq("serial == parallel for an associative reduce", parallelSum, serialSum);
        Check.eq("stream().parallel() ≡ parallelStream()", trades.parallelStream().filter(Trade::isBigTrade).count(),
                trades.stream().parallel().filter(Trade::isBigTrade).count());
        Set<String> threads = Collections.synchronizedSet(new TreeSet<>());
        IntStream.range(0, 2_000).parallel().forEach(i -> threads.add(Thread.currentThread().getName().replaceAll("\\d+$", "N")));
        Check.show("threads used (machine dependent)", threads);
        try (ForkJoinPool ten = new ForkJoinPool(10)) {               // AutoCloseable since Java 19
            Check.eq("new ForkJoinPool(10).getParallelism() (howManyThreads)", ten.getParallelism(), 10);
        }

        int before = ForkJoinPool.commonPool().getParallelism();     // the common pool is created on first use
        String key = "java.util.concurrent.ForkJoinPool.common.parallelism";
        System.setProperty(key, "10");                                 // what the book's changeParallellism() does
        Check.eq("setting the property AFTER the pool exists has no effect", ForkJoinPool.commonPool().getParallelism(), before);
        System.clearProperty(key);
        // It only works as a JVM flag: -Djava.util.concurrent.ForkJoinPool.common.parallelism=10

        ForkJoinPool custom = new ForkJoinPool(3);
        try {
            Set<String> customThreads = custom.submit(() -> IntStream.range(0, 2_000).parallel()
                    .mapToObj(i -> Thread.currentThread().getName().replaceAll("\\d+$", "N"))
                    .collect(Collectors.toCollection(TreeSet::new))).get();
            Check.eq("a parallel stream started inside a custom pool runs in that pool",
                    customThreads.stream().allMatch(n -> n.startsWith("ForkJoinPool-") && n.endsWith("-worker-N")), true);
        } finally {
            custom.shutdown();
        }

        Check.section("6. Measuring serial vs parallel (PerformanceMeasurement)");
        List<Trade> many = SampleData.trades(100);
        Instant start = Instant.now();
        int serial = many.stream().map(Trade::quantity).reduce(0, Integer::sum);
        Duration serialTime = Duration.between(start, Instant.now());
        start = Instant.now();
        int par = many.parallelStream().map(Trade::quantity).reduce(0, Integer::sum);
        Duration parallelTime = Duration.between(start, Instant.now());
        Check.eq("same total either way", par, serial);
        Check.show("serial time  (100 trades, single run)", serialTime.toNanos() / 1_000 + " µs");
        Check.show("parallel time (100 trades, single run)", parallelTime.toNanos() / 1_000 + " µs");
        // For 100 elements parallel is usually SLOWER (splitting and thread hand-off cost more than the work).
        // Use JMH for real measurements: one Instant.now() pair includes JIT warm-up and class loading.
        Check.summary();
    }
}
