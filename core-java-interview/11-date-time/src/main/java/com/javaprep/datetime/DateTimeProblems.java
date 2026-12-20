package com.javaprep.datetime;

import com.javaprep.common.Check;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Period;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/** Date/time coding questions: age, working days, next birthday, overlapping meetings, SLA deadlines, token expiry. */
public final class DateTimeProblems {
    private DateTimeProblems() { }

    public static int age(LocalDate birth, Clock clock) { return Period.between(birth, LocalDate.now(clock)).getYears(); }

    /** Working days in [start, end), excluding weekends and the given holidays. */
    public static long workingDays(LocalDate start, LocalDate end, Set<LocalDate> holidays) {
        return start.datesUntil(end)
                .filter(d -> d.getDayOfWeek() != DayOfWeek.SATURDAY && d.getDayOfWeek() != DayOfWeek.SUNDAY)
                .filter(d -> !holidays.contains(d)).count();
    }

    /** Days until the next birthday; 29 Feb birthdays fall on 28 Feb in non-leap years. */
    public static long daysUntilBirthday(LocalDate birth, LocalDate today) {
        LocalDate next = birth.withYear(today.getYear());              // withYear clamps Feb 29 → Feb 28
        if (next.isBefore(today)) next = birth.withYear(today.getYear() + 1);
        return ChronoUnit.DAYS.between(today, next);
    }

    public record Meeting(String name, LocalDateTime start, LocalDateTime end) { }

    /** Pairs of overlapping meetings (sort by start, sweep). */
    public static List<String> overlaps(List<Meeting> meetings) {
        List<Meeting> sorted = new ArrayList<>(meetings);
        sorted.sort(Comparator.comparing(Meeting::start));
        List<String> out = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++)
            for (int j = i + 1; j < sorted.size() && sorted.get(j).start().isBefore(sorted.get(i).end()); j++)
                out.add(sorted.get(i).name() + "×" + sorted.get(j).name());
        return out;
    }

    /** Add N business hours (09:00–17:00, Mon–Fri) to a start time: an SLA deadline. */
    public static LocalDateTime addBusinessHours(LocalDateTime start, int hours) {
        LocalTime open = LocalTime.of(9, 0), close = LocalTime.of(17, 0);
        LocalDateTime t = start;
        long minutesLeft = hours * 60L;
        while (minutesLeft > 0) {
            if (t.getDayOfWeek().getValue() >= 6 || !t.toLocalTime().isBefore(close)) { t = nextOpening(t, open); continue; }
            if (t.toLocalTime().isBefore(open)) t = t.with(open);
            long available = Duration.between(t.toLocalTime(), close).toMinutes();
            long used = Math.min(available, minutesLeft);
            t = t.plusMinutes(used);
            minutesLeft -= used;
        }
        return t;
    }

    private static LocalDateTime nextOpening(LocalDateTime t, LocalTime open) {
        LocalDate d = t.toLocalDate().plusDays(1);
        while (d.getDayOfWeek().getValue() >= 6) d = d.plusDays(1);
        return d.atTime(open);
    }

    public static boolean tokenExpired(Instant issued, Duration ttl, Clock clock) { return Instant.now(clock).isAfter(issued.plus(ttl)); }

    public static void main(String[] args) {
        Check.section("Date & time problems");
        Clock dec20 = Clock.fixed(Instant.parse("2026-12-20T06:00:00Z"), ZoneOffset.UTC);
        Check.eq("age on 2026-12-20 of someone born 1990-12-21", age(LocalDate.of(1990, 12, 21), dec20), 35);
        Check.eq("age of someone born 1990-12-20", age(LocalDate.of(1990, 12, 20), dec20), 36);
        Check.eq("working days in Dec 2026 minus Christmas", workingDays(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 1), Set.of(LocalDate.of(2026, 12, 25))), 22L);
        Check.eq("days until birthday (Mar 1 from Dec 20, 2026)", daysUntilBirthday(LocalDate.of(1995, 3, 1), LocalDate.of(2026, 12, 20)), 71L);
        Check.eq("Feb 29 birthday in 2027 → Feb 28", daysUntilBirthday(LocalDate.of(2000, 2, 29), LocalDate.of(2027, 2, 1)), 27L);
        LocalDateTime nine = LocalDateTime.of(2026, 12, 21, 9, 0);
        Check.eq("overlapping meetings", overlaps(List.of(
                new Meeting("standup", nine, nine.plusMinutes(15)),
                new Meeting("review", nine.plusMinutes(10), nine.plusHours(1)),
                new Meeting("lunch", nine.plusHours(3), nine.plusHours(4)),
                new Meeting("1:1", nine.plusMinutes(30), nine.plusMinutes(45)))), List.of("standup×review", "review×1:1"));
        Check.eq("SLA: Fri 15:00 + 4 business hours → Mon 11:00",
                addBusinessHours(LocalDateTime.of(2026, 12, 18, 15, 0), 4).toString(), "2026-12-21T11:00");
        Check.eq("SLA: Sat 10:00 + 9 business hours → Tue 10:00",
                addBusinessHours(LocalDateTime.of(2026, 12, 19, 10, 0), 9).toString(), "2026-12-22T10:00");
        Instant issued = Instant.parse("2026-12-20T05:30:00Z");
        Check.eq("token issued 30 min ago with 1h TTL expired?", tokenExpired(issued, Duration.ofHours(1), dec20), false);
        Check.eq("...with 15 min TTL", tokenExpired(issued, Duration.ofMinutes(15), dec20), true);
        Check.eq("convert 9 AM IST to New York (December)", LocalDateTime.of(2026, 12, 21, 9, 0).atZone(ZoneId.of("Asia/Kolkata"))
                .withZoneSameInstant(ZoneId.of("America/New_York")).toLocalDateTime().toString(), "2026-12-20T22:30");
        Check.summary();
    }
}
