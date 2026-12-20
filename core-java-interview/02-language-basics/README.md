# 02-language-basics

**Level 1 · 0–2 yrs** — Primitives, conversions, overflow, floating point, operators and evaluation order, bitwise tricks, `var`, arrays, loops, labels, four generations of `switch`.

## Notes

- [02 — Data Types, Variables and Operators](notes/02-Data-Types-Operators.md)
- [03 — Control Flow, Loops and the Evolution of `switch`](notes/03-Control-Flow-Switch.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`PrimitivesOperatorsDemo`](src/main/java/com/javaprep/languagebasics/PrimitivesOperatorsDemo.java) | `mvn -q -pl 02-language-basics exec:java -Dexec.mainClass=com.javaprep.languagebasics.PrimitivesOperatorsDemo` |
| [`SwitchDemo`](src/main/java/com/javaprep/languagebasics/SwitchDemo.java) | `mvn -q -pl 02-language-basics exec:java -Dexec.mainClass=com.javaprep.languagebasics.SwitchDemo` |

## Tests

`mvn -pl 02-language-basics test` runs: `LanguageBasicsTest`

⬅️ [All modules](../README.md)
