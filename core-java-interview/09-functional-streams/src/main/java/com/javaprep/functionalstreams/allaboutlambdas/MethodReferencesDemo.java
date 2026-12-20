package com.javaprep.functionalstreams.allaboutlambdas;

import com.javaprep.common.Check;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Movie;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Trade;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * AllAboutLambdas, part 4: the four kinds of method reference plus array constructor references.
 *
 * <p>Ported from {@code advancedlambdas} (References, ReferenceUtil, Employee, ArrayReferences).
 */
public class MethodReferencesDemo {

    interface MovieChecker { boolean check(int movieId); }

    /** advancedlambdas/ReferenceUtil. */
    static class ReferenceUtil {
        boolean isClassic(int movieId) { return movieId < 1000; }                        // instance method
        static boolean isHorror(int movieId) { return movieId > 10_000 && movieId < 20_000; }  // static method
    }

    /** advancedlambdas/Employee: two constructors, and the target type picks one. */
    static class Emp {
        final int id;
        final String name;
        Emp(int id) { this(id, "unnamed"); }
        Emp(int id, String name) { this.id = id; this.name = name; }
    }
    interface EmployeeById { Emp create(int id); }
    interface EmployeeByName { Emp create(int id, String name); }

    /** advancedlambdas/ArrayReferences. */
    interface StringArray { String[] create(int size); }
    interface TradeArray { Trade[] create(int size); }

    private String greet(String s) { return "Hello, " + s; }

    public static void main(String[] args) {
        ReferenceUtil util = new ReferenceUtil();

        Check.section("1. Static method reference  Class::staticMethod");
        MovieChecker horrorLambda = id -> ReferenceUtil.isHorror(id);
        MovieChecker horrorRef = ReferenceUtil::isHorror;
        Check.eq("lambda ≡ ReferenceUtil::isHorror (15000)", horrorLambda.check(15_000) == horrorRef.check(15_000) && horrorRef.check(15_000), true);
        Function<String, Integer> parse = Integer::parseInt;
        Check.eq("Integer::parseInt", parse.apply("42"), 42);

        Check.section("2. Bound instance method reference  object::method");
        MovieChecker classicLambda = id -> util.isClassic(id);
        MovieChecker classicRef = util::isClassic;
        Check.eq("util::isClassic (500 < 1000)", classicLambda.check(500) && classicRef.check(500), true);
        MethodReferencesDemo self = new MethodReferencesDemo();
        Function<String, String> greeting = self::greet;               // this::greet inside an instance method
        Check.eq("this::greet style", greeting.apply("Ana"), "Hello, Ana");
        String prefix = "pre-";
        Function<String, String> concat = prefix::concat;
        Check.eq("bound to a captured String", concat.apply("fix"), "pre-fix");

        Check.section("3. Unbound instance method reference  Class::instanceMethod");
        Function<Trade, Boolean> bigTrade = Trade::isBigTrade;         // first parameter becomes the receiver
        Check.eq("Trade::isBigTrade on a Trade argument", bigTrade.apply(SampleData.trades().get(2)), true);
        BiFunction<String, String, Integer> cmp = String::compareToIgnoreCase;   // (a, b) -> a.compareToIgnoreCase(b)
        Check.eq("String::compareToIgnoreCase with two args", cmp.apply("IBM", "ibm"), 0);
        Check.eq("Movie::name in a stream", SampleData.movies().stream().filter(Movie::classic).map(Movie::name).toList(),
                List.of("Fiddler On The Roof", "Sound of Music", "Ben-Hur"));
        Check.eq("Comparator.comparing(Trade::quantity).reversed()",
                SampleData.trades().stream().sorted(Comparator.comparing(Trade::quantity).reversed()).map(Trade::id).toList(), List.of(4, 3, 2, 1));

        Check.section("4. Constructor reference  Class::new (advancedlambdas/Employee)");
        EmployeeById byId = Emp::new;                                  // picks Emp(int)
        EmployeeByName byName = Emp::new;                              // same text, picks Emp(int, String)
        Check.eq("Emp::new → Emp(int)", byId.create(7).name, "unnamed");
        Check.eq("Emp::new → Emp(int, String)", byName.create(8, "Ravi").name, "Ravi");
        Supplier<StringBuilder> sb = StringBuilder::new;
        Check.eq("Supplier from a no-arg constructor", sb.get().append("x").toString(), "x");

        Check.section("5. Array constructor reference  Type[]::new (ArrayReferences)");
        StringArray lambdaArray = size -> new String[size];
        StringArray refArray = String[]::new;
        TradeArray trades = Trade[]::new;
        Check.eq("size -> new String[size] ≡ String[]::new", lambdaArray.create(3).length == refArray.create(3).length, true);
        Check.eq("Trade[]::new", trades.create(5).length, 5);
        String[] names = SampleData.movies().stream().map(Movie::name).limit(2).toArray(String[]::new);
        Check.eq("stream.toArray(String[]::new) gives a typed array", names, new String[]{"Gods Must Be Crazy", "Fiddler On The Roof"});
        IntFunction<int[]> ints = int[]::new;
        Check.eq("int[]::new", Arrays.toString(ints.apply(2)), "[0, 0]");

        Check.section("6. Gotcha: a bound receiver is evaluated when the reference is created");
        ReferenceUtil missing = null;
        Check.throwsEx("missing::isClassic throws NPE at creation", NullPointerException.class, () -> {
            MovieChecker ref = missing::isClassic;
            return ref;
        });
        MovieChecker lazy = id -> missing.isClassic(id);               // the lambda only fails when called
        Check.eq("the equivalent lambda is created fine", lazy != null, true);
        Check.throwsEx("…and throws NPE only when invoked", NullPointerException.class, () -> lazy.check(1));
        Check.summary();
    }
}
