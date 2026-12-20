# 03-strings

**Level 1 · 0–2 yrs** — String internals (compact strings, pool, hash caching), every String/StringBuilder method, text blocks, Unicode, formatting, regex.

## Notes

- [04 — Strings in Depth: String, StringBuilder, StringBuffer, the Pool, Internals](notes/04-Strings.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`MyString`](src/main/java/com/javaprep/strings/MyString.java) | `mvn -q -pl 03-strings exec:java -Dexec.mainClass=com.javaprep.strings.MyString` |
| [`MyStringBuilder`](src/main/java/com/javaprep/strings/MyStringBuilder.java) | `mvn -q -pl 03-strings exec:java -Dexec.mainClass=com.javaprep.strings.MyStringBuilder` |
| [`StringProblems`](src/main/java/com/javaprep/strings/StringProblems.java) | `mvn -q -pl 03-strings exec:java -Dexec.mainClass=com.javaprep.strings.StringProblems` |
| [`StringsDemo`](src/main/java/com/javaprep/strings/StringsDemo.java) | `mvn -q -pl 03-strings exec:java -Dexec.mainClass=com.javaprep.strings.StringsDemo` |

## Tests

`mvn -pl 03-strings test` runs: `StringsTest`

⬅️ [All modules](../README.md)
