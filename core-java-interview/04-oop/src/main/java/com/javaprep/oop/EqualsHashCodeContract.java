package com.javaprep.oop;

import com.javaprep.common.Check;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * A reusable checker for the equals/hashCode contract, plus the tricky cases interviewers like:
 * constant hashCode, compareTo inconsistent with equals, BigDecimal, composition instead of inheritance.
 */
public final class EqualsHashCodeContract {
    private EqualsHashCodeContract() { }

    /** Returns a list of violated rules for the three given objects (x equal to y equal to z expected). */
    public static Set<String> violations(Object x, Object y, Object z) {
        Set<String> v = new TreeSet<>();
        if (!x.equals(x)) v.add("reflexive");
        if (x.equals(y) != y.equals(x)) v.add("symmetric");
        if (x.equals(y) && y.equals(z) && !x.equals(z)) v.add("transitive");
        if (x.equals(null)) v.add("non-null");
        if (x.equals(y) && x.hashCode() != y.hashCode()) v.add("hashCode");
        for (int i = 0; i < 5; i++) if (x.equals(y) != x.equals(y)) v.add("consistent");
        return v;
    }

    /** Correct value class via composition: a ColorPoint HAS a Point instead of extending it. */
    public record Point(int x, int y) { }
    public record ColorPoint(Point point, String color) {
        public Point asPoint() { return point; }
    }

    /** Correct but terrible: constant hash puts every key in one bucket. */
    static final class ConstantHash {
        final int id;
        ConstantHash(int id) { this.id = id; }
        @Override public boolean equals(Object o) { return o instanceof ConstantHash c && c.id == id; }
        @Override public int hashCode() { return 42; }
    }

    /** compareTo inconsistent with equals: case-insensitive order, case-sensitive equals. */
    record Tag(String name) implements Comparable<Tag> {
        @Override public int compareTo(Tag o) { return name.compareToIgnoreCase(o.name); }
    }

    /** Broken transitivity: equality "within 1". */
    static final class Fuzzy {
        final int v;
        Fuzzy(int v) { this.v = v; }
        @Override public boolean equals(Object o) { return o instanceof Fuzzy f && Math.abs(f.v - v) <= 1; }
        @Override public int hashCode() { return 0; }
    }

    public static void main(String[] args) {
        Check.section("Contract checker");
        Check.eq("record Point", violations(new Point(1, 2), new Point(1, 2), new Point(1, 2)), Set.of());
        Check.eq("Fuzzy(1), Fuzzy(2), Fuzzy(3)", violations(new Fuzzy(1), new Fuzzy(2), new Fuzzy(3)), Set.of("transitive"));
        Object idA = new Object(), idB = new Object();
        Check.eq("plain Objects (identity equality) never violate", violations(idA, idB, idA), Set.of());

        Check.section("Composition keeps the contract (no ColorPoint extends Point)");
        ColorPoint red = new ColorPoint(new Point(1, 2), "red");
        Check.eq("red.asPoint().equals(new Point(1,2))", red.asPoint().equals(new Point(1, 2)), true);
        Check.eq("red.equals(new Point(1,2)) — different types, symmetric false", red.equals(new Point(1, 2)) == new Point(1, 2).equals(red), true);

        Check.section("Constant hashCode: correct but slow");
        Map<ConstantHash, Integer> m = new HashMap<>();
        for (int i = 0; i < 1000; i++) m.put(new ConstantHash(i), i);
        Check.eq("all 1000 entries retrievable", m.get(new ConstantHash(777)), 777);
        long t0 = System.nanoTime();
        for (int i = 0; i < 1000; i++) m.get(new ConstantHash(i));
        long slow = System.nanoTime() - t0;
        Map<Integer, Integer> fast = new HashMap<>();
        for (int i = 0; i < 1000; i++) fast.put(i, i);
        t0 = System.nanoTime();
        for (int i = 0; i < 1000; i++) fast.get(i);
        long quick = System.nanoTime() - t0;
        Check.show("lookup time 1000 gets: constant hash vs Integer keys (ns)", slow + " vs " + quick);

        Check.section("compareTo inconsistent with equals");
        Set<Tag> hash = new HashSet<>(Set.of(new Tag("Java"), new Tag("JAVA")));
        Set<Tag> tree = new TreeSet<>(hash);
        Check.eq("HashSet (uses equals) size", hash.size(), 2);
        Check.eq("TreeSet (uses compareTo) size", tree.size(), 1);
        Set<java.math.BigDecimal> bdHash = new HashSet<>(Set.of(new java.math.BigDecimal("2.0"), new java.math.BigDecimal("2.00")));
        Check.eq("BigDecimal 2.0 vs 2.00 in HashSet", bdHash.size(), 2);
        Check.eq("...in TreeSet", new TreeSet<>(bdHash).size(), 1);
        Check.eq("Objects.equals(null, null)", Objects.equals(null, null), true);
        Check.summary();
    }
}
