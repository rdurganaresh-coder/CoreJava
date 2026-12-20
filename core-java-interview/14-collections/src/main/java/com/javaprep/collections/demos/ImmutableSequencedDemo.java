package com.javaprep.collections.demos;

import java.util.*;
import java.util.stream.*;

/**
 * Immutable collections (Java 9+) vs unmodifiable views, and Sequenced Collections (Java 21).
 * Run: java ImmutableSequencedDemo.java
 */
public class ImmutableSequencedDemo {
    static void p(String label, Object value) { System.out.printf("%-38s %s%n", label, value); }

    static void tryIt(String label, Runnable r) {
        try { r.run(); p(label, "ok"); }
        catch (Exception e) { p(label, e.getClass().getSimpleName()); }
    }

    public static void main(String[] args) {
        System.out.println("===== Factory methods =====");
        List<Integer> l = List.of(1, 2, 3);
        Set<String> s = Set.of("a", "b", "c");
        Map<String, Integer> m = Map.of("x", 1, "y", 2);
        Map<String, Integer> me = Map.ofEntries(Map.entry("p", 1), Map.entry("q", 2));
        p("List.of", l);
        p("Set.of (order randomized per run)", s);
        p("Map.of / ofEntries", m + " / " + me);
        tryIt("List.of(...).add(4)", () -> l.add(4));
        tryIt("List.of(...).set(0, 9)", () -> l.set(0, 9));
        tryIt("List.of(1, null)", () -> List.of(1, null));
        tryIt("Set.of(\"a\", \"a\") duplicates", () -> Set.of("a", "a"));
        tryIt("Map.of(\"k\",1,\"k\",2) dup keys", () -> Map.of("k", 1, "k", 2));
        tryIt("List.of(...).contains(null)", () -> l.contains(null));

        System.out.println("\n===== copyOf vs unmodifiable view =====");
        List<String> src = new ArrayList<>(List.of("a"));
        List<String> view = Collections.unmodifiableList(src);
        List<String> copy = List.copyOf(src);
        src.add("b");
        p("unmodifiableList view", view + "  <- sees change");
        p("List.copyOf", copy + "  <- truly immutable");
        p("List.copyOf(immutable) same instance?", List.copyOf(l) == l);

        System.out.println("\n===== Stream collectors =====");
        List<Integer> evens = IntStream.rangeClosed(1, 10).filter(i -> i % 2 == 0).boxed().toList();
        p("stream.toList() (Java 16)", evens);
        tryIt("stream.toList().add", () -> evens.add(1));
        List<Integer> mutable = Stream.of(1, 2).collect(Collectors.toList());
        mutable.add(3);
        p("Collectors.toList() (mutable)", mutable);
        Set<Integer> us = Stream.of(1, 2, 2).collect(Collectors.toUnmodifiableSet());
        p("toUnmodifiableSet()", us);

        System.out.println("\n===== Shallow immutability =====");
        List<StringBuilder> sbs = List.of(new StringBuilder("hi"));
        sbs.get(0).append("!!");
        p("List.of(StringBuilder) mutated inside", sbs);

        System.out.println("\n===== SequencedCollection (Java 21) =====");
        List<Integer> al = new ArrayList<>(List.of(2, 3));
        al.addFirst(1); al.addLast(4);
        p("ArrayList addFirst/addLast", al);
        p("getFirst / getLast", al.getFirst() + " / " + al.getLast());
        p("reversed() view", al.reversed());
        al.reversed().addFirst(5);   // adding to front of reversed = end of original
        p("reversed().addFirst(5) -> original", al);
        p("removeFirst / removeLast", al.removeFirst() + " / " + al.removeLast() + " -> " + al);

        Deque<String> dq = new ArrayDeque<>(List.of("a", "b", "c"));
        p("Deque.reversed()", dq.reversed());

        TreeSet<Integer> ts = new TreeSet<>(List.of(3, 1, 2));
        p("TreeSet getFirst/getLast", ts.getFirst() + " / " + ts.getLast());
        tryIt("TreeSet.addFirst (not allowed)", () -> ts.addFirst(0));

        System.out.println("\n===== SequencedMap (Java 21) =====");
        LinkedHashMap<String, Integer> lhm = new LinkedHashMap<>();
        lhm.put("b", 2); lhm.put("c", 3);
        lhm.putFirst("a", 1);
        p("putFirst(a)", lhm);
        p("firstEntry / lastEntry", lhm.firstEntry() + " / " + lhm.lastEntry());
        p("sequencedKeySet().reversed()", lhm.sequencedKeySet().reversed());
        p("pollLastEntry()", lhm.pollLastEntry() + " -> " + lhm);
        TreeMap<Integer, String> tm = new TreeMap<>(Map.of(1, "one", 2, "two"));
        p("TreeMap.reversed()", tm.reversed());
    }
}
