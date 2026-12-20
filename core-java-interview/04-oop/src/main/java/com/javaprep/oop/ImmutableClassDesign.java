package com.javaprep.oop;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * Interview task: "Design an immutable Employee class." Shows the broken version, the classic correct version,
 * and the modern record version, with tests that try to mutate each one.
 */
public class ImmutableClassDesign {

    /** BROKEN: looks immutable (final fields, no setters) but leaks mutable state. */
    static final class LeakyEmployee {
        private final String name;
        private final Date joined;
        private final List<String> skills;
        LeakyEmployee(String name, Date joined, List<String> skills) { this.name = name; this.joined = joined; this.skills = skills; }
        Date joined() { return joined; }
        List<String> skills() { return skills; }
    }

    /** CORRECT (classic): final class, private final fields, defensive copies in and out, no setters. */
    public static final class Employee {
        private final String name;
        private final Date joined;                    // legacy mutable type kept on purpose to show the copies
        private final List<String> skills;
        private final Map<String, Integer> ratings;

        public Employee(String name, Date joined, List<String> skills, Map<String, Integer> ratings) {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("name required");
            this.name = name;
            this.joined = new Date(joined.getTime());  // copy IN
            this.skills = List.copyOf(skills);          // immutable copy IN (also rejects nulls)
            this.ratings = Map.copyOf(ratings);
        }
        public String name() { return name; }
        public Date joined() { return new Date(joined.getTime()); }   // copy OUT
        public List<String> skills() { return skills; }               // already unmodifiable
        public Map<String, Integer> ratings() { return ratings; }
        /** "Withers" return a new object instead of mutating. */
        public Employee withSkill(String skill) {
            List<String> more = new ArrayList<>(skills);
            more.add(skill);
            return new Employee(name, joined, more, ratings);
        }
    }

    /** MODERN: a record with a compact constructor doing the defensive copies. */
    public record EmployeeRecord(String name, java.time.LocalDate joined, List<String> skills) {
        public EmployeeRecord {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("name required");
            skills = List.copyOf(skills);             // LocalDate is already immutable
        }
    }

    public static void main(String[] args) {
        Check.section("1. The leaky version");
        Date d = new Date(0);
        List<String> skills = new ArrayList<>(List.of("java"));
        LeakyEmployee leaky = new LeakyEmployee("Ravi", d, skills);
        skills.add("hacked-via-constructor-arg");
        leaky.joined().setTime(999_999_999_999L);
        Check.eq("skills changed from outside", leaky.skills().size(), 2);
        Check.that("joined date changed through the getter", leaky.joined().getTime() == 999_999_999_999L);

        Check.section("2. The correct classic version");
        Date d2 = new Date(0);
        List<String> s2 = new ArrayList<>(List.of("java"));
        Employee e = new Employee("Ravi", d2, s2, Map.of("q1", 5));
        s2.add("nope");
        d2.setTime(123);
        e.joined().setTime(456);
        Check.eq("skills unaffected by the caller's list", e.skills(), List.of("java"));
        Check.eq("joined unaffected (copy in + copy out)", e.joined().getTime(), 0L);
        Check.throwsEx("skills().add(...)", UnsupportedOperationException.class, () -> e.skills().add("x"));
        Check.throwsEx("ratings().put(...)", UnsupportedOperationException.class, () -> e.ratings().put("q2", 1));
        Employee e2 = e.withSkill("kotlin");
        Check.eq("withSkill returns a new object; original unchanged", e.skills() + " / " + e2.skills(), "[java] / [java, kotlin]");
        Check.throwsEx("validation in the constructor", IllegalArgumentException.class, () -> new Employee(" ", d2, List.of(), Map.of()));

        Check.section("3. The record version");
        List<String> s3 = new ArrayList<>(List.of("spring"));
        EmployeeRecord r = new EmployeeRecord("Anu", java.time.LocalDate.of(2020, 1, 1), s3);
        s3.clear();
        Check.eq("compact constructor copied the list", r.skills(), List.of("spring"));
        Check.eq("records get equals/hashCode/toString", r, new EmployeeRecord("Anu", java.time.LocalDate.of(2020, 1, 1), List.of("spring")));
        Check.eq("toString", r.toString(), "EmployeeRecord[name=Anu, joined=2020-01-01, skills=[spring]]");
        Check.summary();
    }
}
