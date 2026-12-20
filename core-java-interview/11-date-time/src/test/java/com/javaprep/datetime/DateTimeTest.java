package com.javaprep.datetime;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DateTimeTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-06-15T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void ageUsesInjectedClock() {
        assertEquals(26, DateTimeProblems.age(LocalDate.of(2000, 6, 15), clock));
        assertEquals(25, DateTimeProblems.age(LocalDate.of(2000, 6, 16), clock));
    }

    @Test
    void workingDaysSkipWeekendsAndHolidays() {
        LocalDate mon = LocalDate.of(2026, 12, 14);
        assertEquals(5L, DateTimeProblems.workingDays(mon, mon.plusDays(7), Set.of()));
        assertEquals(4L, DateTimeProblems.workingDays(mon, mon.plusDays(7), Set.of(mon.plusDays(2))));
    }

    @Test
    void businessHoursWithinOneDay() {
        assertEquals(LocalDateTime.of(2026, 12, 14, 12, 0), DateTimeProblems.addBusinessHours(LocalDateTime.of(2026, 12, 14, 8, 0), 3));
    }
}
