package com.javaprep.languagebasics;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.ConcurrentModificationException;
import java.util.Iterator;
import java.util.List;

/** Loops, labels and all four generations of switch. */
public class SwitchDemo {

    enum Day { MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY }

    sealed interface Shape permits Circle, Square, Rect { }
    record Circle(double r) implements Shape { }
    record Square(double side) implements Shape { }
    record Rect(double w, double h) implements Shape { }
    record Point(int x, int y) { }

    static String classic(int x) {
        StringBuilder sb = new StringBuilder();
        switch (x) {
            case 1: sb.append("1");
            case 2: sb.append("2");                      // fall-through
            case 3: sb.append("3");
            default: sb.append("d");
        }
        return sb.toString();
    }

    static String stringSwitch(String s) {
        switch (s) {                                      // compiled to hashCode() switch + equals()
            case "Aa": return "Aa";                       // "Aa" and "BB" share hashCode 2112
            case "BB": return "BB";
            default: return "other";
        }
    }

    static int letters(Day d) {
        return switch (d) {                               // exhaustive: no default needed
            case MONDAY, FRIDAY, SUNDAY -> 6;
            case TUESDAY -> 7;
            case THURSDAY, SATURDAY -> 8;
            case WEDNESDAY -> {
                int len = d.name().length();
                yield len;                                // yield returns the value of the block
            }
        };
    }

    static String oldStyleYield(int code) {
        return switch (code) {
            case 1: yield "one";
            case 2: yield "two";
            default: yield "many";
        };
    }

    static String describe(Object o) {
        return switch (o) {
            case null -> "null!";
            case Integer i when i > 100 -> "big int " + i;
            case Integer i -> "int " + i;
            case String s -> "string of length " + s.length();
            case int[] arr -> "int array of " + arr.length;
            case Point(int x, int y) when x == y -> "diagonal point " + x;
            case Point(int x, int y) -> "point " + x + "," + y;
            default -> "other " + o.getClass().getSimpleName();
        };
    }

    static double area(Shape s) {
        return switch (s) {                               // exhaustive over the sealed hierarchy
            case Circle c -> Math.PI * c.r() * c.r();
            case Square sq -> sq.side() * sq.side();
            case Rect(double w, double h) -> w * h;
        };
    }

    /*
     * On JDK 22+ (JEP 456) this is written with the unnamed pattern _ :
     *     case Point(int x, _) when x > 0 -> "positive x";
     *     case Circle _, Square _        -> "round or square";
     * This project targets Java 21, where _ is still a preview feature, so we use named bindings.
     */
    static String unnamed(Object o) {
        return switch (o) {
            case Point(int x, var ignored) when x > 0 -> "positive x";
            case Circle c -> "round or square";
            case Square sq -> "round or square";
            default -> "something else";
        };
    }

    public static void main(String[] args) {
        Check.section("1. Labels: break and continue on outer loops");
        StringBuilder trace = new StringBuilder();
        outer:
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (j == 1) continue outer;
                if (i == 2) break outer;
                trace.append(i).append(j).append(' ');
            }
        }
        Check.eq("labelled loops trace", trace.toString().trim(), "00 10");
        int result = 0;
        block:
        {
            result = 1;
            if (result == 1) break block;               // a label on a plain block
            result = 2;
        }
        Check.eq("break out of a labelled block", result, 1);

        Check.section("2. Enhanced for = iterator → fail-fast");
        List<Integer> nums = new ArrayList<>(List.of(1, 2, 3, 4));
        Check.throwsEx("remove inside for-each", ConcurrentModificationException.class, () -> {
            for (Integer n : nums) if (n == 2) nums.remove(n);
            return null;
        });
        List<Integer> nums2 = new ArrayList<>(List.of(1, 2, 3, 4));
        for (Iterator<Integer> it = nums2.iterator(); it.hasNext(); ) if (it.next() % 2 == 0) it.remove();
        Check.eq("iterator.remove() is safe", nums2, List.of(1, 3));
        List<Integer> nums3 = new ArrayList<>(List.of(1, 2, 3, 4));
        nums3.removeIf(n -> n % 2 == 0);
        Check.eq("removeIf", nums3, List.of(1, 3));

        Check.section("3. Classic switch");
        Check.eq("fall-through from case 2", classic(2), "23d");
        Check.eq("no match → default only", classic(9), "d");
        Check.eq("string switch with colliding hash codes", stringSwitch("Aa") + stringSwitch("BB"), "AaBB");
        Check.throwsEx("classic switch on null String", NullPointerException.class, () -> stringSwitch(null));

        Check.section("4. Switch expressions (JDK 14)");
        Check.eq("letters(MONDAY)", letters(Day.MONDAY), 6);
        Check.eq("letters(WEDNESDAY) via yield", letters(Day.WEDNESDAY), 9);
        Check.eq("colon-style yield", oldStyleYield(2), "two");

        Check.section("5. Pattern matching switch (JDK 21)");
        Check.eq("describe(null)", describe(null), "null!");
        Check.eq("describe(500)", describe(500), "big int 500");
        Check.eq("describe(5)", describe(5), "int 5");
        Check.eq("describe(\"hey\")", describe("hey"), "string of length 3");
        Check.eq("describe(new int[4])", describe(new int[4]), "int array of 4");
        Check.eq("describe(Point(3,3))", describe(new Point(3, 3)), "diagonal point 3");
        Check.eq("describe(Point(1,2))", describe(new Point(1, 2)), "point 1,2");
        Check.eq("describe(2.5)", describe(2.5), "other Double");
        Check.eq("area(Square(3)) over a sealed interface", area(new Square(3)), 9.0);
        Check.eq("area(Rect(2,5)) with a record pattern", area(new Rect(2, 5)), 10.0);
        Check.eq("record pattern Point(5, var ignored)", unnamed(new Point(5, -1)), "positive x");
        Check.eq("case Circle / case Square", unnamed(new Circle(1)), "round or square");
        Check.summary();
    }
}
