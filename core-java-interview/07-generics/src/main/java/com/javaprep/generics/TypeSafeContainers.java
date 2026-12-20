package com.javaprep.generics;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * Generic data structures written from scratch, as asked in interviews:
 * a generic array-backed stack (the "can't create T[]" problem), a bounded generic cache,
 * a type-safe heterogeneous container (Effective Java item 33), a self-typed fluent builder,
 * and a generic singleton factory.
 */
public final class TypeSafeContainers {
    private TypeSafeContainers() { }

    /** Generic stack over an Object[]: the unchecked cast is safe because only Ts are ever stored. */
    public static final class GenericStack<E> {
        private Object[] elements = new Object[4];
        private int size;

        public void push(E e) {
            if (size == elements.length) elements = Arrays.copyOf(elements, size * 2);
            elements[size++] = e;
        }

        @SuppressWarnings("unchecked")
        public E pop() {
            if (size == 0) throw new NoSuchElementException("empty stack");
            E e = (E) elements[--size];
            elements[size] = null;                       // avoid a memory leak (obsolete reference)
            return e;
        }

        public boolean isEmpty() { return size == 0; }

        /** PECS in a real API: push all from a producer, pop all into a consumer. */
        public void pushAll(Iterable<? extends E> src) { for (E e : src) push(e); }
        public void popAll(java.util.Collection<? super E> dst) { while (!isEmpty()) dst.add(pop()); }
    }

    /** Type-safe heterogeneous container: the key carries the type. */
    public static final class Favorites {
        private final Map<Class<?>, Object> map = new HashMap<>();
        public <T> void put(Class<T> type, T value) { map.put(Objects.requireNonNull(type), type.cast(value)); }
        public <T> T get(Class<T> type) { return type.cast(map.get(type)); }
    }

    /** Self-typed builder hierarchy: subclass setters return the subclass type, so chaining never loses it. */
    public abstract static class Pizza {
        final List<String> toppings;
        abstract static class Builder<T extends Builder<T>> {
            final List<String> toppings = new ArrayList<>();
            public T addTopping(String t) { toppings.add(t); return self(); }
            abstract Pizza build();
            protected abstract T self();
        }
        Pizza(Builder<?> b) { toppings = List.copyOf(b.toppings); }
    }
    public static final class Calzone extends Pizza {
        final boolean sauceInside;
        public static final class Builder extends Pizza.Builder<Builder> {
            private boolean sauceInside;
            public Builder sauceInside() { sauceInside = true; return this; }
            @Override public Calzone build() { return new Calzone(this); }
            @Override protected Builder self() { return this; }
        }
        private Calzone(Builder b) { super(b); sauceInside = b.sauceInside; }
    }

    private static final UnaryOperator<Object> IDENTITY = t -> t;

    @SuppressWarnings("unchecked")
    public static <T> UnaryOperator<T> identity() { return (UnaryOperator<T>) IDENTITY; }

    public static void main(String[] args) {
        Check.section("Generic stack");
        GenericStack<Number> stack = new GenericStack<>();
        stack.pushAll(List.of(1, 2, 3));                     // Iterable<Integer> into a Number stack
        stack.push(4.5);
        List<Object> sink = new ArrayList<>();
        stack.popAll(sink);                                   // pop Numbers into a List<Object>
        Check.eq("pushAll(Integers) + popAll(into Objects)", sink, List.of(4.5, 3, 2, 1));
        Check.throwsEx("pop on empty", NoSuchElementException.class, stack::pop);

        Check.section("Type-safe heterogeneous container");
        Favorites fav = new Favorites();
        fav.put(String.class, "Java");
        fav.put(Integer.class, 0xCAFEBABE);
        fav.put(Class.class, Favorites.class);
        Check.eq("get(String.class)", fav.get(String.class), "Java");
        Check.eq("get(Integer.class) (no cast needed)", fav.get(Integer.class).intValue(), 0xCAFEBABE);
        Check.eq("get(Class.class)", fav.get(Class.class).getSimpleName(), "Favorites");
        @SuppressWarnings({"rawtypes", "unchecked"})
        Class<Integer> lie = (Class) String.class;
        Check.throwsEx("type.cast() rejects a lie at put time", ClassCastException.class, () -> { fav.put(lie, 5); return null; });

        Check.section("Self-typed builder");
        Calzone c = new Calzone.Builder().addTopping("ham").sauceInside().addTopping("cheese").build();
        Check.eq("chaining keeps the subclass type", c.toppings + " sauceInside=" + c.sauceInside, "[ham, cheese] sauceInside=true");

        Check.section("Generic singleton factory");
        UnaryOperator<String> s = identity();
        UnaryOperator<Integer> i = identity();
        Check.eq("same instance for every T", (Object) s == (Object) i, true);
        Check.eq("works for both", s.apply("x") + i.apply(1), "x1");
        Check.summary();
    }
}
