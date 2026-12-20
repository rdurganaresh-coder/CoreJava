# 21 — The `java.time` API (JSR-310)

## 1. Why the old API was replaced
`java.util.Date` is mutable (not thread-safe, defensive copies everywhere), has a misleading name (it's an instant, not a date), 0-based months and years since 1900 in `Calendar` and `Date`. `SimpleDateFormat` is **not thread-safe** (a shared static formatter corrupts dates under load), and time zones are bolted on. `java.time` (Java 8, designed by Stephen Colebourne after Joda-Time) is **immutable, thread-safe, clear, and ISO-8601 by default**.

## 2. The class map

| Class | Represents | Example |
|---|---|---|
| `Instant` | a point on the UTC timeline (nanosecond precision) | `2026-12-20T04:30:00Z` — for timestamps, logs, DB "created_at" |
| `LocalDate` | a date with no time or zone | `2026-12-20` — birthdays, holidays |
| `LocalTime` | a time of day with no date or zone | `09:30` |
| `LocalDateTime` | date + time, **no zone** (not a moment!) | `2026-12-20T09:30` |
| `ZonedDateTime` | date + time + `ZoneId` (with DST rules) | `2026-12-20T09:30+05:30[Asia/Kolkata]` |
| `OffsetDateTime` | date + time + fixed `ZoneOffset` | `2026-12-20T09:30+05:30` — APIs and databases |
| `ZoneId` / `ZoneOffset` | region rules (`Europe/London`) / a fixed offset (`+01:00`) | |
| `Duration` | machine time amount (seconds + nanos) | `PT2H30M` |
| `Period` | human date amount (years, months, days) | `P1Y2M3D` |
| `Year`, `YearMonth`, `MonthDay`, `DayOfWeek`, `Month` | partial values | credit card expiry = `YearMonth` |
| `Clock` | the source of "now" (inject it for testable code) | `Clock.fixed(...)` in tests |
| `DateTimeFormatter` | thread-safe formatting and parsing | `ofPattern("dd-MM-yyyy")`, `ISO_LOCAL_DATE` |
| `TemporalAdjusters` | "next Monday", "last day of month" | `date.with(lastDayOfMonth())` |
| `ChronoUnit` | units for `plus`, `until`, `between` | `ChronoUnit.DAYS.between(a, b)` |

## 3. Core operations (all return NEW objects)
```java
LocalDate d = LocalDate.of(2024, Month.JANUARY, 31);
d.plusMonths(1);                       // 2024-02-29 (clamped to the last valid day; leap year)
d.plusDays(1).getDayOfWeek();          // THURSDAY
d.withDayOfMonth(1); d.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
d.isLeapYear(); d.lengthOfMonth(); d.isBefore(other); d.datesUntil(end)   // a stream (9)
Period.between(birth, today).getYears();                   // age
ChronoUnit.DAYS.between(a, b);                             // total days
Duration.between(t1, t2).toMillis();
LocalDate.parse("2026-12-20"); LocalDate.parse("20/12/2026", DateTimeFormatter.ofPattern("dd/MM/yyyy"));
```
**`Period` vs `Duration` across DST:** adding `Period.ofDays(1)` to a `ZonedDateTime` keeps the wall-clock time (it may be 23 or 25 hours later); `Duration.ofDays(1)` adds exactly 24 hours (the wall-clock time may shift).

## 4. Time zones and DST
```java
ZonedDateTime meeting = ZonedDateTime.of(2026, 3, 8, 9, 0, 0, 0, ZoneId.of("America/New_York"));
ZonedDateTime inIndia = meeting.withZoneSameInstant(ZoneId.of("Asia/Kolkata"));   // same moment, other wall clock
ZonedDateTime sameWall = meeting.withZoneSameLocal(ZoneId.of("Asia/Kolkata"));    // same wall clock, different moment
```
* **Gap** (spring forward): 02:30 doesn't exist on that day in New York; `ZonedDateTime.of` shifts it forward by the gap length (to 03:30).
* **Overlap** (fall back): 01:30 happens twice; the earlier offset is chosen by default; `withLaterOffsetAtOverlap()` picks the second.
* Store **instants** (UTC) and convert to a zone only for display. Use region IDs (`Asia/Kolkata`), not abbreviations (`IST` is ambiguous: India, Israel or Ireland). Time zone rules change (governments!), so keep the JDK's tzdata updated (JDK 27 ships IANA 2026b).

## 5. Formatting patterns
`yyyy` year-of-era, `uuuu` proleptic year (preferred with `STRICT` resolving), `MM` month, `MMM` short name, `dd` day, `HH` 0-23, `hh` 1-12 with `a` (AM/PM), `mm` minutes, `ss` seconds, `SSS` millis, `XXX` offset (`+05:30`), `VV` zone ID, `EEE` day name. **Trap**: `YYYY` is the *week-based* year: `2024-12-30` formats as `2025` with `YYYY`.

## 6. Legacy interop
`date.toInstant()`, `Date.from(instant)`, `calendar.toZonedDateTime()`, `GregorianCalendar.from(zdt)`, `java.sql.Timestamp.valueOf(ldt)`, `timestamp.toLocalDateTime()`, `java.sql.Date.valueOf(localDate)`. JDBC 4.2 drivers support `setObject(i, localDate)` and `getObject(i, LocalDate.class)` directly.

## 7. Testability: inject a `Clock`
```java
class TokenService {
    private final Clock clock;
    TokenService(Clock clock) { this.clock = clock; }
    boolean expired(Instant issued) { return Instant.now(clock).isAfter(issued.plus(Duration.ofHours(1))); }
}
// test: new TokenService(Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC))
```

## 8. Interview questions
1. **Why is `java.time` better than `Date`/`Calendar`?** Immutable and thread-safe, clear types for each concept, ISO by default, a fluent API, proper zone and DST support.
2. **`LocalDateTime` vs `ZonedDateTime` vs `Instant`?** A wall-clock date-time with no zone (not a moment) vs a wall-clock time in a region (a moment) vs a UTC moment.
3. **`Period` vs `Duration`?** Date-based (years, months, days) vs time-based (seconds, nanos).
4. **Is `DateTimeFormatter` thread-safe? `SimpleDateFormat`?** Yes; no.
5. **How do you calculate someone's age?** `Period.between(birthDate, LocalDate.now(clock)).getYears()`.
6. **What's `LocalDate.of(2024, 1, 31).plusMonths(1)`?** `2024-02-29`.
7. **How do you store timestamps in a database?** UTC (`Instant` / `TIMESTAMP WITH TIME ZONE`), convert for display.
8. **`yyyy` vs `YYYY`?** Calendar year vs week-based year (a bug that strikes in the last days of December).

▶ Run: [`DateTimeDemo`](../src/main/java/com/javaprep/datetime/DateTimeDemo.java) · [`DateTimeProblems`](../src/main/java/com/javaprep/datetime/DateTimeProblems.java)

➡️ Next module: [12 — Records, Sealed Types, Pattern Matching](../../12-modern-java/notes/18-Records-Sealed-Pattern-Matching.md)
