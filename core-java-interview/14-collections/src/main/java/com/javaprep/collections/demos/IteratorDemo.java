package com.javaprep.collections.demos;

import java.util.*;
import java.util.concurrent.*;

/**
 * Iterator, ListIterator, fail-fast vs fail-safe, Spliterator, custom Iterable.
 * Run: java IteratorDemo.java
 */
public class IteratorDemo {
    static void p(String label, Object value) { System.out.printf("%-40s %s%n", label, value); }

    /** A custom Iterable so it works in a for-each loop. */
    static class Range implements Iterable<Integer> {
        private final int from, to;
        Range(int from, int to) { this.from = from; this.to = to; }
        @Override public Iterator<Integer> iterator() {
            return new Iterator<>() {
                int cur = from;
                public boolean hasNext() { return cur < to; }
                public Integer next() {
                    if (!hasNext()) throw new NoSuchElementException();
                    return cur++;
                }
            };
        }
    }

    public static void main(String[] args) {
        System.out.println("===== Iterator =====");
        List<Integer> nums = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6));
        Iterator<Integer> it = nums.iterator();
        while (it.hasNext()) if (it.next() % 2 == 0) it.remove();
        p("remove evens via iterator.remove()", nums);
        try {
            Iterator<Integer> bad = nums.iterator();
            bad.remove();
        } catch (IllegalStateException e) { p("remove() before next()", "IllegalStateException"); }
        Iterator<Integer> rest = nums.iterator();
        rest.next();
        StringBuilder sb = new StringBuilder();
        rest.forEachRemaining(sb::append);
        p("forEachRemaining after 1 next()", sb);

        System.out.println("\n===== ListIterator =====");
        List<String> l = new ArrayList<>(List.of("a", "b", "c"));
        ListIterator<String> li = l.listIterator();
        while (li.hasNext()) {
            int idx = li.nextIndex();
            String s = li.next();
            if (s.equals("b")) { li.set("B"); li.add("b2"); }
            System.out.print("[" + idx + "]" + s + " ");
        }
        System.out.println();
        p("after set(B) & add(b2)", l);
        sb.setLength(0);
        while (li.hasPrevious()) sb.append(li.previousIndex()).append(':').append(li.previous()).append(' ');
        p("backwards", sb);

        System.out.println("\n===== Fail-fast =====");
        List<Integer> ff = new ArrayList<>(List.of(1, 2, 3, 4));
        try {
            for (Integer n : ff) if (n == 1) ff.add(99);
        } catch (ConcurrentModificationException e) { p("ArrayList add during for-each", "ConcurrentModificationException"); }
        Map<String, Integer> fm = new HashMap<>(Map.of("a", 1, "b", 2));
        try {
            for (String k : fm.keySet()) fm.put(k + "x", 0);
        } catch (ConcurrentModificationException e) { p("HashMap put during keySet loop", "ConcurrentModificationException"); }

        List<Integer> edge = new ArrayList<>(List.of(1, 2, 3));
        for (Integer n : edge) if (n == 2) edge.remove(n);   // second-to-last: no exception!
        p("edge case remove 2nd-to-last", edge + "  (no CME, loop just ends)");

        System.out.println("\n===== Fail-safe =====");
        List<Integer> cow = new CopyOnWriteArrayList<>(List.of(1, 2, 3));
        for (Integer n : cow) if (n == 1) cow.add(99);        // iterates snapshot
        p("CopyOnWriteArrayList add in loop", cow);
        Map<String, Integer> chm = new ConcurrentHashMap<>(Map.of("a", 1, "b", 2));
        for (String k : chm.keySet()) if (k.length() == 1) chm.put(k + "x", 0);   // weakly consistent
        p("ConcurrentHashMap put in loop", chm.size() + " entries, no exception");

        System.out.println("\n===== Safe removal options =====");
        List<Integer> r1 = new ArrayList<>(List.of(1, 2, 3, 4, 5));
        r1.removeIf(n -> n > 3);
        p("removeIf(n > 3)", r1);
        List<Integer> r2 = new ArrayList<>(List.of(1, 2, 3, 4, 5));
        for (int i = r2.size() - 1; i >= 0; i--) if (r2.get(i) % 2 == 1) r2.remove(i);
        p("backward index loop remove odds", r2);

        System.out.println("\n===== Spliterator =====");
        List<Integer> big = new ArrayList<>();
        for (int i = 0; i < 10; i++) big.add(i);
        Spliterator<Integer> s1 = big.spliterator();
        Spliterator<Integer> s2 = s1.trySplit();
        p("trySplit sizes", "s2=" + s2.estimateSize() + " s1=" + s1.estimateSize());
        p("SIZED | ORDERED?", s1.hasCharacteristics(Spliterator.SIZED) + " | " + s1.hasCharacteristics(Spliterator.ORDERED));
        sb.setLength(0);
        s2.tryAdvance(sb::append);
        p("s2.tryAdvance -> first element", sb);

        System.out.println("\n===== Custom Iterable =====");
        sb.setLength(0);
        for (int i : new Range(1, 6)) sb.append(i).append(' ');
        p("for (int i : new Range(1,6))", sb);

        System.out.println("\n===== Enumeration (legacy) =====");
        Enumeration<String> en = Collections.enumeration(List.of("x", "y"));
        Iterator<String> asIt = en.asIterator();
        sb.setLength(0);
        asIt.forEachRemaining(sb::append);
        p("enumeration().asIterator()", sb);
    }
}
