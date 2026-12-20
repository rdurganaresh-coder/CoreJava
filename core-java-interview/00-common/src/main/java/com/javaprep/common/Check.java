package com.javaprep.common;

import java.util.Objects;
import java.util.concurrent.Callable;

/**
 * Tiny verification helper shared by every module's demos.
 * Every demo prints its results with a ✔ or ✘ so the console output doubles as a self-check.
 */
public final class Check {
    private static int passed, failed;

    private Check() { }

    /** Prints a section banner. */
    public static void section(String title) {
        System.out.println();
        System.out.println("=== " + title + " ===");
    }

    /** Prints label = actual and marks ✔ if it equals expected. */
    public static void eq(String label, Object actual, Object expected) {
        boolean ok = Objects.deepEquals(actual, expected);
        record(ok);
        System.out.printf("%-58s %s %s%n", label, show(actual), ok ? "✔" : "✘ expected " + show(expected));
    }

    /** Marks ✔ if the condition holds. */
    public static void that(String label, boolean condition) {
        record(condition);
        System.out.printf("%-58s %s%n", label, condition ? "✔" : "✘");
    }

    /** Prints a value without asserting anything (for platform-dependent output). */
    public static void show(String label, Object value) {
        System.out.printf("%-58s %s%n", label, show(value));
    }

    /** Marks ✔ if the action throws the expected exception type. */
    public static void throwsEx(String label, Class<? extends Throwable> type, Callable<?> action) {
        try {
            Object r = action.call();
            record(false);
            System.out.printf("%-58s returned %s ✘ expected %s%n", label, show(r), type.getSimpleName());
        } catch (Throwable t) {
            boolean ok = type.isInstance(t);
            record(ok);
            System.out.printf("%-58s threw %s %s%n", label, t.getClass().getSimpleName(), ok ? "✔" : "✘ expected " + type.getSimpleName());
        }
    }

    /** Prints a summary line; call at the end of main. */
    public static void summary() {
        System.out.println();
        System.out.println("checks passed: " + passed + ", failed: " + failed + (failed == 0 ? "  ✔ ALL OK" : "  ✘"));
    }

    public static int failures() { return failed; }

    /**
     * Runs a class's main method with System.out captured and returns what it printed.
     * Used by JUnit tests to assert that a self-verifying program printed no ✘.
     */
    public static String captureMain(Class<?> mainClass) throws Exception {
        java.io.PrintStream original = System.out;
        java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
        try (java.io.PrintStream capture = new java.io.PrintStream(buffer, true, java.nio.charset.StandardCharsets.UTF_8)) {
            System.setOut(capture);
            mainClass.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
        } finally {
            System.setOut(original);
        }
        return buffer.toString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void record(boolean ok) { if (ok) passed++; else failed++; }

    private static String show(Object o) {
        if (o instanceof Object[] a) return java.util.Arrays.deepToString(a);
        if (o instanceof int[] a) return java.util.Arrays.toString(a);
        if (o instanceof char[] a) return java.util.Arrays.toString(a);
        if (o instanceof String s) return '"' + s + '"';
        return String.valueOf(o);
    }
}
