package com.javaprep.oop;

import com.javaprep.common.Check;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/** Static nested, inner, local and anonymous classes; the hidden outer reference; capture; this in lambdas. */
public class NestedClassesDemo {

    private int x = 10;
    private static int counter = 0;

    static class StaticNested {
        int bump() { return ++counter; }                     // can use static members only
    }

    class Inner {
        private int x = 20;
        String show(int x) { return x + "," + this.x + "," + NestedClassesDemo.this.x; }
        static final String CONST = "inner static (JDK 16+)";  // static members in inner classes allowed since JDK 16
    }

    String whoIsThis() {
        Supplier<String> lambda = () -> this.getClass().getSimpleName();
        Supplier<String> anon = new Supplier<>() {
            @Override public String get() { return this.getClass().getSimpleName().isEmpty() ? "anonymous" : "named"; }
        };
        return lambda.get() + " / " + anon.get();
    }

    List<String> localClass(List<String> items, String prefix) {
        class Formatter { String fmt(String s) { return prefix + s; } }   // captures effectively final prefix
        Formatter f = new Formatter();
        List<String> out = new ArrayList<>();
        for (String s : items) out.add(f.fmt(s));
        return out;
    }

    public static void main(String[] args) {
        Check.section("1. Static nested vs inner");
        Check.eq("static nested: new Outer.StaticNested()", new StaticNested().bump(), 1);
        NestedClassesDemo outer = new NestedClassesDemo();
        NestedClassesDemo.Inner inner = outer.new Inner();
        Check.eq("parameter, this.x, Outer.this.x", inner.show(30), "30,20,10");
        Check.eq("static member in inner class", Inner.CONST, "inner static (JDK 16+)");

        Check.section("2. The hidden reference to the outer instance");
        List<String> innerFields = Arrays.stream(Inner.class.getDeclaredFields())
                .filter(Field::isSynthetic).map(Field::getName).toList();
        Check.eq("synthetic fields in Inner", innerFields, List.of("this$0"));
        List<String> nestedFields = Arrays.stream(StaticNested.class.getDeclaredFields()).filter(Field::isSynthetic).map(Field::getName).toList();
        Check.eq("synthetic fields in StaticNested", nestedFields, List.of());

        Check.section("3. Nestmates (JDK 11): private access without bridge methods");
        Check.eq("Inner.getNestHost()", Inner.class.getNestHost().getSimpleName(), "NestedClassesDemo");
        boolean accessors = Arrays.stream(NestedClassesDemo.class.getDeclaredMethods()).anyMatch(m -> m.getName().startsWith("access$"));
        Check.eq("any synthetic access$NNN methods?", accessors, false);

        Check.section("4. Local and anonymous classes, capture");
        Check.eq("local class captures prefix", outer.localClass(List.of("a", "b"), "> "), List.of("> a", "> b"));
        Check.eq("this in a lambda vs an anonymous class", outer.whoIsThis(), "NestedClassesDemo / anonymous");
        AtomicInteger total = new AtomicInteger();                // workaround for "effectively final"
        List.of(1, 2, 3).forEach(total::addAndGet);
        Check.eq("mutating via an AtomicInteger holder", total.get(), 6);
        Runnable anon = new Runnable() { public void run() { } };
        Check.that("anonymous class is not static nested", !Modifier.isStatic(anon.getClass().getModifiers()) || anon.getClass().isAnonymousClass());

        Check.section("5. Lambdas are not inner classes");
        Runnable lambda = () -> { };
        Check.eq("lambda class is hidden (JDK 15+)", lambda.getClass().isHidden(), true);
        Check.eq("anonymous class is not hidden", anon.getClass().isHidden(), false);
        Supplier<String> s1 = () -> "x", s2 = () -> "x";
        Check.eq("two textually separate lambdas are different classes", s1.getClass() == s2.getClass(), false);
        Check.summary();
    }
}
