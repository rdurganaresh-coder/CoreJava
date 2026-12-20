package com.javaprep.generics;

import com.javaprep.common.Check;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/** Erasure, bridge methods, invariance vs covariant arrays, PECS, bounds, raw types, heap pollution, inference. */
public class GenericsDemo {

    static class Box<T> {
        private T value;
        Box(T value) { this.value = value; }
        T get() { return value; }
    }

    static class Name implements Comparable<Name> {
        final String v;
        Name(String v) { this.v = v; }
        @Override public int compareTo(Name o) { return v.compareTo(o.v); }
    }

    static <T> void copy(List<? super T> dest, List<? extends T> src) { for (T t : src) dest.add(t); }

    static double sum(Collection<? extends Number> c) { double s = 0; for (Number n : c) s += n.doubleValue(); return s; }

    static void fill(List<? super Integer> l) { for (int i = 0; i < 3; i++) l.add(i); }

    static <T extends Comparable<? super T>> T max(List<? extends T> list) {
        T best = list.get(0);
        for (T t : list) if (t.compareTo(best) > 0) best = t;
        return best;
    }

    static <T extends Number & Comparable<T>> T larger(T a, T b) { return a.compareTo(b) >= 0 ? a : b; }

    static void swap(List<?> list, int i, int j) { swapHelper(list, i, j); }       // wildcard capture
    private static <T> void swapHelper(List<T> list, int i, int j) { T t = list.get(i); list.set(i, list.get(j)); list.set(j, t); }

    static <T> T create(Supplier<T> factory) { return factory.get(); }                // instead of new T()

    @SuppressWarnings("unchecked")
    static <T> T[] newArray(Class<T> type, int n) { return (T[]) java.lang.reflect.Array.newInstance(type, n); }

    @SafeVarargs
    static <T> List<T> listOf(T... items) { return new ArrayList<>(Arrays.asList(items)); }

    static <T> T[] dangerousToArray(T... items) { return items; }                    // exposes the varargs array: NOT safe
    static <T> T[] pickTwo(T a, T b) { return dangerousToArray(a, b); }             // creates Object[] at run time!

    /** Super type token: captures List<String> via an anonymous subclass. */
    abstract static class TypeRef<T> {
        final Type type;
        protected TypeRef() { type = ((ParameterizedType) getClass().getGenericSuperclass()).getActualTypeArguments()[0]; }
    }

    List<String> names;                                                                 // generic signature kept in the class file

    public static void main(String[] args) throws Exception {
        Check.section("1. Erasure: one class at run time");
        Box<String> sBox = new Box<>("a");
        Box<Integer> iBox = new Box<>(1);
        Check.eq("Box<String>.getClass() == Box<Integer>.getClass()", sBox.getClass() == iBox.getClass(), true);
        Check.eq("erased type of Box.get()", Box.class.getDeclaredMethod("get").getReturnType().getSimpleName(), "Object");
        Check.eq("erased type of Name.compareTo bridge", Arrays.stream(Name.class.getDeclaredMethods())
                .filter(Method::isBridge).map(m -> m.getParameterTypes()[0].getSimpleName()).toList(), List.of("Object"));

        Check.section("2. What is NOT erased: generic signatures");
        Field f = GenericsDemo.class.getDeclaredField("names");
        Check.eq("Field.getGenericType()", f.getGenericType().getTypeName(), "java.util.List<java.lang.String>");
        Check.eq("super type token TypeRef<List<Integer>>", new TypeRef<List<Integer>>() { }.type.getTypeName(), "java.util.List<java.lang.Integer>");

        Check.section("3. Invariance vs covariant arrays");
        Integer[] intArr = new Integer[1];
        Number[] numArr = intArr;
        Check.throwsEx("Number[] numArr = new Integer[1]; numArr[0] = 3.14", ArrayStoreException.class, () -> numArr[0] = 3.14);
        // List<Number> nums = new ArrayList<Integer>();   ← does not compile

        Check.section("4. PECS");
        List<Number> numbers = new ArrayList<>();
        copy(numbers, List.of(1, 2, 3));                                // T = Integer, dest is a consumer (super)
        copy(numbers, List.of(2.5));                                    // T = Double
        Check.eq("copy into List<Number>", numbers, List.of(1, 2, 3, 2.5));
        Check.eq("sum(List<Integer>) and sum(List<Double>)", sum(List.of(1, 2)) + sum(List.of(0.5)), 3.5);
        List<Object> objects = new ArrayList<>();
        fill(objects);
        Check.eq("fill(List<Object>) with Integers", objects, List.of(0, 1, 2));
        List<java.sql.Timestamp> stamps = List.of(new java.sql.Timestamp(5), new java.sql.Timestamp(9));
        Check.eq("max(List<Timestamp>) needs Comparable<? super T>", max(stamps).getTime(), 9L);
        Check.eq("multiple bounds <T extends Number & Comparable<T>>", larger(3, 7), 7);

        Check.section("5. Wildcard capture and workarounds");
        List<String> letters = new ArrayList<>(List.of("a", "b", "c"));
        swap(letters, 0, 2);
        Check.eq("swap(List<?>) via a capture helper", letters, List.of("c", "b", "a"));
        Check.eq("create(StringBuilder::new) instead of new T()", create(StringBuilder::new).append("x").toString(), "x");
        String[] typed = newArray(String.class, 2);
        Check.eq("Array.newInstance gives a real String[]", typed.getClass().getSimpleName(), "String[]");

        Check.section("6. Raw types and heap pollution");
        List<String> strings = new ArrayList<>();
        @SuppressWarnings({"rawtypes", "unchecked"})
        List raw = strings;
        raw.add(42);                                                    // compiles with a warning
        Check.eq("the raw add succeeded", strings.size(), 1);
        Check.throwsEx("...the failure appears later, at the read", ClassCastException.class, () -> { String s = strings.get(0); return s; });
        Check.throwsEx("generic varargs leak: String[] arr = pickTwo(\"a\", \"b\")", ClassCastException.class, () -> { String[] arr = pickTwo("a", "b"); return arr; });
        Check.eq("@SafeVarargs listOf is fine", listOf("x", "y"), List.of("x", "y"));

        Check.section("7. Inference");
        var inferred = new ArrayList<>();
        inferred.add(1);
        inferred.add("mixed");
        Check.eq("var + diamond → ArrayList<Object>", inferred.size(), 2);
        record Person(String name, int age) { }
        List<Person> people = new ArrayList<>(List.of(new Person("b", 2), new Person("a", 1)));
        people.sort(Comparator.comparing((Person p) -> p.name()).reversed());   // explicit lambda type needed before .reversed()
        Check.eq("comparing((Person p) -> ...).reversed()", people.get(0).name(), "b");
        Check.summary();
    }
}
