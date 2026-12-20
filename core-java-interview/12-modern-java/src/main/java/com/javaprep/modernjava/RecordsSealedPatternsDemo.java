package com.javaprep.modernjava;

import com.javaprep.common.Check;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Objects;

/** Records (compact constructors, shallow immutability, arrays), sealed hierarchies, instanceof/switch/record patterns. */
public class RecordsSealedPatternsDemo {

    public record Money(BigDecimal amount, Currency currency) implements Comparable<Money> {
        public Money {
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(currency, "currency");
            amount = amount.setScale(2, RoundingMode.HALF_EVEN);
        }
        public Money(String amount, String code) { this(new BigDecimal(amount), Currency.getInstance(code)); }
        public Money plus(Money o) { check(o); return new Money(amount.add(o.amount), currency); }
        @Override public int compareTo(Money o) { check(o); return amount.compareTo(o.amount); }
        private void check(Money o) { if (!currency.equals(o.currency)) throw new IllegalArgumentException("currency mismatch"); }
    }

    record Team(String name, List<String> members) { }                        // shallow: list is mutable
    record SafeTeam(String name, List<String> members) {
        SafeTeam { members = List.copyOf(members); }
    }
    record Samples(int[] values) { }                                           // equals compares array REFERENCES
    record FixedSamples(int[] values) {
        @Override public boolean equals(Object o) { return o instanceof FixedSamples f && Arrays.equals(values, f.values); }
        @Override public int hashCode() { return Arrays.hashCode(values); }
        @Override public String toString() { return "FixedSamples" + Arrays.toString(values); }
    }

    sealed interface Shape permits Circle, Rectangle, Triangle { }
    record Circle(double radius) implements Shape { }
    record Rectangle(double width, double height) implements Shape { }
    record Triangle(double base, double height) implements Shape { }

    record Point(int x, int y) { }
    record Line(Point from, Point to) { }
    enum Color { RED, GREEN }
    record ColoredPoint(Point p, Color c) { }

    static double area(Shape s) {
        return switch (s) {
            case Circle c -> Math.PI * c.radius() * c.radius();
            case Rectangle(double w, double h) -> w * h;
            case Triangle(var b, var h) -> 0.5 * b * h;
        };
    }

    static String classify(Object o) {
        return switch (o) {
            case null -> "null";
            case Line(Point(var x1, var y1), Point(var x2, var y2)) when x1 == x2 -> "vertical line at x=" + x1;
            case Line(Point(var x1, var y1), Point(var x2, var y2)) when y1 == y2 -> "horizontal line at y=" + y1;
            case Line l -> "sloped line";
            case ColoredPoint(Point(var x, var y), Color c) when c == Color.RED -> "red point " + x + "," + y;
            case ColoredPoint cp -> "other colored point";
            case String s when s.isBlank() -> "blank string";
            case String s -> "string " + s;
            case Integer i when i < 0 -> "negative";
            case Integer i -> "int";
            default -> "unknown " + o.getClass().getSimpleName();
        };
    }

    public static void main(String[] args) {
        Check.section("1. Records: generated members");
        Money m = new Money("10.5", "INR");
        Check.eq("compact constructor normalised the scale", m.amount().toPlainString(), "10.50");
        Check.eq("toString", m.toString(), "Money[amount=10.50, currency=INR]");
        Check.eq("equals by value (after normalisation)", m.equals(new Money("10.500", "INR")), true);
        Check.eq("hashCode consistent with equals", m.hashCode() == new Money("10.50", "INR").hashCode(), true);
        Check.eq("plus returns a new record", m.plus(new Money("1", "INR")).amount().toPlainString(), "11.50");
        Check.throwsEx("validation in compact constructor", NullPointerException.class, () -> new Money(null, Currency.getInstance("INR")));
        Check.throwsEx("currency mismatch", IllegalArgumentException.class, () -> m.plus(new Money("1", "USD")));
        Check.eq("records are final and extend Record", java.lang.reflect.Modifier.isFinal(Money.class.getModifiers()) + " " + Money.class.getSuperclass().getSimpleName(), "true Record");
        Check.eq("accessor names have no get prefix", Arrays.stream(Money.class.getRecordComponents()).map(c -> c.getAccessor().getName()).toList(), List.of("amount", "currency"));

        Check.section("2. Shallow immutability and arrays");
        List<String> members = new ArrayList<>(List.of("a"));
        Team t = new Team("x", members);
        members.add("b");
        Check.eq("plain record: caller's list change leaks in", t.members(), List.of("a", "b"));
        SafeTeam st = new SafeTeam("x", members);
        members.add("c");
        Check.eq("defensive copy in compact constructor", st.members(), List.of("a", "b"));
        Check.eq("record with array: equals compares references", new Samples(new int[]{1}).equals(new Samples(new int[]{1})), false);
        Check.eq("fixed with Arrays.equals", new FixedSamples(new int[]{1}).equals(new FixedSamples(new int[]{1})), true);

        Check.section("3. Sealed + exhaustive switch");
        Check.eq("area(Rectangle(2,3))", area(new Rectangle(2, 3)), 6.0);
        Check.eq("area(Triangle(4,5))", area(new Triangle(4, 5)), 10.0);
        Check.eq("Shape permitted subclasses", Arrays.stream(Shape.class.getPermittedSubclasses()).map(Class::getSimpleName).toList(), List.of("Circle", "Rectangle", "Triangle"));

        Check.section("4. Nested record patterns with guards");
        Check.eq("vertical", classify(new Line(new Point(3, 0), new Point(3, 9))), "vertical line at x=3");
        Check.eq("horizontal", classify(new Line(new Point(0, 2), new Point(7, 2))), "horizontal line at y=2");
        Check.eq("sloped", classify(new Line(new Point(0, 0), new Point(1, 1))), "sloped line");
        Check.eq("red point", classify(new ColoredPoint(new Point(1, 2), Color.RED)), "red point 1,2");
        Check.eq("green point", classify(new ColoredPoint(new Point(1, 2), Color.GREEN)), "other colored point");
        Check.eq("blank string guard", classify("  "), "blank string");
        Check.eq("negative int guard", classify(-4), "negative");
        Check.eq("null case", classify(null), "null");
        Check.eq("default", classify(2.0), "unknown Double");

        Check.section("5. instanceof patterns and flow scoping");
        Object o = "pattern";
        if (!(o instanceof String s)) throw new AssertionError();
        Check.eq("binding in scope after the negated test", s.length(), 7);
        Object pt = new Point(4, 5);
        if (pt instanceof Point(int x, int y) && x < y) Check.eq("record pattern in instanceof", x + y, 9);
        Check.summary();
    }
}
