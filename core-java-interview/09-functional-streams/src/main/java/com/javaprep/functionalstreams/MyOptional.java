package com.javaprep.functionalstreams;

import com.javaprep.common.Check;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** java.util.Optional re-implemented: immutable, singleton EMPTY, every method, plus the orElse/orElseGet trap. */
public final class MyOptional<T> {
    private static final MyOptional<?> EMPTY = new MyOptional<>(null);
    private final T value;

    private MyOptional(T value) { this.value = value; }

    public static <T> MyOptional<T> of(T value) { return new MyOptional<>(Objects.requireNonNull(value)); }

    @SuppressWarnings("unchecked")
    public static <T> MyOptional<T> empty() { return (MyOptional<T>) EMPTY; }

    public static <T> MyOptional<T> ofNullable(T value) { return value == null ? empty() : new MyOptional<>(value); }

    public boolean isPresent() { return value != null; }
    public boolean isEmpty() { return value == null; }

    public T get() { return orElseThrow(); }

    public T orElseThrow() {
        if (value == null) throw new NoSuchElementException("No value present");
        return value;
    }

    public <X extends Throwable> T orElseThrow(Supplier<? extends X> exceptionSupplier) throws X {
        if (value == null) throw exceptionSupplier.get();
        return value;
    }

    public T orElse(T other) { return value != null ? value : other; }

    public T orElseGet(Supplier<? extends T> supplier) { return value != null ? value : supplier.get(); }

    public void ifPresent(Consumer<? super T> action) { if (value != null) action.accept(value); }

    public void ifPresentOrElse(Consumer<? super T> action, Runnable emptyAction) {
        if (value != null) action.accept(value); else emptyAction.run();
    }

    public MyOptional<T> filter(Predicate<? super T> p) { return value == null || p.test(value) ? this : empty(); }

    public <U> MyOptional<U> map(Function<? super T, ? extends U> f) { return value == null ? empty() : ofNullable(f.apply(value)); }

    @SuppressWarnings("unchecked")
    public <U> MyOptional<U> flatMap(Function<? super T, ? extends MyOptional<? extends U>> f) {
        return value == null ? empty() : Objects.requireNonNull((MyOptional<U>) f.apply(value));
    }

    @SuppressWarnings("unchecked")
    public MyOptional<T> or(Supplier<? extends MyOptional<? extends T>> supplier) {
        return value != null ? this : Objects.requireNonNull((MyOptional<T>) supplier.get());
    }

    public Stream<T> stream() { return value == null ? Stream.empty() : Stream.of(value); }

    @Override public boolean equals(Object o) { return o instanceof MyOptional<?> other && Objects.equals(value, other.value); }
    @Override public int hashCode() { return Objects.hashCode(value); }
    @Override public String toString() { return value == null ? "MyOptional.empty" : "MyOptional[" + value + "]"; }

    // ---------------------------------------------------------------- demo
    record Address(String city) { }
    record User(String name, Address address) { }

    static int expensiveCalls;
    static String expensiveDefault() { expensiveCalls++; return "default"; }

    public static void main(String[] args) {
        Check.section("MyOptional vs java.util.Optional");
        Check.eq("map/filter/orElse", MyOptional.of("java").map(String::toUpperCase).filter(s -> s.startsWith("J")).orElse("none"),
                Optional.of("java").map(String::toUpperCase).filter(s -> s.startsWith("J")).orElse("none"));
        Check.eq("map returning null becomes empty", MyOptional.of("x").map(s -> null).isEmpty(), Optional.of("x").map(s -> null).isEmpty());
        Check.eq("empty() is a singleton", MyOptional.empty() == MyOptional.empty(), true);
        Check.throwsEx("of(null)", NullPointerException.class, () -> MyOptional.of(null));
        Check.throwsEx("empty().get()", NoSuchElementException.class, () -> MyOptional.empty().get());
        Check.throwsEx("orElseThrow(supplier)", IllegalArgumentException.class, () -> MyOptional.empty().orElseThrow(() -> new IllegalArgumentException("missing")));
        Check.eq("or() supplies an alternative Optional", MyOptional.<String>empty().or(() -> MyOptional.of("alt")).get(), "alt");
        Check.eq("stream() of present / empty", MyOptional.of(1).stream().count() + MyOptional.empty().stream().count(), 1L);
        StringBuilder sb = new StringBuilder();
        MyOptional.empty().ifPresentOrElse(v -> sb.append("present"), () -> sb.append("absent"));
        Check.eq("ifPresentOrElse", sb.toString(), "absent");

        Check.section("Replacing nested null checks");
        User withCity = new User("a", new Address("Pune")), noAddress = new User("b", null);
        Function<User, String> city = u -> MyOptional.ofNullable(u).map(User::address).map(Address::city).orElse("unknown");
        Check.eq("user with a city", city.apply(withCity), "Pune");
        Check.eq("user without an address", city.apply(noAddress), "unknown");
        Check.eq("null user", city.apply(null), "unknown");

        Check.section("orElse is eager, orElseGet is lazy");
        expensiveCalls = 0;
        MyOptional.of("value").orElse(expensiveDefault());
        Check.eq("orElse(expensive()) on a PRESENT value still calls it", expensiveCalls, 1);
        expensiveCalls = 0;
        MyOptional.of("value").orElseGet(MyOptional::expensiveDefault);
        Check.eq("orElseGet(supplier) on a present value doesn't", expensiveCalls, 0);
        Check.summary();
    }
}
