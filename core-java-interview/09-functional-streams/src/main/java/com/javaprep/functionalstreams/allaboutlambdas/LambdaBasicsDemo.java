package com.javaprep.functionalstreams.allaboutlambdas;

import com.javaprep.common.Check;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Trade;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * AllAboutLambdas, part 1: what a lambda is and how it sees its surroundings.
 *
 * <p>Ported from the packages {@code introduction} (Runnables, Examples), {@code introducinglambdas}
 * (DissectingLambda, LambdaTasters, GreetingExample, TradeMerger), {@code newfeatures}
 * (TradableLambda, TradableLambdaUsingPredicate, Finder) and {@code workingwithlambdas}
 * (CapturingLambda, EffectivelyFinalLambda, LambdaAnonymousScope, LambdaRedeclaringVariables,
 * LambdaThisStaticSuperAccess) plus {@code interfaces/IntersectionTypes}.
 */
public class LambdaBasicsDemo {

    // ---- custom functional interfaces from the book ----
    interface Tradable<T> { boolean check(T t); }                      // newfeatures/TradableLambda
    interface Quote { String quoteOfTheDay(); }                        // introducinglambdas/LambdaTasters
    interface Instrument<T> { String extract(T t); }
    interface Merger { Trade merge(Trade t1, Trade t2); }              // introducinglambdas/TradeMerger
    interface Greeting { String sayHello(String name); }               // introducinglambdas/GreetingExample

    @FunctionalInterface
    interface Finder {                                                 // newfeatures/Finder
        String find(String criteria);                                  // the single abstract method
        default String criteria() { return "Search criteria:"; }      // defaults don't count
    }

    interface Shape { }                                                // interfaces/IntersectionTypes
    @FunctionalInterface interface Ball { String bounce(); }

    static class SuperScope { String superName = "superVariableName"; }

    /** workingwithlambdas/LambdaThisStaticSuperAccess: this, super and statics inside a lambda. */
    static class ScopeChild extends SuperScope {
        private final String instanceName = "instanceVariableName";
        private static final String STATIC_NAME = "staticVariableName";
        Supplier<String> lexicalScope = () -> super.superName + "|" + this.instanceName + "|" + STATIC_NAME;
    }

    private final String defaultGreeting = "Howdy, ";                  // workingwithlambdas/CapturingLambda
    private final List<String> log = Collections.synchronizedList(new ArrayList<>());

    private void runErrands() { log.add("Running errands!"); }
    private String greet(String s) { return "Hello, " + s; }

    private boolean isRisky(Trade t) { return t.quantity() > 5_000_000 || riskIndicator() > 5; }
    private int riskIndicator() { return 5; }

    private Supplier<Object> lambdaThis() { return () -> this; }

    private Supplier<Object> anonymousThis() {
        return new Supplier<>() {
            @Override public Object get() { return this; }            // 'this' = the anonymous object
        };
    }

    public static void main(String[] args) throws Exception {
        LambdaBasicsDemo demo = new LambdaBasicsDemo();
        Trade apple = new Trade(1, "APPLE", 15_000_000, "NEW");

        Check.section("1. Anonymous class → lambda → method reference (Runnables)");
        Runnable anonymous = new Runnable() {
            @Override public void run() { demo.runErrands(); }
        };
        Runnable lambda = () -> demo.runErrands();
        Runnable methodRef = demo::runErrands;
        for (Runnable r : List.of(anonymous, lambda, methodRef)) {
            Thread t = new Thread(r);
            t.start();
            t.join();                                                  // join so the output order is fixed
        }
        Check.eq("all three styles ran the same body", demo.log, List.of("Running errands!", "Running errands!", "Running errands!"));
        Check.eq("anonymous class compiles to its own .class file", anonymous.getClass().isAnonymousClass(), true);
        Check.eq("lambda is NOT an anonymous class (hidden class)", lambda.getClass().isAnonymousClass(), false);

        Check.section("2. Custom functional interface vs Predicate (TradableLambda)");
        Tradable<Trade> bigTrade = t -> t.isBigTrade();
        Tradable<Trade> cancelled = t -> t.isCancelledTrade();
        Tradable<Trade> newOrUnknown = t -> {
            return t.status().equals("NEW") || t.status().equals("UNKNOWN");
        };
        Check.eq("Tradable: big trade (15M)", bigTrade.check(apple), true);
        Check.eq("Tradable: cancelled", cancelled.check(apple), false);
        Check.eq("Tradable: new or unknown (block body)", newOrUnknown.check(apple), true);
        Predicate<Trade> bigTradeP = Trade::isBigTrade;                // same job with the JDK type
        Check.eq("Predicate<Trade> replaces Tradable<Trade>", bigTradeP.test(apple), bigTrade.check(apple));
        Check.eq("…and adds and/or/negate for free", bigTradeP.and(Trade::isNew).negate().test(apple), false);

        Check.section("3. Lambda syntax forms (DissectingLambda, LambdaTasters)");
        Tradable<Trade> expression = (t) -> t.isCancelledTrade();
        Tradable<Trade> noParens = t -> t.isCancelledTrade();
        Tradable<Trade> typed = (Trade t) -> t.isCancelledTrade();
        Tradable<Trade> block = t -> { return t.isCancelledTrade(); };
        Tradable<Trade> viaMethodRef = demo::isRisky;
        Check.eq("expression / no-parens / typed / block give one answer",
                List.of(expression.check(apple), noParens.check(apple), typed.check(apple), block.check(apple)), List.of(false, false, false, false));
        Check.eq("isRisky via method reference (15M > 5M)", viaMethodRef.check(apple), true);
        Quote quote = () -> "Hello, Lambdas!";
        Instrument<Trade> instrument = t -> t.instrument();
        Merger merger = (t1, t2) -> new Trade(t1.id(), t1.instrument(), t1.quantity() + t2.quantity(), t1.status());
        Check.eq("no-arg lambda (Quote)", quote.quoteOfTheDay(), "Hello, Lambdas!");
        Check.eq("one-arg lambda (Instrument)", instrument.extract(apple), "APPLE");
        Check.eq("two-arg lambda (TradeMerger)", merger.merge(apple, apple).quantity(), 30_000_000);
        Greeting viaLambda = s -> demo.greet(s);
        Greeting viaRef = demo::greet;
        Check.eq("s -> greet(s) ≡ this::greet", viaLambda.sayHello("Ana").equals(viaRef.sayHello("Ana")), true);

        Check.section("4. A lambda that returns a value and throws (Examples: Callable)");
        List<String> steps = new ArrayList<>();
        Callable<Trade> createTrade = () -> {
            Trade t = new Trade(9, "GOOGLE", 2000, "OPEN");
            steps.add("encrypt");
            steps.add("persist");
            return t;
        };
        Check.eq("Callable returns the trade", createTrade.call().instrument(), "GOOGLE");
        Check.eq("…after running the block body", steps, List.of("encrypt", "persist"));

        Check.section("5. @FunctionalInterface with a default method (Finder)");
        Finder finder = s -> "result for " + s;
        Check.eq("lambda implements the one abstract method", finder.find("java"), "result for java");
        Check.eq("default method still available on the lambda", finder.criteria(), "Search criteria:");
        Check.eq("@FunctionalInterface is retained at runtime", Finder.class.isAnnotationPresent(FunctionalInterface.class), true);

        Check.section("6. Capturing variables (CapturingLambda, EffectivelyFinalLambda)");
        Greeting capturesField = name -> demo.defaultGreeting + name;
        Check.eq("lambda reads an instance field", capturesField.sayHello("Ravi"), "Howdy, Ravi");
        String mainName = "Main Name";                                 // effectively final: never reassigned
        Supplier<String> capturesLocal = () -> mainName;
        Check.eq("lambda captures an effectively final local", capturesLocal.get(), "Main Name");
        // int count = 0;  new Thread(() -> count++);   ← compile error: local must be effectively final
        int[] counter = {0};                                           // the 'holder' workaround (not thread-safe)
        Runnable inc = () -> counter[0]++;
        inc.run();
        inc.run();
        Check.eq("mutating through a captured array holder", counter[0], 2);
        // Supplier<String> bad = () -> { String mainName = "x"; return mainName; };  ← compile error:
        // a lambda body is in the SAME scope as the method, so it can't redeclare mainName (LambdaRedeclaringVariables)

        Check.section("7. 'this' in a lambda vs an anonymous class (LambdaAnonymousScope)");
        Check.eq("lambda: this == enclosing instance", demo.lambdaThis().get() == demo, true);
        Object anonSelf = demo.anonymousThis().get();
        Check.eq("anonymous class: this == the anonymous object", anonSelf != demo && anonSelf.getClass().isAnonymousClass(), true);
        Check.eq("super / this / static from a lambda (LambdaThisStaticSuperAccess)",
                new ScopeChild().lexicalScope.get(), "superVariableName|instanceVariableName|staticVariableName");

        Check.section("8. Intersection types & serializable lambdas (IntersectionTypes)");
        Ball plain = () -> "Bouncing..";
        Ball shaped = (Ball & Shape) () -> "Bouncing shape..";
        Ball serial = (Ball & Serializable) () -> "Bouncing serializable ball";
        Check.eq("cast adds a marker interface", shaped instanceof Shape, true);
        Check.eq("plain lambda is not Serializable", plain instanceof Serializable, false);
        Check.eq("(Ball & Serializable) survives a serialization round trip", roundTrip(serial).bounce(), "Bouncing serializable ball");
        Check.summary();
    }

    private static Ball roundTrip(Ball ball) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(ball); }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            return (Ball) in.readObject();
        }
    }
}
