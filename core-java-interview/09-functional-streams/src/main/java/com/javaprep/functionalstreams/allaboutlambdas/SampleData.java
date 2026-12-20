package com.javaprep.functionalstreams.allaboutlambdas;

import com.javaprep.functionalstreams.allaboutlambdas.domain.Actor;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Employee;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Manager;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Movie;
import com.javaprep.functionalstreams.allaboutlambdas.domain.Trade;

import java.util.List;
import java.util.stream.IntStream;

/**
 * The book's test data (TradeUtil, MovieUtil and EmployeeUtil merged), unchanged so the
 * results match the original examples. All lists are immutable.
 */
public final class SampleData {
    private SampleData() { }

    static final Manager SARAH = new Manager("Sarah James");
    static final Manager ELIZABETH = new Manager("Elizabeth Williamson");

    /** GOOG 200k CANCEL, APPL 2M CANCEL, IBM 3M NEW, IBM 4M PENDING. */
    public static List<Trade> trades() {
        return List.of(
                new Trade(1, "GOOG", 200_000, "CANCEL"),
                new Trade(2, "APPL", 2_000_000, "CANCEL"),
                new Trade(3, "IBM", 3_000_000, "NEW"),
                new Trade(4, "IBM", 4_000_000, "PENDING"));
    }

    /** {@code size} small NEW trades, used for the serial vs parallel timing example. */
    public static List<Trade> trades(int size) {
        return IntStream.range(0, size).mapToObj(i -> new Trade(i, "ISSUER " + i, i + 1000, "NEW")).toList();
    }

    /** Three classics and four Spielberg movies. */
    public static List<Movie> movies() {
        return List.of(
                new Movie("Gods Must Be Crazy", false, ""),
                new Movie("Fiddler On The Roof", true, ""),
                new Movie("Sound of Music", true, ""),
                new Movie("Ben-Hur", true, ""),
                new Movie("Jurassic Park", false, "Steven Spielberg"),
                new Movie("ET", false, "Steven Spielberg"),
                new Movie("Saving Private Ryan", false, "Steven Spielberg"),
                new Movie("Catch Me If You Can", false, "Steven Spielberg"));
    }

    /** Two movies with their casts, for map vs flatMap. */
    public static List<Movie> moviesWithActors() {
        return List.of(
                new Movie("Sound Of Music", List.of(new Actor("Julie Andrews"), new Actor("Christopher Plummer"))),
                new Movie("Jurassic Park", List.of(new Actor("Sam Neil"), new Actor("Jeff Goldblum"))));
    }

    /**
     * Employees without cities. "Kirk Carlos" is in the list twice on purpose (the original
     * EmployeeUtil added him twice), which makes {@code distinct()} visible.
     */
    public static List<Employee> employees() {
        Employee kirk = new Employee(4, "Kirk Carlos", "Marketing", null, false, false, 10, ELIZABETH);
        return List.of(
                new Employee(0, "Harry Barry", "Finance", null, true, true, 12, SARAH),
                new Employee(1, "Hasro Biko", "IT", null, false, true, 8, ELIZABETH),
                new Employee(2, "Ram Nivas", "Strategy", null, true, false, 11, SARAH),
                new Employee(3, "John Bhaijan", "Marketing", null, true, true, 10, ELIZABETH),
                kirk,
                kirk);
    }

    /** Employees with cities, for groupingBy and partitioningBy. */
    public static List<Employee> detailedEmployees() {
        return List.of(
                new Employee(0, "Harry Barry", "Finance", "London", true, true, 10, SARAH),
                new Employee(1, "Hasro Biko", "IT", "New York", false, false, 10, ELIZABETH),
                new Employee(2, "Ram Nivas", "Strategy", "London", true, true, 10, SARAH),
                new Employee(3, "John Bhaijan", "Marketing", "Hyderabad", true, true, 10, ELIZABETH),
                new Employee(4, "Kirk Carlos", "Marketing", "New York", false, true, 10, ELIZABETH));
    }
}
