package com.javaprep.collections.demos;

import java.util.*;
import java.util.stream.*;

/**
 * Streams over collections and the Collectors API.
 * Run: java StreamsCollectorsDemo.java
 */
public class StreamsCollectorsDemo {
    static void p(String label, Object value) { System.out.printf("%-38s %s%n", label, value); }

    record Emp(String name, String dept, double salary, int age) {}

    public static void main(String[] args) {
        List<Emp> emps = List.of(
                new Emp("Asha", "IT", 120, 30), new Emp("Bharat", "HR", 80, 45),
                new Emp("Chitra", "IT", 95, 26), new Emp("Dev", "Sales", 70, 35),
                new Emp("Esha", "HR", 85, 29), new Emp("Farhan", "IT", 130, 40));

        System.out.println("===== Basic pipeline =====");
        p("IT names, salary desc", emps.stream().filter(e -> e.dept().equals("IT"))
                .sorted(Comparator.comparingDouble(Emp::salary).reversed()).map(Emp::name).toList());
        p("count age > 30", emps.stream().filter(e -> e.age() > 30).count());
        p("anyMatch salary > 125", emps.stream().anyMatch(e -> e.salary() > 125));
        p("allMatch age > 20", emps.stream().allMatch(e -> e.age() > 20));
        p("max salary", emps.stream().max(Comparator.comparingDouble(Emp::salary)).map(Emp::name).orElse("-"));
        p("total salary (reduce)", emps.stream().map(Emp::salary).reduce(0.0, Double::sum));
        p("distinct depts", emps.stream().map(Emp::dept).distinct().toList());
        p("skip(2).limit(2)", emps.stream().skip(2).limit(2).map(Emp::name).toList());

        System.out.println("\n===== toList / toSet / toCollection / toMap =====");
        p("toSet(depts)", emps.stream().map(Emp::dept).collect(Collectors.toSet()));
        p("toCollection(TreeSet::new)", emps.stream().map(Emp::name).collect(Collectors.toCollection(TreeSet::new)));
        p("toMap(name -> salary)", emps.stream().collect(Collectors.toMap(Emp::name, Emp::salary)));
        p("toMap(dept, salary, max, TreeMap)", emps.stream().collect(
                Collectors.toMap(Emp::dept, Emp::salary, Math::max, TreeMap::new)));
        try {
            emps.stream().collect(Collectors.toMap(Emp::dept, Emp::name));
        } catch (IllegalStateException e) { p("toMap duplicate key", "IllegalStateException"); }

        System.out.println("\n===== groupingBy =====");
        p("groupingBy(dept)", emps.stream().collect(Collectors.groupingBy(Emp::dept,
                TreeMap::new, Collectors.mapping(Emp::name, Collectors.toList()))));
        p("groupingBy(dept, counting)", emps.stream().collect(Collectors.groupingBy(Emp::dept, Collectors.counting())));
        p("groupingBy(dept, averaging)", emps.stream().collect(Collectors.groupingBy(Emp::dept, Collectors.averagingDouble(Emp::salary))));
        p("groupingBy(dept, summing)", emps.stream().collect(Collectors.groupingBy(Emp::dept, Collectors.summingDouble(Emp::salary))));
        p("groupingBy(dept, maxBy)", emps.stream().collect(Collectors.groupingBy(Emp::dept,
                Collectors.collectingAndThen(Collectors.maxBy(Comparator.comparingDouble(Emp::salary)), o -> o.get().name()))));
        p("groupingBy(dept, filtering age<35)", emps.stream().collect(Collectors.groupingBy(Emp::dept,
                Collectors.filtering(e -> e.age() < 35, Collectors.mapping(Emp::name, Collectors.toList())))));

        System.out.println("\n===== partitioningBy / joining / summarizing =====");
        p("partitioningBy(salary >= 90)", emps.stream().collect(Collectors.partitioningBy(e -> e.salary() >= 90,
                Collectors.mapping(Emp::name, Collectors.toList()))));
        p("joining", emps.stream().map(Emp::name).collect(Collectors.joining(", ", "[", "]")));
        DoubleSummaryStatistics st = emps.stream().collect(Collectors.summarizingDouble(Emp::salary));
        p("summarizingDouble", String.format("min=%.0f max=%.0f avg=%.2f sum=%.0f n=%d",
                st.getMin(), st.getMax(), st.getAverage(), st.getSum(), st.getCount()));
        p("teeing(min, max) (Java 12)", emps.stream().map(Emp::age).collect(Collectors.teeing(
                Collectors.minBy(Integer::compare), Collectors.maxBy(Integer::compare),
                (mn, mx) -> mn.get() + ".." + mx.get())));

        System.out.println("\n===== flatMap & word frequency =====");
        List<List<Integer>> nested = List.of(List.of(1, 2), List.of(3), List.of(4, 5));
        p("flatMap", nested.stream().flatMap(List::stream).toList());
        String text = "to be or not to be that is the question";
        Map<String, Long> wf = Arrays.stream(text.split(" "))
                .collect(Collectors.groupingBy(w -> w, LinkedHashMap::new, Collectors.counting()));
        p("word frequency (LinkedHashMap)", wf);
        p("top 2 words", wf.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed()).limit(2).toList());
    }
}
