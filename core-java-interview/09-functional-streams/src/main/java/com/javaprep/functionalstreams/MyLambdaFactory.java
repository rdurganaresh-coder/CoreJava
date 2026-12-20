package com.javaprep.functionalstreams;

import com.javaprep.common.Check;

import java.lang.invoke.CallSite;
import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Creates lambdas "by hand" exactly the way the JVM does at an invokedynamic call site:
 * javac turns a lambda body into a private static method (lambda$main$0), and at run time
 * LambdaMetafactory.metafactory spins a hidden class implementing the functional interface.
 */
public class MyLambdaFactory {

    // what javac generates for:  Function<String, Integer> f = s -> s.length() * 2;
    private static Integer lambda$doubleLength(String s) { return s.length() * 2; }

    // what javac generates for a CAPTURING lambda:  int base = 100; Function<Integer,Integer> f = x -> x + base;
    private static Integer lambda$addBase(int base, Integer x) { return x + base; }

    @SuppressWarnings("unchecked")
    static Function<String, Integer> makeNonCapturing() throws Throwable {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        MethodHandle impl = lookup.findStatic(MyLambdaFactory.class, "lambda$doubleLength",
                MethodType.methodType(Integer.class, String.class));
        CallSite site = LambdaMetafactory.metafactory(
                lookup,
                "apply",                                                   // the interface method name
                MethodType.methodType(Function.class),                     // factory type: () -> Function (no captures)
                MethodType.methodType(Object.class, Object.class),         // erased interface signature
                impl,                                                      // the implementation method
                MethodType.methodType(Integer.class, String.class));       // the instantiated signature
        return (Function<String, Integer>) site.getTarget().invokeExact();
    }

    @SuppressWarnings("unchecked")
    static Function<Integer, Integer> makeCapturing(int base) throws Throwable {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        MethodHandle impl = lookup.findStatic(MyLambdaFactory.class, "lambda$addBase",
                MethodType.methodType(Integer.class, int.class, Integer.class));
        CallSite site = LambdaMetafactory.metafactory(lookup, "apply",
                MethodType.methodType(Function.class, int.class),          // factory takes the captured value
                MethodType.methodType(Object.class, Object.class), impl,
                MethodType.methodType(Integer.class, Integer.class));
        return (Function<Integer, Integer>) site.getTarget().invoke(base);
    }

    public static void main(String[] args) throws Throwable {
        Check.section("Lambdas built manually with LambdaMetafactory");
        Function<String, Integer> f = makeNonCapturing();
        Check.eq("f.apply(\"hello\")", f.apply("hello"), 10);
        Check.eq("generated class is hidden", f.getClass().isHidden(), true);
        Check.that("generated class name contains $$Lambda: " + f.getClass().getName(), f.getClass().getName().contains("$$Lambda"));
        Check.eq("it implements Function", f instanceof Function, true);
        Function<Integer, Integer> add100 = makeCapturing(100), add5 = makeCapturing(5);
        Check.eq("capturing: add100.apply(1) / add5.apply(1)", add100.apply(1) + " / " + add5.apply(1), "101 / 6");
        Check.eq("each metafactory call spins a NEW class (javac links a call site once and reuses it)", add100.getClass() == add5.getClass(), false);
        Supplier<String> javacMade = () -> "x";
        Check.eq("a javac lambda's class is hidden too", javacMade.getClass().isHidden(), true);
        Check.summary();
    }
}
