package com.javaprep.functionalstreams.allaboutlambdas;

import com.javaprep.common.Check;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Actor;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Employee;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Movie;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Student;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Teacher;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Trade;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.DoubleStream;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;
import static java.util.stream.Collectors.toSet;

/**
 * AllAboutLambdas, part 5: creating streams, laziness, and every common operation the book covers,
 * with Optional at the end.
 *
 * <p>Ported from {@code introduction/Streaming}, {@code streams} (StreamsBasics, DissectingStreams),
 * {@code newfeatures/StreamsFeature}, {@code workingwithstreams} (CreatingStreams, IterationStrategy,
 * LazyAndEagerStreams, PrimitiveStreams) and {@code streamoperations} (StreamCommonOperations,
 * OptionalType). In the original, most calls in each main() were commented out; here they all run.
 */
public class StreamOperationsDemo {

    static List<Integer> ids(List<Trade> trades) { return trades.stream().map(Trade::id).toList(); }

    public static void main(String[] args) throws IOException {
        List<Trade> trades = SampleData.trades();
        List<Movie> movies = SampleData.movies();
        List<Employee> employees = SampleData.employees();

        Check.section("1. Loop vs stream vs parallel stream (StreamsBasics, Streaming)");
        List<Trade> loop = new ArrayList<>();
        for (Trade t : trades) if (t.quantity() > Trade.ONE_MILLION && t.isCancelledTrade()) loop.add(t);
        List<Trade> stream = trades.stream().filter(t -> t.quantity() > Trade.ONE_MILLION).filter(Trade::isCancelledTrade).collect(toList());
        List<Trade> parallel = trades.parallelStream().filter(t -> t.quantity() > Trade.ONE_MILLION).filter(Trade::isCancelledTrade).toList();
        Check.eq("pre-Java 8 loop: large AND cancelled", ids(loop), List.of(2));
        Check.eq("stream gives the same result", stream, loop);
        Check.eq("parallel stream gives the same result", parallel, loop);
        Check.eq("large IBM trades in parallel", ids(trades.parallelStream().filter(Trade::isBigTrade).filter(t -> t.instrument().equals("IBM")).toList()), List.of(3, 4));

        Check.section("2. External vs internal iteration (IterationStrategy, DissectingStreams)");
        List<String> external = new ArrayList<>();
        for (Movie m : movies) if (m.classic()) external.add(m.name());
        Check.eq("external iteration: you write the loop", external, List.of("Fiddler On The Roof", "Sound of Music", "Ben-Hur"));
        Check.eq("internal: parallelStream().limit(2) keeps encounter order with toList()",
                movies.parallelStream().filter(Movie::classic).map(Movie::name).limit(2).toList(), List.of("Fiddler On The Roof", "Sound of Music"));
        Check.eq("Spielberg movies (filter + map)", movies.stream().filter(m -> m.director().equals("Steven Spielberg")).map(Movie::name).toList(),
                List.of("Jurassic Park", "ET", "Saving Private Ryan", "Catch Me If You Can"));

        Check.section("3. Creating streams (CreatingStreams)");
        Check.eq("Stream.empty().count()", Stream.<Movie>empty().count(), 0L);
        Check.eq("Stream.of(values)", Stream.of("Gods Must Be Crazy", "Fiddler On The Roof", "Ben-Hur").count(), 3L);
        String[] namesArray = {"Gods Must Be Crazy", "Fiddler On The Roof"};
        Check.eq("Stream.of(array) streams the elements", Stream.of(namesArray).count(), 2L);
        List<String> namesList = List.of("The Sound of Music", "Gone with the Wind");
        Check.eq("Stream.of(list) is a Stream<List> of ONE element", Stream.of(namesList).count(), 1L);
        Check.eq("…use list.stream() instead", namesList.stream().count(), 2L);
        Random rand = new Random(42);
        List<Integer> randoms = Stream.generate(() -> rand.nextInt(100)).limit(5).toList();   // infinite → limit
        Check.eq("Stream.generate(...).limit(5)", randoms.size() == 5 && randoms.stream().allMatch(i -> i >= 0 && i < 100), true);
        Check.eq("Stream.iterate(1, i -> i + 1).limit(5)", Stream.iterate(1, i -> i + 1).limit(5).toList(), List.of(1, 2, 3, 4, 5));
        Check.eq("Java 9 iterate(seed, hasNext, next)", Stream.iterate(1, i -> i <= 16, i -> i * 2).toList(), List.of(1, 2, 4, 8, 16));
        Path dir = Files.createTempDirectory("allaboutlambdas");
        Path file = Files.writeString(dir.resolve("tmp.txt"), "line one\nline two\nline three\n");
        try (Stream<String> lines = Files.lines(file)) {               // I/O streams must be closed
            Check.eq("Files.lines (try-with-resources)", lines.filter(l -> l.startsWith("line t")).toList(), List.of("line two", "line three"));
        }
        try (Stream<Path> found = Files.find(dir, Integer.MAX_VALUE, (p, attrs) -> attrs.isRegularFile())) {
            Check.eq("Files.find with a BiPredicate<Path, BasicFileAttributes>", found.count(), 1L);
        }
        Files.delete(file);
        Files.delete(dir);

        Check.section("4. Lazy intermediate vs eager terminal operations (LazyAndEagerStreams)");
        List<String> events = new ArrayList<>();
        Stream<Movie> pipeline = movies.stream().filter(m -> { events.add("filter " + m.name()); return m.classic(); }).limit(2);
        Check.eq("no terminal operation: filter never ran", events.size(), 0);
        pipeline.forEach(m -> events.add("print " + m.name()));
        Check.eq("terminal op pulls elements one at a time; limit(2) stops early", events, List.of(
                "filter Gods Must Be Crazy", "filter Fiddler On The Roof", "print Fiddler On The Roof",
                "filter Sound of Music", "print Sound of Music"));
        Stream<String> once = Stream.of("a");
        once.count();
        Check.throwsEx("a stream can be consumed only once", IllegalStateException.class, once::count);

        Check.section("5. filter and map (StreamCommonOperations)");
        Check.eq("executives", employees.stream().filter(Employee::isExecutive).map(Employee::name).toList(),
                List.of("Harry Barry", "Ram Nivas", "John Bhaijan"));
        Check.eq("chained filters: Marketing + executive + senior",
                employees.stream().filter(e -> e.department().equals("Marketing")).filter(Employee::isExecutive).filter(Employee::isSenior).map(Employee::name).toList(),
                List.of("John Bhaijan"));
        Check.eq("map(name).map(toUpperCase)", employees.stream().map(Employee::name).map(String::toUpperCase).limit(2).toList(), List.of("HARRY BARRY", "HASRO BIKO"));

        Check.section("6. map vs flatMap (StreamCommonOperations)");
        List<Movie> cast = SampleData.moviesWithActors();
        List<List<Actor>> nested = cast.stream().map(Movie::actors).toList();
        Check.eq("map(Movie::actors) → Stream<List<Actor>>", nested.size(), 2);
        Check.eq("flatMap(m -> m.actors().stream()) → Stream<Actor>", cast.stream().flatMap(m -> m.actors().stream()).map(Actor::name).toList(),
                List.of("Julie Andrews", "Christopher Plummer", "Sam Neil", "Jeff Goldblum"));
        Stream<List<String>> genres = Stream.of(
                Arrays.asList("Mission Impossible", "Sky Fall"),
                Arrays.asList("Johnny English", "Gods Must Be Crazy"),
                Arrays.asList("Bourne Identity", "The Ghost Writer", "Clear and Present Danger"));
        Check.eq("flattening three genre lists", genres.flatMap(List::stream).count(), 7L);

        Check.section("7. Collecting: toList, toSet, toMap (StreamCommonOperations)");
        Check.eq("collect(toList()) big trades", ids(trades.stream().filter(Trade::isBigTrade).collect(toList())), List.of(2, 3, 4));
        Set<String> instruments = trades.stream().map(Trade::instrument).collect(toSet());
        Check.eq("collect(toSet()) removes duplicates (IBM twice)", instruments.size(), 3);
        Map<String, List<Actor>> movieActors = cast.stream().collect(toMap(Movie::name, Movie::actors, (a, b) -> a, TreeMap::new));
        Check.eq("toMap(name, actors) into a TreeMap", movieActors.toString(), "{Jurassic Park=[Sam Neil, Jeff Goldblum], Sound Of Music=[Julie Andrews, Christopher Plummer]}");

        Check.section("8. distinct, limit, skip (StreamCommonOperations)");
        List<String> names = employees.stream().map(Employee::name).toList();
        Check.eq("6 names, Kirk Carlos twice", names.size(), 6);
        Check.eq("distinct()", employees.stream().map(Employee::name).distinct().count(), 5L);
        Check.eq("limit(3)", employees.stream().map(Employee::name).limit(3).toList(), List.of("Harry Barry", "Hasro Biko", "Ram Nivas"));
        Check.eq("skip(2) then names", employees.stream().skip(2).map(Employee::name).distinct().toList(), List.of("Ram Nivas", "John Bhaijan", "Kirk Carlos"));

        Check.section("9. Finding and matching (StreamCommonOperations)");
        Check.eq("findFirst big trade", trades.stream().filter(Trade::isBigTrade).findFirst().map(Trade::id), Optional.of(2));
        Check.eq("findAny big trade (any of 2,3,4 is valid)", trades.stream().filter(Trade::isBigTrade).findAny().map(Trade::isBigTrade), Optional.of(true));
        Check.eq("anyMatch(status == \"CANCELLED\"): BOOK BUG, data says CANCEL", trades.stream().anyMatch(t -> t.status().equals("CANCELLED")), false);
        Check.eq("anyMatch(Trade::isCancelledTrade)", trades.stream().anyMatch(Trade::isCancelledTrade), true);
        Check.eq("allMatch(instrument == IBM)", trades.stream().allMatch(t -> t.instrument().equals("IBM")), false);
        Check.eq("noneMatch(Trade::isCancelledTrade)", trades.stream().noneMatch(Trade::isCancelledTrade), false);
        Check.eq("allMatch on an EMPTY stream is true", Stream.<Trade>empty().allMatch(Trade::isBigTrade), true);

        Check.section("10. reduce (StreamCommonOperations)");
        Check.eq("map(quantity).reduce((a,b) -> a+b)", trades.stream().map(Trade::quantity).reduce((a, b) -> a + b), Optional.of(9_200_000));
        OptionalInt unboxed = trades.stream().mapToInt(Trade::quantity).reduce(Integer::sum);
        Check.eq("mapToInt(...).reduce → OptionalInt (no boxing)", unboxed.getAsInt(), 9_200_000);
        Check.eq("reduce without a seed → Optional", trades.stream().map(Trade::instrument).reduce((a, b) -> a + "," + b), Optional.of("GOOG,APPL,IBM,IBM"));
        Check.eq("reduce(10, sum) over 11,13,12,15: the seed is added once", Stream.of(11, 13, 12, 15).reduce(10, Integer::sum), 61);
        Check.eq("reduce on an empty stream → Optional.empty", Stream.<Integer>empty().reduce(Integer::sum), Optional.empty());

        Check.section("11. Primitive streams (PrimitiveStreams)");
        Check.eq("IntStream.of(10..50).sum()", IntStream.of(10, 20, 30, 40, 50).sum(), 150);
        Check.eq("DoubleStream.of(...).max()", DoubleStream.of(2.4, 4.2, 6.3, 8.5, 10.1).max().getAsDouble(), 10.1);
        Check.eq("boxed reduce == primitive sum", trades.stream().map(Trade::quantity).reduce(Integer::sum).orElse(0),
                trades.stream().mapToInt(Trade::quantity).sum());

        Check.section("12. Optional (OptionalType)");
        Optional<Integer> totalAttendees = Stream.of(22, 10, 13, 9).reduce(Integer::sum);
        Check.eq("sum of attendees", totalAttendees.orElse(0), 54);
        Check.eq("no attendees → empty Optional", Stream.<Integer>empty().reduce(Integer::sum).isPresent(), false);
        Student john = new Student("John Lingham", new Teacher("Prof. Pandit"));
        Student nobody = null;
        Check.eq("Optional.ofNullable(null) → empty", Optional.ofNullable(nobody), Optional.empty());
        Check.throwsEx("Optional.of(null) throws NPE", NullPointerException.class, () -> Optional.of(nobody));
        Check.throwsEx("get() on empty throws NoSuchElementException", NoSuchElementException.class, () -> Optional.ofNullable(nobody).get());
        Student defaultStudent = new Student("Default John", null);
        Check.eq("orElse(default).name()", Optional.ofNullable(nobody).orElse(defaultStudent).name(), "Default John");
        Check.throwsEx("orElseThrow(IllegalArgumentException::new)", IllegalArgumentException.class,
                () -> Optional.ofNullable(nobody).orElseThrow(IllegalArgumentException::new));
        Check.eq("filter(hasTeacher)", Optional.of(john).filter(Student::hasTeacher).isPresent(), true);
        Check.eq("map(name)", Optional.of(john).map(Student::name), Optional.of("John Lingham"));
        Check.eq("map(teacher).map(name), null-safe chain", Optional.of(defaultStudent).map(Student::teacher).map(Teacher::name).orElse("no teacher"), "no teacher");
        List<String> calls = new ArrayList<>();
        Optional.of(john).orElse(make(calls, "orElse"));
        Optional.of(john).orElseGet(() -> make(calls, "orElseGet"));
        Check.eq("orElse evaluates its argument eagerly, orElseGet lazily", calls, List.of("orElse"));
        Check.summary();
    }

    private static Student make(List<String> calls, String who) {
        calls.add(who);
        return new Student("fallback", null);
    }
}
