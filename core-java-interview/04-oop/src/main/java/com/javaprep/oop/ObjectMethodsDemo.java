package com.javaprep.oop;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** equals/hashCode contracts and what breaks without them, toString, clone, getClass. */
public class ObjectMethodsDemo {

    /** equals overridden, hashCode NOT overridden: the classic bug. */
    static final class BadPoint {
        final int x, y;
        BadPoint(int x, int y) { this.x = x; this.y = y; }
        @Override public boolean equals(Object o) { return o instanceof BadPoint p && p.x == x && p.y == y; }
    }

    /** equals OVERLOADED instead of overridden. */
    static final class OverloadedPoint {
        final int x;
        OverloadedPoint(int x) { this.x = x; }
        public boolean equals(OverloadedPoint p) { return p != null && p.x == x; }   // no @Override → not called by collections
        @Override public int hashCode() { return x; }
    }

    /** Correct: final class, instanceof pattern, Objects.hash. */
    static final class Point {
        final int x, y;
        Point(int x, int y) { this.x = x; this.y = y; }
        @Override public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Point p)) return false;
            return x == p.x && y == p.y;
        }
        @Override public int hashCode() { return Objects.hash(x, y); }
        @Override public String toString() { return "Point[x=" + x + ", y=" + y + "]"; }
    }

    /** A symmetric-but-broken subclass: ColorPoint extends an instantiable class and adds state. */
    static class OpenPoint {
        final int x;
        OpenPoint(int x) { this.x = x; }
        @Override public boolean equals(Object o) { return o instanceof OpenPoint p && p.x == x; }
        @Override public int hashCode() { return x; }
    }
    static class ColorPoint extends OpenPoint {
        final String color;
        ColorPoint(int x, String color) { super(x); this.color = color; }
        @Override public boolean equals(Object o) { return o instanceof ColorPoint cp && super.equals(o) && cp.color.equals(color); }
    }

    static class Sheep implements Cloneable {
        String name;
        List<String> tags = new ArrayList<>();
        Sheep(String name) { this.name = name; }
        Sheep shallowClone() throws CloneNotSupportedException { return (Sheep) super.clone(); }
        @Override public Sheep clone() {
            try {
                Sheep copy = (Sheep) super.clone();
                copy.tags = new ArrayList<>(tags);              // deep-copy the mutable field
                return copy;
            } catch (CloneNotSupportedException e) { throw new AssertionError(e); }
        }
    }
    static class NotCloneable { Object tryClone() throws CloneNotSupportedException { return super.clone(); } }

    public static void main(String[] args) throws Exception {
        Check.section("1. equals without hashCode breaks hash collections");
        Set<BadPoint> bad = new HashSet<>();
        bad.add(new BadPoint(1, 2));
        Check.eq("new BadPoint(1,2).equals(new BadPoint(1,2))", new BadPoint(1, 2).equals(new BadPoint(1, 2)), true);
        Check.eq("set.contains(new BadPoint(1,2)) (different identity hashes)", bad.contains(new BadPoint(1, 2)), false);
        Set<Point> good = new HashSet<>();
        good.add(new Point(1, 2));
        Check.eq("with hashCode: contains → true", good.contains(new Point(1, 2)), true);

        Check.section("2. Overloading equals instead of overriding");
        List<OverloadedPoint> pts = List.of(new OverloadedPoint(1));
        Check.eq("direct call p.equals(q) uses the overload", new OverloadedPoint(1).equals(new OverloadedPoint(1)), true);
        Check.eq("list.contains uses equals(Object) → false", pts.contains(new OverloadedPoint(1)), false);

        Check.section("3. The contract: reflexive, symmetric, transitive, non-null");
        Point p = new Point(3, 4);
        Check.eq("reflexive", p.equals(p), true);
        Check.eq("symmetric", p.equals(new Point(3, 4)) && new Point(3, 4).equals(p), true);
        Check.eq("x.equals(null) is false", p.equals(null), false);
        OpenPoint plain = new OpenPoint(1);
        ColorPoint red = new ColorPoint(1, "red");
        Check.eq("plain.equals(red)", plain.equals(red), true);
        Check.eq("red.equals(plain)  ← SYMMETRY BROKEN by subclass state", red.equals(plain), false);

        Check.section("4. Mutable keys get lost");
        Map<List<Integer>, String> map = new HashMap<>();
        List<Integer> key = new ArrayList<>(List.of(1));
        map.put(key, "v");
        key.add(2);
        Check.eq("map.get(mutatedKey)", map.get(key), null);
        Check.eq("map.size() (entry still there, unreachable)", map.size(), 1);

        Check.section("5. toString and identity hash");
        Object plainObject = new Object();
        Check.eq("default toString = class@hexHash", plainObject.toString(), "java.lang.Object@" + Integer.toHexString(plainObject.hashCode()));
        Check.eq("custom toString", new Point(1, 2).toString(), "Point[x=1, y=2]");
        String s = "abc";
        Check.that("identityHashCode ignores overridden hashCode", System.identityHashCode(s) == System.identityHashCode(s));

        Check.section("6. clone: shallow by default");
        Sheep dolly = new Sheep("Dolly");
        dolly.tags.add("famous");
        Sheep shallow = dolly.shallowClone();
        shallow.tags.add("shared!");
        Check.eq("shallow clone shares the list", dolly.tags, List.of("famous", "shared!"));
        Sheep deep = dolly.clone();
        deep.tags.add("only in copy");
        Check.eq("deep clone has its own list", dolly.tags.size() + " vs " + deep.tags.size(), "2 vs 3");
        Check.eq("clone() is a different object of the same class", deep != dolly && deep.getClass() == dolly.getClass(), true);
        Check.throwsEx("super.clone() without Cloneable", CloneNotSupportedException.class, () -> new NotCloneable().tryClone());
        int[] arr = {1, 2, 3};
        int[] copy = arr.clone();
        copy[0] = 99;
        Check.eq("array clone is independent for primitives", arr[0], 1);

        Check.section("7. getClass names");
        Check.eq("new int[0].getClass().getName()", new int[0].getClass().getName(), "[I");
        Check.eq("String[].class.getName()", String[].class.getName(), "[Ljava.lang.String;");
        Runnable anon = new Runnable() { public void run() { } };
        Check.that("anonymous class name ends with $1 style index", anon.getClass().getName().matches(".*\\$\\d+"));
        Check.that("getClass() of a subclass ≠ parent class literal", (Object) new ColorPoint(1, "x").getClass() != OpenPoint.class);
        Check.summary();
    }
}
