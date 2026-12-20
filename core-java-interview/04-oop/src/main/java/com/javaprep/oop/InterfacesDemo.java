package com.javaprep.oop;

import com.javaprep.common.Check;

import java.util.Arrays;
import java.util.List;

/** Default/static/private interface methods, diamond resolution, abstract classes, sealed hierarchies. */
public class InterfacesDemo {

    interface Shape extends Comparable<Shape> {
        double PI_ISH = 3.14;                                     // public static final
        double area();                                            // public abstract
        default String describe() { return name() + " area " + fmt(area()); }
        static Shape unit() { return () -> 1.0; }                 // static factory; Shape is functional
        private String fmt(double d) { return String.format(java.util.Locale.ROOT, "%.2f", d); }   // private (Java 9)
        private String name() { return getClass().isSynthetic() || getClass().isHidden() ? "Lambda" : getClass().getSimpleName(); }
        @Override default int compareTo(Shape o) { return Double.compare(area(), o.area()); }
    }

    record Square(double side) implements Shape { public double area() { return side * side; } }

    // ---- diamond ----
    interface A { default String hi() { return "A"; } }
    interface B extends A { default String hi() { return "B"; } }
    interface C extends A { default String hi() { return "C"; } }
    static class BC implements B, C { @Override public String hi() { return B.super.hi() + C.super.hi(); } }   // must override
    interface D extends A { }                         // doesn't override
    static class BD implements B, D { }               // rule 2: B is more specific than A → "B"
    static class Base { public String hi() { return "class"; } }
    static class Sub extends Base implements B { }    // rule 1: class wins

    // ---- abstract class with constructor + template method ----
    abstract static class Report {
        private final String title;
        protected Report(String title) { this.title = title; }
        protected abstract String body();                             // the hook
        public final String render() { return "[" + title + "] " + body() + " (end)"; }   // the template
    }
    static class SalesReport extends Report {
        SalesReport() { super("Sales"); }
        @Override protected String body() { return "revenue up 10%"; }
    }

    // ---- sealed ----
    sealed interface Vehicle permits Car, Truck, Bike { }
    record Car(int seats) implements Vehicle { }
    record Truck(double tonnes) implements Vehicle { }
    non-sealed static class Bike implements Vehicle { }
    static class EBike extends Bike { }                               // allowed: Bike is non-sealed

    static String toll(Vehicle v) {
        return switch (v) {                                           // exhaustive: no default
            case Car c -> "car " + (c.seats() > 4 ? 10 : 5);
            case Truck t -> "truck " + (int) (t.tonnes() * 20);
            case Bike b -> "bike 0";
        };
    }

    public static void main(String[] args) {
        Check.section("1. Interface members");
        Square sq = new Square(2);
        Check.eq("default method", sq.describe(), "Square area 4.00");
        Check.eq("static factory Shape.unit().area()", Shape.unit().area(), 1.0);
        Check.eq("constant is public static final", Shape.PI_ISH, 3.14);
        Shape[] shapes = {new Square(3), new Square(1), new Square(2)};
        Arrays.sort(shapes);                                          // default compareTo
        Check.eq("default compareTo sorts by area", Arrays.stream(shapes).map(s -> ((Square) s).side()).toList(), List.of(1.0, 2.0, 3.0));

        Check.section("2. Default-method conflict resolution");
        Check.eq("BC overrides and calls B.super + C.super", new BC().hi(), "BC");
        Check.eq("BD: more specific interface (B) wins over A", new BD().hi(), "B");
        Check.eq("Sub: class method wins over interface default", new Sub().hi(), "class");

        Check.section("3. Abstract class: constructor + template method");
        Check.eq("render()", new SalesReport().render(), "[Sales] revenue up 10% (end)");
        Report anonymous = new Report("Ad hoc") { @Override protected String body() { return "inline"; } };
        Check.eq("anonymous subclass of an abstract class", anonymous.render(), "[Ad hoc] inline (end)");

        Check.section("4. Sealed hierarchies");
        Check.eq("Vehicle.isSealed()", Vehicle.class.isSealed(), true);
        Check.eq("permitted subclasses", Arrays.stream(Vehicle.class.getPermittedSubclasses()).map(Class::getSimpleName).toList(), List.of("Car", "Truck", "Bike"));
        Check.eq("toll(new Car(7))", toll(new Car(7)), "car 10");
        Check.eq("toll(new Truck(2.5))", toll(new Truck(2.5)), "truck 50");
        Check.eq("toll(new EBike()) — subclass of non-sealed Bike", toll(new EBike()), "bike 0");
        Check.summary();
    }
}
