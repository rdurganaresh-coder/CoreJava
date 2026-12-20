package com.javaprep.oop;

import com.javaprep.common.Check;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/** Overload resolution phases, overriding rules, covariant returns and bridge methods, field hiding, composition. */
public class PolymorphismDemo {

    // ---- overload resolution ----
    static String m(long x) { return "long"; }
    static String m(Integer x) { return "Integer"; }
    static String m(int... x) { return "varargs"; }

    static String n(Object o) { return "Object"; }
    static String n(String s) { return "String"; }

    static String p(Object o) { return "Object"; }
    static String p(int... a) { return "int..."; }

    static String q(double d) { return "double"; }
    static String q(Object o) { return "Object"; }

    static String print(Object o) { return "object"; }
    static String print(String s) { return "string"; }

    static String chars(int i) { return "int"; }
    static String chars(char c) { return "char"; }

    // ---- overriding ----
    static class Animal {
        String name = "animal";
        protected Animal create() throws IOException { return new Animal(); }
        String speak() { return "..."; }
        String overloadedHere(Object o) { return "Animal.obj"; }
    }
    static class Dog extends Animal {
        String name = "dog";                                              // hides Animal.name
        @Override public Dog create() throws FileNotFoundException { return new Dog(); }   // wider, covariant, narrower
        @Override String speak() { return "woof"; }
        String overloadedHere(String s) { return "Dog.str"; }              // OVERLOAD, not override
    }

    // ---- the fragile base class ----
    static class CountingSet<E> extends HashSet<E> {
        int added;
        @Override public boolean add(E e) { added++; return super.add(e); }
        @Override public boolean addAll(java.util.Collection<? extends E> c) { added += c.size(); return super.addAll(c); }
    }
    static class ForwardingCountingSet<E> {                                // composition
        private final java.util.Set<E> inner = new HashSet<>();
        int added;
        boolean add(E e) { added++; return inner.add(e); }
        boolean addAll(java.util.Collection<? extends E> c) { added += c.size(); return inner.addAll(c); }
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. Overload resolution: widening > boxing > varargs");
        Check.eq("m(5)  [long, Integer, int...]", m(5), "long");
        Check.eq("m(Integer.valueOf(5))", m(Integer.valueOf(5)), "Integer");
        Check.eq("m(1, 2)", m(1, 2), "varargs");
        Check.eq("n(null) picks the most specific", n(null), "String");
        Check.eq("p(5)  [Object, int...]: boxing beats varargs", p(5), "Object");
        Check.eq("q(5)  [double, Object]: widening beats boxing", q(5), "double");
        Object o = "hello";
        Check.eq("print(o) where Object o = \"hello\": static type decides", print(o), "object");
        Check.eq("chars('a')", chars('a'), "char");
        Check.eq("chars('a' + 1) is int", chars('a' + 1), "int");

        List<Integer> list = new ArrayList<>(List.of(10, 20, 1));
        list.remove(1);
        Check.eq("list.remove(1) removes INDEX 1", list, List.of(10, 1));
        list.remove(Integer.valueOf(1));
        Check.eq("list.remove(Integer.valueOf(1)) removes the value", list, List.of(10));

        Check.section("2. Overriding and dynamic dispatch");
        Animal a = new Dog();
        Check.eq("a.speak()", a.speak(), "woof");
        Check.eq("a.name (fields use the static type)", a.name, "animal");
        Check.eq("((Dog) a).name", ((Dog) a).name, "dog");
        Check.eq("a.create() returns a Dog (covariant)", a.create().getClass().getSimpleName(), "Dog");
        Check.eq("a.overloadedHere(\"hi\"): Dog's method is an overload", a.overloadedHere("hi"), "Animal.obj");
        Check.eq("((Dog) a).overloadedHere(\"hi\")", ((Dog) a).overloadedHere("hi"), "Dog.str");

        Check.section("3. The bridge method javac generated for the covariant return");
        List<String> creates = new ArrayList<>();
        for (Method method : Dog.class.getDeclaredMethods())
            if (method.getName().equals("create"))
                creates.add(method.getReturnType().getSimpleName() + (method.isBridge() ? " (bridge, synthetic)" : ""));
        creates.sort(null);
        Check.eq("Dog.create methods in the class file", creates, List.of("Animal (bridge, synthetic)", "Dog"));

        Check.section("4. Casting and instanceof patterns");
        Object x = new Dog();
        if (x instanceof Dog d && d.speak().equals("woof")) Check.that("instanceof pattern binds d", true);
        Check.throwsEx("(Dog) new Animal()", ClassCastException.class, () -> (Dog) (Object) new Animal());

        Check.section("5. Inheritance breaks encapsulation (self-use)");
        CountingSet<String> cs = new CountingSet<>();
        cs.addAll(Arrays.asList("a", "b", "c"));
        Check.show("CountingSet.added after addAll(3) — HashSet.addAll calls add()", cs.added);
        Check.that("inheritance double-counts (AbstractCollection.addAll calls add)", cs.added == 6);
        ForwardingCountingSet<String> fcs = new ForwardingCountingSet<>();
        fcs.addAll(Arrays.asList("a", "b", "c"));
        Check.eq("composition counts correctly", fcs.added, 3);
        Check.summary();
    }
}
