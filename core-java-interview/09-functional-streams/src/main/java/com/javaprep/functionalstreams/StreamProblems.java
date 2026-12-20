package com.javaprep.functionalstreams;

import com.javaprep.common.Check;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static java.util.Comparator.comparingDouble;
import static java.util.stream.Collectors.averagingDouble;
import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.partitioningBy;
import static java.util.stream.Collectors.toList;

/** The 30 Java 8 stream questions asked most often in interviews, each answered in one pipeline. */
public final class StreamProblems {
    private StreamProblems() { }

    public record Employee(int id, String name, int age, String gender, String dept, int joinYear, double salary) { }

    public static final List<Employee> EMPLOYEES = List.of(
            new Employee(1, "Arjun", 32, "M", "IT", 2015, 85_000),
            new Employee(2, "Meera", 28, "F", "HR", 2018, 52_000),
            new Employee(3, "Kiran", 45, "M", "Finance", 2010, 120_000),
            new Employee(4, "Divya", 25, "F", "IT", 2021, 60_000),
            new Employee(5, "Rahul", 38, "M", "Sales", 2012, 70_000),
            new Employee(6, "Sneha", 30, "F", "Finance", 2016, 95_000),
            new Employee(7, "Vikram", 50, "M", "IT", 2008, 150_000),
            new Employee(8, "Anjali", 27, "F", "Sales", 2020, 48_000),
            new Employee(9, "Rohit", 35, "M", "HR", 2014, 65_000),
            new Employee(10, "Pooja", 41, "F", "IT", 2011, 110_000));

    public static void main(String[] args) {
        List<Employee> e = EMPLOYEES;
        Check.section("Employee questions");
        Check.eq("Q1  count by gender", e.stream().collect(groupingBy(Employee::gender, TreeMap::new, counting())), Map.of("F", 5L, "M", 5L));
        Check.eq("Q2  all department names (distinct, sorted)", e.stream().map(Employee::dept).distinct().sorted().toList(), List.of("Finance", "HR", "IT", "Sales"));
        Check.eq("Q3  average age by gender", e.stream().collect(groupingBy(Employee::gender, TreeMap::new, averagingDouble(Employee::age))).toString(), "{F=30.2, M=40.0}");
        Check.eq("Q4  highest paid employee", e.stream().max(comparingDouble(Employee::salary)).map(Employee::name).orElse(""), "Vikram");
        Check.eq("Q5  names of those who joined after 2015", e.stream().filter(x -> x.joinYear() > 2015).map(Employee::name).toList(), List.of("Meera", "Divya", "Sneha", "Anjali"));
        Check.eq("Q6  count per department", e.stream().collect(groupingBy(Employee::dept, TreeMap::new, counting())).toString(), "{Finance=2, HR=2, IT=4, Sales=2}");
        Check.eq("Q7  average salary per department", e.stream().collect(groupingBy(Employee::dept, TreeMap::new, averagingDouble(Employee::salary))).toString(),
                "{Finance=107500.0, HR=58500.0, IT=101250.0, Sales=59000.0}");
        Check.eq("Q8  youngest male in IT", e.stream().filter(x -> x.gender().equals("M") && x.dept().equals("IT")).min(Comparator.comparingInt(Employee::age)).map(Employee::name).orElse(""), "Arjun");
        Check.eq("Q9  most experienced (earliest join)", e.stream().min(Comparator.comparingInt(Employee::joinYear)).map(Employee::name).orElse(""), "Vikram");
        Check.eq("Q10 males and females in Sales", e.stream().filter(x -> x.dept().equals("Sales")).collect(groupingBy(Employee::gender, TreeMap::new, counting())).toString(), "{F=1, M=1}");
        Check.eq("Q11 average and total salary", String.format("%.1f / %.1f", e.stream().mapToDouble(Employee::salary).average().orElse(0), e.stream().mapToDouble(Employee::salary).sum()), "85500.0 / 855000.0");
        Check.eq("Q12 partition by age <= 30", e.stream().collect(partitioningBy(x -> x.age() <= 30, mapping(Employee::name, toList()))).get(true), List.of("Meera", "Divya", "Sneha", "Anjali"));
        Check.eq("Q13 oldest employee: name, age, dept", e.stream().max(Comparator.comparingInt(Employee::age)).map(x -> x.name() + "," + x.age() + "," + x.dept()).orElse(""), "Vikram,50,IT");
        Check.eq("Q14 second highest salary", e.stream().map(Employee::salary).distinct().sorted(Comparator.reverseOrder()).skip(1).findFirst().orElse(0.0), 120_000.0);
        Check.eq("Q15 top 3 earners", e.stream().sorted(comparingDouble(Employee::salary).reversed()).limit(3).map(Employee::name).toList(), List.of("Vikram", "Kiran", "Pooja"));
        Check.eq("Q16 highest paid per department", e.stream().collect(groupingBy(Employee::dept, TreeMap::new,
                Collectors.collectingAndThen(Collectors.maxBy(comparingDouble(Employee::salary)), o -> o.map(Employee::name).orElse("")))).toString(),
                "{Finance=Kiran, HR=Rohit, IT=Vikram, Sales=Rahul}");
        Check.eq("Q17 names joined with comma, sorted", e.stream().map(Employee::name).sorted().limit(4).collect(joining(", ")), "Anjali, Arjun, Divya, Kiran");
        Check.eq("Q18 salary raise 10% for IT (new list)", e.stream().filter(x -> x.dept().equals("IT")).mapToDouble(x -> x.salary() * 1.1).sum(), 445_500.0);
        Check.eq("Q19 id → name map", e.stream().filter(x -> x.id() <= 3).collect(Collectors.toMap(Employee::id, Employee::name)), Map.of(1, "Arjun", 2, "Meera", 3, "Kiran"));
        Check.eq("Q20 any employee earning > 140k?", e.stream().anyMatch(x -> x.salary() > 140_000), true);

        Check.section("Numbers and strings");
        List<Integer> nums = List.of(10, 15, 8, 49, 25, 98, 32, 15, 8);
        Check.eq("Q21 even numbers", nums.stream().filter(n -> n % 2 == 0).toList(), List.of(10, 8, 98, 32, 8));
        Check.eq("Q22 numbers starting with 1", nums.stream().map(String::valueOf).filter(s -> s.startsWith("1")).map(Integer::valueOf).toList(), List.of(10, 15, 15));
        Set<Integer> seen = new HashSet<>();
        Check.eq("Q23 duplicates", nums.stream().filter(n -> !seen.add(n)).collect(Collectors.toCollection(java.util.TreeSet::new)), new java.util.TreeSet<>(Set.of(8, 15)));
        Check.eq("Q24 first element / max / count", nums.stream().findFirst().get() + "/" + nums.stream().max(Integer::compare).get() + "/" + nums.stream().count(), "10/98/9");
        Check.eq("Q25 sort descending", nums.stream().sorted(Comparator.reverseOrder()).limit(3).toList(), List.of(98, 49, 32));
        String text = "Java articles are Awesome";
        Check.eq("Q26 first non-repeated character", text.chars().mapToObj(c -> Character.toLowerCase((char) c))
                .collect(groupingBy(Function.identity(), LinkedHashMap::new, counting())).entrySet().stream()
                .filter(en -> en.getValue() == 1).map(Map.Entry::getKey).findFirst().orElse('?'), 'j');
        Check.eq("Q27 first repeated character", text.chars().mapToObj(c -> Character.toLowerCase((char) c))
                .collect(groupingBy(Function.identity(), LinkedHashMap::new, counting())).entrySet().stream()
                .filter(en -> en.getValue() > 1).map(Map.Entry::getKey).findFirst().orElse('?'), 'a');
        Check.eq("Q28 reverse each word", Arrays.stream("hello stream world".split(" ")).map(w -> new StringBuilder(w).reverse()).collect(joining(" ")), "olleh maerts dlrow");
        Check.eq("Q29 sum of squares of odd numbers 1..10", IntStream.rangeClosed(1, 10).filter(n -> n % 2 == 1).map(n -> n * n).sum(), 165);
        Check.eq("Q30 merge two lists, distinct, sorted", Stream.concat(List.of(3, 1, 2).stream(), List.of(2, 5, 3).stream()).distinct().sorted().toList(), List.of(1, 2, 3, 5));
        Check.eq("Bonus: longest string", Stream.of("a", "abcd", "abc").max(Comparator.comparingInt(String::length)), Optional.of("abcd"));
        Check.eq("Bonus: group anagrams", Stream.of("eat", "tea", "tan", "ate", "nat").collect(groupingBy(w -> { char[] c = w.toCharArray(); Arrays.sort(c); return new String(c); }, TreeMap::new, toList())).toString(),
                "{aet=[eat, tea, ate], ant=[tan, nat]}");
        Check.summary();
    }
}
