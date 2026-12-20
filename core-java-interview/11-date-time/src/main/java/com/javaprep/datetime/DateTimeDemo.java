package com.javaprep.datetime;

import com.javaprep.common.Check;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Month;
import java.time.OffsetDateTime;
import java.time.Period;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** java.time: immutability, arithmetic, Period vs Duration, zones and DST gaps/overlaps, formatting traps, legacy interop. */
public class DateTimeDemo {

    public static void main(String[] args) throws Exception {
        Check.section("1. Immutability and arithmetic");
        LocalDate d = LocalDate.of(2024, Month.JANUARY, 31);
        d.plusDays(10);
        Check.eq("plusDays result discarded → d unchanged", d.toString(), "2024-01-31");
        Check.eq("Jan 31 + 1 month (leap year) clamps", d.plusMonths(1).toString(), "2024-02-29");
        Check.eq("Jan 31 2023 + 1 month", LocalDate.of(2023, 1, 31).plusMonths(1).toString(), "2023-02-28");
        Check.eq("day of week of 2024-02-01", d.plusDays(1).getDayOfWeek(), DayOfWeek.THURSDAY);
        Check.eq("last day of month adjuster", LocalDate.of(2026, 2, 10).with(TemporalAdjusters.lastDayOfMonth()).toString(), "2026-02-28");
        Check.eq("next Monday after 2026-12-20 (a Sunday)", LocalDate.of(2026, 12, 20).with(TemporalAdjusters.next(DayOfWeek.MONDAY)).toString(), "2026-12-21");
        Check.eq("isLeapYear 1900 / 2000", LocalDate.of(1900, 1, 1).isLeapYear() + "/" + LocalDate.of(2000, 1, 1).isLeapYear(), "false/true");
        Check.eq("datesUntil count (Jan 2026)", LocalDate.of(2026, 1, 1).datesUntil(LocalDate.of(2026, 2, 1)).count(), 31L);
        Check.eq("YearMonth.of(2024, 2).lengthOfMonth()", YearMonth.of(2024, 2).lengthOfMonth(), 29);
        Check.eq("LocalTime wraps around midnight", LocalTime.of(23, 30).plusHours(2).toString(), "01:30");

        Check.section("2. Period vs Duration, between");
        LocalDate birth = LocalDate.of(1990, 8, 15), today = LocalDate.of(2026, 12, 20);
        Period age = Period.between(birth, today);
        Check.eq("Period.between → years/months/days", age.getYears() + "y " + age.getMonths() + "m " + age.getDays() + "d", "36y 4m 5d");
        Check.eq("ChronoUnit.DAYS.between", ChronoUnit.DAYS.between(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31)), 364L);
        Check.eq("Duration of 90 minutes", Duration.ofMinutes(90).toString(), "PT1H30M");
        Check.eq("Period.of(1, 2, 3)", Period.of(1, 2, 3).toString(), "P1Y2M3D");
        Check.eq("Period.ofDays(30) normalises nothing", Period.ofDays(30).toTotalMonths(), 0L);

        Check.section("3. Zones and DST");
        ZoneId ny = ZoneId.of("America/New_York"), india = ZoneId.of("Asia/Kolkata");
        ZonedDateTime meeting = ZonedDateTime.of(2026, 7, 1, 9, 0, 0, 0, ny);
        Check.eq("withZoneSameInstant (same moment)", meeting.withZoneSameInstant(india).toLocalTime().toString(), "18:30");
        Check.eq("withZoneSameLocal (same wall clock)", meeting.withZoneSameLocal(india).toLocalTime().toString(), "09:00");
        ZonedDateTime gap = ZonedDateTime.of(LocalDateTime.of(2026, 3, 8, 2, 30), ny);    // spring forward: 02:30 doesn't exist
        Check.eq("DST gap: 02:30 is shifted to 03:30", gap.toLocalTime().toString(), "03:30");
        ZonedDateTime overlap = ZonedDateTime.of(LocalDateTime.of(2026, 11, 1, 1, 30), ny); // fall back: 01:30 twice
        Check.eq("DST overlap: earlier offset by default", overlap.getOffset().toString(), "-04:00");
        Check.eq("withLaterOffsetAtOverlap()", overlap.withLaterOffsetAtOverlap().getOffset().toString(), "-05:00");
        ZonedDateTime beforeSpring = ZonedDateTime.of(LocalDateTime.of(2026, 3, 7, 12, 0), ny);
        Check.eq("plus Period.ofDays(1) keeps wall time across DST", beforeSpring.plus(Period.ofDays(1)).toLocalTime().toString(), "12:00");
        Check.eq("plus Duration.ofDays(1) adds 24h → wall time shifts", beforeSpring.plus(Duration.ofDays(1)).toLocalTime().toString(), "13:00");
        Check.eq("hours in the spring-forward day", Duration.between(ZonedDateTime.of(LocalDate.of(2026, 3, 8).atStartOfDay(), ny), ZonedDateTime.of(LocalDate.of(2026, 3, 9).atStartOfDay(), ny)).toHours(), 23L);
        Check.eq("Instant is UTC", Instant.parse("2026-12-20T04:30:00Z").atZone(india).toLocalDateTime().toString(), "2026-12-20T10:00");
        Check.eq("OffsetDateTime keeps a fixed offset", OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.ofHoursMinutes(5, 30)).toString(), "2026-01-01T00:00+05:30");

        Check.section("4. Formatting and parsing");
        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm", Locale.ENGLISH);
        Check.eq("format", LocalDateTime.of(2026, 12, 20, 9, 5).format(f), "20-Dec-2026 09:05");
        Check.eq("parse with a pattern", LocalDate.parse("20/12/2026", DateTimeFormatter.ofPattern("dd/MM/yyyy")).toString(), "2026-12-20");
        Check.eq("yyyy vs YYYY on 2024-12-30 (week-based year!)", LocalDate.of(2024, 12, 30).format(DateTimeFormatter.ofPattern("yyyy")) + " vs " + LocalDate.of(2024, 12, 30).format(DateTimeFormatter.ofPattern("YYYY", Locale.US)), "2024 vs 2025");
        Check.throwsEx("parse invalid date 2026-02-30", DateTimeParseException.class, () -> LocalDate.parse("2026-02-30"));
        Check.eq("ISO format is the default toString", Instant.ofEpochSecond(0).toString(), "1970-01-01T00:00:00Z");

        Check.section("5. SimpleDateFormat is NOT thread-safe");
        SimpleDateFormat shared = new SimpleDateFormat("yyyy-MM-dd");
        shared.setTimeZone(TimeZone.getTimeZone("UTC"));
        List<String> inputs = List.of("2020-01-15", "2021-06-30", "1999-12-31", "2010-07-04");
        Set<String> wrong = Collections.synchronizedSet(new HashSet<>());
        ExecutorService pool = Executors.newFixedThreadPool(4);
        for (int i = 0; i < 4_000; i++) {
            String in = inputs.get(i % inputs.size());
            pool.submit(() -> {
                try { String out = shared.format(shared.parse(in)); if (!out.equals(in)) wrong.add(in + "→" + out); }
                catch (ParseException | RuntimeException e) { wrong.add("exception " + e.getClass().getSimpleName()); }
            });
        }
        pool.shutdown();
        pool.awaitTermination(30, TimeUnit.SECONDS);
        Check.show("corrupted results from a shared SimpleDateFormat", wrong.isEmpty() ? "none this run (race is timing-dependent)" : wrong.size() + " distinct errors, e.g. " + wrong.iterator().next());
        DateTimeFormatter iso = DateTimeFormatter.ISO_LOCAL_DATE;
        List<String> safeOut = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool2 = Executors.newFixedThreadPool(4);
        for (int i = 0; i < 4_000; i++) { String in = inputs.get(i % 4); pool2.submit(() -> { if (!LocalDate.parse(in, iso).format(iso).equals(in)) safeOut.add(in); }); }
        pool2.shutdown();
        pool2.awaitTermination(30, TimeUnit.SECONDS);
        Check.eq("shared DateTimeFormatter: zero errors", safeOut.size(), 0);

        Check.section("6. Legacy interop and Clock");
        Date legacy = Date.from(Instant.parse("2026-01-01T00:00:00Z"));
        Check.eq("Date ↔ Instant", legacy.toInstant().toString(), "2026-01-01T00:00:00Z");
        Check.eq("java.sql.Date.valueOf(LocalDate)", java.sql.Date.valueOf(LocalDate.of(2026, 5, 1)).toLocalDate().toString(), "2026-05-01");
        Clock fixed = Clock.fixed(Instant.parse("2026-12-20T00:00:00Z"), ZoneOffset.UTC);
        Check.eq("LocalDate.now(fixedClock) — testable 'now'", LocalDate.now(fixed).toString(), "2026-12-20");
        Clock later = Clock.offset(fixed, Duration.ofHours(30));
        Check.eq("Clock.offset for time travel in tests", LocalDate.now(later).toString(), "2026-12-21");
        Check.summary();
    }
}
