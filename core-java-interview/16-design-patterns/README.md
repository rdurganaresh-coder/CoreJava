# 16-design-patterns

**Level 3 · 5–8 yrs** — SOLID and all 23 GoF patterns with JDK examples and modern-Java forms, singleton attacks, a thread-safe parking-lot LLD.

## Notes

- [25 — Design Principles and the 23 GoF Patterns in Modern Java](notes/25-Design-Patterns.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`BehavioralPatterns`](src/main/java/com/javaprep/designpatterns/BehavioralPatterns.java) | `mvn -q -pl 16-design-patterns exec:java -Dexec.mainClass=com.javaprep.designpatterns.BehavioralPatterns` |
| [`CreationalPatterns`](src/main/java/com/javaprep/designpatterns/CreationalPatterns.java) | `mvn -q -pl 16-design-patterns exec:java -Dexec.mainClass=com.javaprep.designpatterns.CreationalPatterns` |
| [`ParkingLotDesign`](src/main/java/com/javaprep/designpatterns/ParkingLotDesign.java) | `mvn -q -pl 16-design-patterns exec:java -Dexec.mainClass=com.javaprep.designpatterns.ParkingLotDesign` |
| [`StructuralPatterns`](src/main/java/com/javaprep/designpatterns/StructuralPatterns.java) | `mvn -q -pl 16-design-patterns exec:java -Dexec.mainClass=com.javaprep.designpatterns.StructuralPatterns` |

## Tests

`mvn -pl 16-design-patterns test` runs: `DesignPatternsTest`

⬅️ [All modules](../README.md)
