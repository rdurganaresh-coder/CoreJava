package com.javaprep.oop;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.List;

/** Object creation order, the overridable-call-in-constructor trap, lazy class initialisation, static vs instance. */
public class OopInitOrderDemo {

    static final List<String> LOG = new ArrayList<>();

    static class Parent {
        static String ps = log("1 Parent static field");
        static { log("2 Parent static block"); }
        String pf = log("5 Parent instance field");
        { log("6 Parent instance block"); }
        Parent() { log("7 Parent constructor"); }
    }

    static class Child extends Parent {
        static String cs = log("3 Child static field");
        static { log("4 Child static block"); }
        String cf = log("8 Child instance field");
        { log("9 Child instance block"); }
        Child() { super(); log("10 Child constructor"); }
    }

    static String log(String s) { LOG.add(s); return s; }

    // ---- the overridable-method trap ----
    static class Base {
        Base() { describe(); }
        void describe() { LOG.add("base"); }
    }
    static class Derived extends Base {
        private String name = "derived";
        private final int id = 7;                 // compile-time constant final field: inlined, so it IS visible
        @Override void describe() { LOG.add("name=" + name + ", id=" + id); }
    }

    // ---- class initialisation triggers ----
    static class Config {
        static { LOG.add("Config initialised"); }
        static final int CONSTANT = 100;          // inlined into callers
        static final Integer BOXED = 100;         // NOT a compile-time constant
        static void touch() { }
    }
    static class SubConfig extends Config { static { LOG.add("SubConfig initialised"); } }

    // ---- static methods hide, they don't override ----
    static class A { static String who() { return "A"; } String me() { return "A"; } }
    static class B extends A { static String who() { return "B"; } @Override String me() { return "B"; } }

    // ---- constructor chaining with this(...) ----
    static class Pizza {
        final String size; final boolean cheese;
        Pizza() { this("medium"); }
        Pizza(String size) { this(size, true); }
        Pizza(String size, boolean cheese) { this.size = size; this.cheese = cheese; }
        @Override public String toString() { return size + (cheese ? "+cheese" : ""); }
    }

    public static void main(String[] args) {
        Check.section("1. Full initialisation order for new Child()");
        new Child();
        Check.eq("order", LOG, List.of("1 Parent static field", "2 Parent static block", "3 Child static field", "4 Child static block",
                "5 Parent instance field", "6 Parent instance block", "7 Parent constructor",
                "8 Child instance field", "9 Child instance block", "10 Child constructor"));
        LOG.clear();
        new Child();
        Check.eq("second new Child(): static parts don't run again", LOG.size(), 6);

        Check.section("2. Calling an overridable method from a constructor");
        LOG.clear();
        new Derived();
        Check.eq("Derived.describe() ran before Derived's field initialisers", LOG.get(0), "name=null, id=7");

        Check.section("3. What triggers class initialisation");
        LOG.clear();
        int c = Config.CONSTANT;
        Check.eq("reading a compile-time constant: no init", LOG, List.of());
        Class<?> k = Config.class;
        Config[] array = new Config[3];
        Check.eq("Config.class and new Config[3]: no init", LOG, List.of());
        Integer boxed = Config.BOXED;
        Check.eq("reading a non-constant static: init", LOG, List.of("Config initialised"));
        LOG.clear();
        int viaSub = SubConfig.CONSTANT;
        Check.eq("SubConfig.CONSTANT (inherited constant): nothing", LOG, List.of());
        new SubConfig();
        Check.eq("new SubConfig(): only SubConfig (parent already done)", LOG, List.of("SubConfig initialised"));

        Check.section("4. Static methods are hidden, not overridden");
        A ab = new B();
        Check.eq("ab.me() (dynamic dispatch)", ab.me(), "B");
        Check.eq("A.who() via the static type A", ((A) new B()).who(), "A");
        A nothing = null;
        Check.eq("calling a static method through a null reference works", nothing.who(), "A");

        Check.section("5. Constructor chaining");
        Check.eq("new Pizza()", new Pizza().toString(), "medium+cheese");
        Check.eq("new Pizza(\"large\", false)", new Pizza("large", false).toString(), "large");
        Check.summary();
    }
}
