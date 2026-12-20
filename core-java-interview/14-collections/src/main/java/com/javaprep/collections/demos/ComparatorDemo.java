package com.javaprep.collections.demos;

import java.math.BigDecimal;
import java.util.*;

/**
 * Comparable vs Comparator, chaining, nulls, consistency with equals.
 * Run: java ComparatorDemo.java
 */
public class ComparatorDemo {
    static void p(String label, Object value) { System.out.printf("%-34s %s%n", label, value); }

    static class Student implements Comparable<Student> {
        final String name; final int marks; final int age;
        Student(String name, int marks, int age) { this.name = name; this.marks = marks; this.age = age; }
        String getName() { return name; }
        int getMarks() { return marks; }
        int getAge() { return age; }
        @Override public int compareTo(Student o) { return Integer.compare(marks, o.marks); } // natural = marks asc
        @Override public String toString() { return name + "(" + marks + "," + age + ")"; }
    }

    public static void main(String[] args) {
        List<Student> list = new ArrayList<>(List.of(
                new Student("Ravi", 85, 21), new Student("Anu", 92, 20),
                new Student("Kiran", 85, 19), new Student("Bala", 70, 22)));

        System.out.println("===== Comparable (natural order) =====");
        Collections.sort(list);
        p("Collections.sort(list) by marks", list);

        System.out.println("\n===== Comparator =====");
        list.sort(Comparator.comparing(Student::getName));
        p("comparing(name)", list);
        list.sort(Comparator.comparingInt(Student::getMarks).reversed());
        p("comparingInt(marks).reversed()", list);
        list.sort(Comparator.comparingInt(Student::getMarks).reversed().thenComparing(Student::getName));
        p("marks desc, thenComparing(name)", list);
        list.sort(Comparator.comparingInt(Student::getMarks).thenComparingInt(Student::getAge));
        p("marks asc, thenComparingInt(age)", list);
        list.sort(Comparator.comparing(Student::getName, Comparator.comparing(String::length)));
        p("comparing(name, by length)", list);
        list.sort(Comparator.naturalOrder());
        p("naturalOrder()", list);
        list.sort(Comparator.reverseOrder());
        p("reverseOrder()", list);
        list.sort((a, b) -> b.age - a.age);   // fine for small ints; prefer Integer.compare
        p("lambda age desc", list);
        list.sort(new Comparator<Student>() {  // pre-Java 8 anonymous class
            @Override public int compare(Student a, Student b) { return a.name.compareTo(b.name); }
        });
        p("anonymous class by name", list);

        System.out.println("\n===== Null handling =====");
        List<String> withNulls = new ArrayList<>(Arrays.asList("b", null, "a", null, "c"));
        withNulls.sort(Comparator.nullsFirst(Comparator.naturalOrder()));
        p("nullsFirst(naturalOrder)", withNulls);
        withNulls.sort(Comparator.nullsLast(Comparator.reverseOrder()));
        p("nullsLast(reverseOrder)", withNulls);

        System.out.println("\n===== Strings =====");
        List<String> words = new ArrayList<>(List.of("banana", "Apple", "cherry", "apple"));
        Collections.sort(words);
        p("natural (uppercase first)", words);
        words.sort(String.CASE_INSENSITIVE_ORDER);
        p("CASE_INSENSITIVE_ORDER", words);
        words.sort(Comparator.comparing(String::length).thenComparing(Comparator.reverseOrder()));
        p("length, then reverse alpha", words);

        System.out.println("\n===== Overflow bug: a - b =====");
        Comparator<Integer> buggy = (a, b) -> a - b;
        p("buggy(MIN_VALUE, 1) (should be <0)", buggy.compare(Integer.MIN_VALUE, 1));
        p("Integer.compare(MIN_VALUE, 1)", Integer.compare(Integer.MIN_VALUE, 1));

        System.out.println("\n===== Consistency with equals =====");
        BigDecimal x = new BigDecimal("1.0"), y = new BigDecimal("1.00");
        p("x.equals(y) / compareTo", x.equals(y) + " / " + x.compareTo(y));
        p("HashSet size", new HashSet<>(List.of(x, y)).size());
        p("TreeSet size", new TreeSet<>(List.of(x, y)).size());

        System.out.println("\n===== Map.Entry comparators =====");
        Map<String, Integer> scores = Map.of("a", 3, "b", 1, "c", 2);
        List<Map.Entry<String, Integer>> es = new ArrayList<>(scores.entrySet());
        es.sort(Map.Entry.comparingByValue());
        p("comparingByValue()", es);
        es.sort(Map.Entry.comparingByKey(Comparator.reverseOrder()));
        p("comparingByKey(reverse)", es);
    }
}
