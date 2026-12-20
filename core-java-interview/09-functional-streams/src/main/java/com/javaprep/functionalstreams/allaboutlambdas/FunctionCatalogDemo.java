package com.javaprep.functionalstreams.allaboutlambdas;

import com.javaprep.common.Check;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Book;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Employee;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Manager;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Movie;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Patient;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Trade;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoublePredicate;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleToIntFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.IntSupplier;
import java.util.function.IntToLongFunction;
import java.util.function.IntUnaryOperator;
import java.util.function.LongConsumer;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;
import java.util.function.LongSupplier;
import java.util.function.LongToIntFunction;
import java.util.function.LongUnaryOperator;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * AllAboutLambdas, part 3: the java.util.function catalogue with the book's trades, movies,
 * employees and patients.
 *
 * <p>Ported from {@code functions} (Predicates, Functions, Consumers, Suppliers, RecurringFunctions)
 * and {@code specialisedfunctions} (BiFunctions, BiPredicates, BiConsumers, Primitives,
 * SpecialisedFunctions).
 */
public class FunctionCatalogDemo {

    // functions/RecurringFunctions: shapes the book saw repeated in every code base
    interface Tester<T> { boolean test(T t); }
    interface Producer<T> { T produce(int id); }
    interface Seeder { List<String> seed(String system); }

    static List<Integer> ids(List<Trade> trades) { return trades.stream().map(Trade::id).toList(); }

    public static void main(String[] args) {
        List<Trade> trades = SampleData.trades();

        Check.section("1. Predicate: test, and, or, negate, isEqual (Predicates)");
        Predicate<Trade> cancelled = Trade::isCancelledTrade;
        Predicate<Trade> big = Trade::isBigTrade;
        Predicate<Trade> isNew = Trade::isNew;
        Predicate<Trade> pending = Trade::isPending;
        Check.eq("cancelled.and(big)", ids(trades.stream().filter(cancelled.and(big)).toList()), List.of(2));
        Check.eq("isNew.or(pending)", ids(trades.stream().filter(isNew.or(pending)).toList()), List.of(3, 4));
        Check.eq("isNew.or(pending).and(big): left to right", ids(trades.stream().filter(isNew.or(pending).and(big)).toList()), List.of(3, 4));
        Check.eq("isNew.negate()", ids(trades.stream().filter(isNew.negate()).toList()), List.of(1, 2, 4));
        Predicate<Trade> sameAsGoog = Predicate.isEqual(new Trade(1, "GOOG", 200_000, "CANCEL"));
        Check.eq("Predicate.isEqual uses equals() (record equality)", trades.stream().anyMatch(sameAsGoog), true);
        Predicate<Employee> bonusEligible = e -> e.ratings() > 10;
        Check.eq("bonusEligible (ratings > 10)", SampleData.employees().stream().filter(bonusEligible).map(Employee::name).toList(),
                List.of("Harry Barry", "Ram Nivas"));
        Predicate<Patient> serious = Patient::isSerious;
        Check.eq("triage: serious factor 5 > 3", serious.test(new Patient(1, 5)), true);

        Check.section("2. Function: apply, andThen, compose, identity (Functions)");
        Function<String, Movie> movieFunction = Movie::new;
        Check.eq("String → Movie", movieFunction.apply("Mission Impossible").name(), "Mission Impossible");
        Function<Integer, Trade> tradeFinderLoop = id -> {             // the book's pre-streams version
            Trade found = null;
            for (Trade t : trades) if (t.id() == id) found = t;
            return found;
        };
        Function<Integer, Trade> tradeFinderStream = id -> trades.stream().filter(t -> t.id() == id).findFirst().orElseThrow();
        Check.eq("trade finder: loop ≡ stream", tradeFinderLoop.apply(3), tradeFinderStream.apply(3));
        Function<String, Book> bookFinder = Book::new;
        Function<Book, Integer> rankFinder = book -> 1;
        Check.eq("bookFinder.andThen(rankFinder)", bookFinder.andThen(rankFinder).apply("ISBN123"), 1);
        Check.eq("rankFinder.compose(bookFinder): same pipeline", rankFinder.compose(bookFinder).apply("ISBN123"), 1);
        Function<Integer, Integer> principalInterest = amount -> amount * 2;
        Function<Integer, Integer> factoredInterest = amount -> amount + 10;
        Check.eq("andThen: interest first, then factor → 10*2+10", principalInterest.andThen(factoredInterest).apply(10), 30);
        Check.eq("compose: factor first, then interest → (10+10)*2", principalInterest.compose(factoredInterest).apply(10), 40);
        Check.eq("Function.identity()", Function.<String>identity().apply("LAMBDAS"), "LAMBDAS");

        Check.section("3. Consumer: accept and chained andThen (Consumers)");
        List<String> audit = new ArrayList<>();
        Consumer<Movie> auditMovie = m -> audit.add("Auditing " + m.name());
        Consumer<Movie> persistMovie = m -> audit.add("Persisting " + m.name());
        Consumer<Movie> distributeMovie = m -> audit.add("Distributing " + m.name());
        auditMovie.andThen(persistMovie).andThen(distributeMovie).accept(new Movie("Mission Impossible"));
        Check.eq("chained consumers run in order", audit,
                List.of("Auditing Mission Impossible", "Persisting Mission Impossible", "Distributing Mission Impossible"));

        Check.section("4. Supplier: lazy factories (Suppliers)");
        Supplier<List<String>> drinksSupplier = () -> List.of("Orange Juice", "Pineapple", "Custard Apple");
        Check.eq("supplier produces on get()", drinksSupplier.get(), List.of("Orange Juice", "Pineapple", "Custard Apple"));
        Supplier<List<String>> fresh = ArrayList::new;
        Check.eq("constructor-ref supplier: a new object each call", fresh.get() != fresh.get(), true);

        Check.section("5. Two-argument functions (BiFunctions, BiPredicates, BiConsumers)");
        Manager sarah = new Manager("Sarah James");
        Employee harry = SampleData.employees().get(0);
        BiFunction<Employee, Manager, String> assistantIfMyManager =
                (emp, manager) -> emp.manager().equals(manager) ? manager.personalAssistant() : null;
        Check.eq("BiFunction (emp, manager) → assistant", assistantIfMyManager.apply(harry, sarah), "PA of Sarah James");
        Check.eq("BiFunction.andThen(Function)", assistantIfMyManager.andThen(String::length).apply(harry, sarah), 17);
        BiPredicate<Employee, Manager> reportsTo = (emp, manager) -> emp.manager().equals(manager);
        BiPredicate<Employee, Manager> isSenior = (emp, manager) -> emp.isSenior();
        Check.eq("BiPredicate and / or / negate",
                reportsTo.and(isSenior).test(harry, sarah) + "," + reportsTo.or(isSenior).test(harry, new Manager("X")) + "," + reportsTo.negate().test(harry, sarah),
                "true,true,false");
        BiPredicate<String, String> sameIgnoringCase = String::equalsIgnoreCase;
        Check.eq("BiPredicate from an unbound method ref", sameIgnoringCase.test("IBM", "ibm"), true);
        StringBuilder hr = new StringBuilder();
        BiConsumer<Employee, Integer> bonus = (e, pct) -> hr.append(e.name()).append(" bonus ").append(pct).append("%; ");
        BiConsumer<Employee, Integer> hike = (e, pct) -> hr.append(e.name()).append(" hike ").append(pct).append('%');
        bonus.andThen(hike).accept(harry, 15);
        Check.eq("BiConsumer.andThen gets the same two arguments", hr.toString(), "Harry Barry bonus 15%; Harry Barry hike 15%");

        Check.section("6. Operators: same input and output type (Primitives)");
        UnaryOperator<String> shout = String::toUpperCase;             // a Function<String, String>
        BinaryOperator<Integer> sumOfQuantities = Integer::sum;        // a BiFunction<Integer, Integer, Integer>
        Check.eq("UnaryOperator", shout.apply("ibm"), "IBM");
        Check.eq("BinaryOperator sum 30000 + 44000", sumOfQuantities.apply(30_000, 44_000), 74_000);
        BinaryOperator<Trade> bigger = BinaryOperator.maxBy(Comparator.comparingInt(Trade::quantity));
        Check.eq("BinaryOperator.maxBy as a reducer", trades.stream().reduce(bigger).orElseThrow().id(), 4);

        Check.section("7. Primitive specialisations: no boxing (SpecialisedFunctions)");
        IntPredicate even = x -> x % 2 == 0;
        DoublePredicate belowOne = x -> x * 0.01 < 1;
        LongPredicate belowTen = x -> x < 10;
        Check.eq("IntPredicate / DoublePredicate / LongPredicate", even.test(91) + "," + belowOne.test(50.0) + "," + belowTen.test(10L), "false,true,false");
        StringBuilder consumed = new StringBuilder();
        IntConsumer ic = x -> consumed.append("int ").append(x).append("; ");
        DoubleConsumer dc = x -> consumed.append("double ").append(x).append("; ");
        LongConsumer lc = x -> consumed.append("long ").append(x);
        ic.accept(10);
        dc.accept(20.50);
        lc.accept(100L);
        Check.eq("Int/Double/LongConsumer", consumed.toString(), "int 10; double 20.5; long 100");
        IntSupplier is = () -> 2;
        DoubleSupplier ds = () -> Math.PI;
        LongSupplier ls = () -> 100L;
        Check.eq("getAsInt / getAsDouble / getAsLong", is.getAsInt() + "," + ds.getAsDouble() + "," + ls.getAsLong(), "2,3.141592653589793,100");
        DoubleFunction<String> piText = d -> "PI is " + d;
        LongFunction<Patient> patientById = Patient::new;
        IntFunction<Trade> tradeById = id -> trades.get(id - 1);
        Check.eq("DoubleFunction / LongFunction / IntFunction", piText.apply(3.14) + "," + patientById.apply(10L).id() + "," + tradeById.apply(2).instrument(),
                "PI is 3.14,10,APPL");
        LongToIntFunction longToInt = Math::toIntExact;
        DoubleToIntFunction doubleToInt = d -> (int) Math.round(d);
        IntToLongFunction intToLong = id -> id * 1_000_000_000L;
        Check.eq("conversion functions", longToInt.applyAsInt(42L) + "," + doubleToInt.applyAsInt(2.6) + "," + intToLong.applyAsLong(5), "42,3,5000000000");
        DoubleUnaryOperator du = d -> d * 0.01;
        IntUnaryOperator iu = i -> i * 100;
        LongUnaryOperator lu = l -> l + l;
        Check.eq("Double/Int/LongUnaryOperator on 10", du.applyAsDouble(10) + "," + iu.applyAsInt(10) + "," + lu.applyAsLong(10), "0.1,1000,20");

        Check.section("8. Home-made interfaces vs the JDK ones (RecurringFunctions)");
        Tester<Trade> tester = Trade::isBigTrade;
        Predicate<Trade> jdk = Trade::isBigTrade;                      // same lambda, different target type
        Check.eq("Tester<T> ≡ Predicate<T>", tester.test(trades.get(2)), jdk.test(trades.get(2)));
        Producer<Trade> producer = tradeById::apply;
        Check.eq("Producer<T> ≡ IntFunction<T>", producer.produce(1), tradeById.apply(1));
        Seeder seeder = system -> List.of(system + ".url", system + ".user");
        Check.eq("Seeder ≡ Function<String, List<String>>", seeder.seed("db"), List.of("db.url", "db.user"));
        Check.summary();
    }
}
