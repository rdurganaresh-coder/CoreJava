package com.javaprep.exceptions;

import com.javaprep.common.Check;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** finally semantics, multi-catch, chaining, precise rethrow, stack-trace cost, helpful NPEs, lambdas + checked exceptions. */
public class ExceptionsDemo {

    static int returnsOne() { int x = 1; try { return x; } finally { x = 2; } }
    @SuppressWarnings("finally")
    static int finallyWins() { try { return 1; } finally { return 2; } }
    @SuppressWarnings("finally")
    static int swallowed() { try { throw new RuntimeException("lost"); } finally { return 3; } }
    static List<Integer> mutableResult() { List<Integer> l = new ArrayList<>(); try { return l; } finally { l.add(9); } }

    static String flow(boolean fail) {
        StringBuilder sb = new StringBuilder();
        try {
            sb.append("A");
            if (fail) throw new IllegalStateException();
            sb.append("B");
        } catch (IllegalStateException e) {
            sb.append("C");
        } finally {
            sb.append("D");
        }
        return sb.append("E").toString();
    }

    static String finallyReplaces() {
        try {
            try { throw new IllegalStateException("original"); }
            finally { throw new IllegalArgumentException("from finally"); }
        } catch (RuntimeException e) {
            return e.getMessage();
        }
    }

    static void read(String name) throws IOException {
        if (name.isEmpty()) throw new FileNotFoundException("no name");
        if (name.equals("bad")) throw new IOException("disk error");
    }

    /** Precise rethrow: catches Exception but only declares IOException. */
    static void preciseRethrow(String name) throws IOException {
        try {
            read(name);
        } catch (Exception e) {
            throw e;                                   // compiler knows only IOException can arrive here
        }
    }

    static class ServiceException extends RuntimeException {
        ServiceException(String msg, Throwable cause) { super(msg, cause); }
    }

    static class FastException extends RuntimeException {
        FastException() { super("fast", null, false, false); }   // no stack trace, no suppression
    }

    static class Address { String city; }
    static class Person { Address address; }

    static <T, R> Function<T, R> unchecked(ThrowingFunction<T, R> f) {
        return t -> {
            try { return f.apply(t); } catch (IOException e) { throw new UncheckedIOException(e); }
        };
    }
    @FunctionalInterface interface ThrowingFunction<T, R> { R apply(T t) throws IOException; }

    public static void main(String[] args) {
        Check.section("1. finally semantics");
        Check.eq("try { return x; } finally { x = 2; }", returnsOne(), 1);
        Check.eq("try { return 1; } finally { return 2; }", finallyWins(), 2);
        Check.eq("exception swallowed by return in finally", swallowed(), 3);
        Check.eq("mutating a returned object in finally IS visible", mutableResult(), List.of(9));
        Check.eq("flow without exception", flow(false), "ABDE");
        Check.eq("flow with exception", flow(true), "ACDE");
        Check.eq("an exception in finally replaces the original", finallyReplaces(), "from finally");

        Check.section("2. Multi-catch and catch order");
        String caught;
        try { read(""); caught = "none"; }
        catch (FileNotFoundException e) { caught = "FileNotFound"; }
        catch (IOException e) { caught = "IO"; }
        Check.eq("most specific catch wins", caught, "FileNotFound");
        try { read("bad"); caught = "none"; }
        catch (IOException | IllegalStateException e) { caught = e.getClass().getSimpleName(); }
        Check.eq("multi-catch", caught, "IOException");
        Check.throwsEx("precise rethrow keeps the real type", IOException.class, () -> { preciseRethrow("bad"); return null; });

        Check.section("3. Chaining");
        try {
            try { read("bad"); }
            catch (IOException e) { throw new ServiceException("loading profile 42 failed", e); }
        } catch (ServiceException e) {
            Check.eq("wrapper message", e.getMessage(), "loading profile 42 failed");
            Check.eq("root cause preserved", e.getCause().getMessage(), "disk error");
        }

        Check.section("4. Stack traces cost time");
        long t0 = System.nanoTime();
        for (int i = 0; i < 50_000; i++) { try { throw new RuntimeException("x"); } catch (RuntimeException e) { } }
        long withTrace = System.nanoTime() - t0;
        t0 = System.nanoTime();
        for (int i = 0; i < 50_000; i++) { try { throw new FastException(); } catch (RuntimeException e) { } }
        long withoutTrace = System.nanoTime() - t0;
        Check.show("50k throws with vs without stack trace (µs)", withTrace / 1000 + " vs " + withoutTrace / 1000);
        Check.eq("FastException has an empty stack trace", new FastException().getStackTrace().length, 0);

        Check.section("5. Helpful NullPointerException messages (JDK 14+)");
        Person p = new Person();
        p.address = new Address();
        try { p.address.city.length(); }
        catch (NullPointerException e) {
            Check.that("message names the null expression: " + e.getMessage(), e.getMessage().contains("because") && e.getMessage().contains("city"));
        }

        Check.section("6. Errors vs exceptions");
        Check.eq("StackOverflowError is an Error", Error.class.isAssignableFrom(StackOverflowError.class), true);
        Check.eq("InterruptedException is checked", !RuntimeException.class.isAssignableFrom(InterruptedException.class), true);
        Check.eq("NumberFormatException extends IllegalArgumentException", IllegalArgumentException.class.isAssignableFrom(NumberFormatException.class), true);
        Check.eq("UncheckedIOException extends RuntimeException", RuntimeException.class.isAssignableFrom(UncheckedIOException.class), true);

        Check.section("7. Checked exceptions in lambdas");
        Function<String, String> f = unchecked(name -> { read(name); return name.toUpperCase(); });
        Check.eq("wrapped function, happy path", f.apply("ok"), "OK");
        Check.throwsEx("wrapped function rethrows as UncheckedIOException", UncheckedIOException.class, () -> f.apply("bad"));
        Check.summary();
    }
}
