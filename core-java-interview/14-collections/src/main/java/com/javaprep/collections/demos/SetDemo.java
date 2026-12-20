package com.javaprep.collections.demos;

import java.util.*;

/**
 * HashSet, LinkedHashSet, TreeSet (NavigableSet API), EnumSet.
 * Run: java SetDemo.java
 */
public class SetDemo {
    static void p(String label, Object value) { System.out.printf("%-36s %s%n", label, value); }

    enum Day { MON, TUE, WED, THU, FRI, SAT, SUN }

    record Point(int x, int y) {}                // equals/hashCode generated

    static class BadPoint {                      // no equals/hashCode!
        int x, y;
        BadPoint(int x, int y) { this.x = x; this.y = y; }
    }

    public static void main(String[] args) {
        System.out.println("===== HashSet =====");
        Set<String> hs = new HashSet<>();
        p("add(Apple)", hs.add("Apple"));
        p("add(Apple) again", hs.add("Apple") + "  (duplicate rejected)");
        hs.add("Banana"); hs.add("Cherry"); hs.add(null);
        p("set (no order guaranteed)", hs);
        p("contains(Banana)", hs.contains("Banana"));
        p("remove(null)", hs.remove(null));
        p("size()", hs.size());

        System.out.println("\n===== Set algebra =====");
        Set<Integer> a = new HashSet<>(Set.of(1, 2, 3, 4));
        Set<Integer> b = Set.of(3, 4, 5);
        Set<Integer> union = new HashSet<>(a);  union.addAll(b);
        Set<Integer> inter = new HashSet<>(a);  inter.retainAll(b);
        Set<Integer> diff  = new HashSet<>(a);  diff.removeAll(b);
        p("A=" + a + " B=" + b, "");
        p("union (addAll)", union);
        p("intersection (retainAll)", inter);
        p("difference (removeAll)", diff);
        p("subset containsAll([1,2])", a.containsAll(Set.of(1, 2)));

        System.out.println("\n===== equals/hashCode matter =====");
        Set<Point> good = new HashSet<>(List.of(new Point(1, 2), new Point(1, 2)));
        Set<BadPoint> bad = new HashSet<>(List.of(new BadPoint(1, 2), new BadPoint(1, 2)));
        p("record Point size", good.size());
        p("BadPoint (no equals) size", bad.size());

        System.out.println("\n===== LinkedHashSet =====");
        LinkedHashSet<String> lhs = new LinkedHashSet<>(List.of("B", "A", "C", "A", "B"));
        p("insertion order, dups removed", lhs);
        lhs.add("B");
        p("re-add B (position unchanged)", lhs);
        lhs.addFirst("C");                     // Java 21: moves C to front
        p("addFirst(C) moves it", lhs);
        p("getFirst / getLast", lhs.getFirst() + " / " + lhs.getLast());
        p("reversed()", lhs.reversed());
        List<Integer> withDups = List.of(5, 1, 5, 2, 1, 9);
        p("dedupe keeping order", new ArrayList<>(new LinkedHashSet<>(withDups)));

        System.out.println("\n===== TreeSet (sorted) =====");
        TreeSet<Integer> ts = new TreeSet<>(List.of(50, 10, 40, 20, 30));
        p("sorted", ts);
        p("first() / last()", ts.first() + " / " + ts.last());
        p("lower(30)  (<)", ts.lower(30));
        p("floor(30)  (<=)", ts.floor(30));
        p("ceiling(35)(>=)", ts.ceiling(35));
        p("higher(30) (>)", ts.higher(30));
        p("floor(5) (none)", ts.floor(5));
        p("headSet(30)", ts.headSet(30));
        p("headSet(30, true)", ts.headSet(30, true));
        p("tailSet(30)", ts.tailSet(30));
        p("tailSet(30, false)", ts.tailSet(30, false));
        p("subSet(20, 40)", ts.subSet(20, 40));
        p("subSet(20,true,40,true)", ts.subSet(20, true, 40, true));
        p("descendingSet()", ts.descendingSet());
        p("pollFirst()", ts.pollFirst() + " -> " + ts);
        p("pollLast()", ts.pollLast() + " -> " + ts);
        p("comparator() (natural)", ts.comparator());
        try { ts.add(null); } catch (NullPointerException e) { p("add(null)", "NullPointerException"); }

        System.out.println("\n===== TreeSet with Comparator =====");
        TreeSet<String> byLen = new TreeSet<>(Comparator.comparing(String::length));
        byLen.addAll(List.of("aa", "b", "cc", "ddd"));
        p("by length only (cc LOST!)", byLen);
        TreeSet<String> fixed = new TreeSet<>(Comparator.comparing(String::length).thenComparing(Comparator.naturalOrder()));
        fixed.addAll(List.of("aa", "b", "cc", "ddd"));
        p("length then alpha", fixed);
        TreeSet<String> ci = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        ci.addAll(List.of("java", "Java", "JAVA", "kotlin"));
        p("CASE_INSENSITIVE_ORDER", ci);

        System.out.println("\n===== EnumSet =====");
        EnumSet<Day> weekend = EnumSet.of(Day.SAT, Day.SUN);
        p("of(SAT, SUN)", weekend);
        p("complementOf(weekend)", EnumSet.complementOf(weekend));
        p("range(MON, WED)", EnumSet.range(Day.MON, Day.WED));
        p("allOf", EnumSet.allOf(Day.class));
        p("noneOf", EnumSet.noneOf(Day.class));
    }
}
