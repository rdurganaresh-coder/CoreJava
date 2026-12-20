# 11-date-time

**Level 2 · 2–5 yrs** — java.time classes, Period vs Duration, zones and DST gaps/overlaps, formatting traps, Clock injection.

## Notes

- [21 — The `java.time` API (JSR-310)](notes/21-Date-Time-API.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`DateTimeDemo`](src/main/java/com/javaprep/datetime/DateTimeDemo.java) | `mvn -q -pl 11-date-time exec:java -Dexec.mainClass=com.javaprep.datetime.DateTimeDemo` |
| [`DateTimeProblems`](src/main/java/com/javaprep/datetime/DateTimeProblems.java) | `mvn -q -pl 11-date-time exec:java -Dexec.mainClass=com.javaprep.datetime.DateTimeProblems` |

## Tests

`mvn -pl 11-date-time test` runs: `DateTimeTest`

⬅️ [All modules](../README.md)
