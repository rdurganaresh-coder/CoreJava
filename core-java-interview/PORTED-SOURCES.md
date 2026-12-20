# Ported sources

Example code from other repositories, ported into this project's style: self-checking programs (`Check` ✔/✘), Java 21, bugs fixed and documented in each module's `notes/`, real output in `sample-output/`, and JUnit tests that fail on any ✘.

Source folder: `D:\CoreJava-AllInOne\corejava-part1-main\CoreJava-Part1-main` (38 repositories), plus two earlier folders.

**Status:** ✅ done · ⏳ planned. The target module for planned repos is a first guess from the name and is confirmed when the repo is opened.

## Done

| Source | Target | Programs | Notes |
|---|---|---|---|
| AllAboutLambdas-master (Konda) | 09-functional-streams · `allaboutlambdas` | 6 | [notes](09-functional-streams/notes/AllAboutLambdas-Examples.md) |
| concurrency-in-practice-master (vlsidlyarevich) | 15-concurrency · `practice` | 3 | [notes](15-concurrency/notes/Concurrency-In-Practice-Review.md) |
| 100-Java-Concurrency-questions-master (arteam) | 15-concurrency · `questions100` | 2 (+2 fixed classes) | [notes](15-concurrency/notes/Ported-100-Java-Concurrency-Questions.md) |
| fork-and-join-examples (logicbig) | 15-concurrency · `forkjoin` | 1 | [notes](15-concurrency/notes/Ported-Fork-And-Join-Examples.md) |

## Planned (CoreJava-Part1-main)

| # | Repository | Planned target | Status |
|---|---|---|---|
| 1 | 100-Java-Concurrency-questions-master | 15-concurrency | ✅ |
| 2 | 1Z0-829-preparation-main | 17-interview-prep (Java 17 OCP) | ⏳ |
| 3 | Core-Java-1-master | by topic | ⏳ |
| 4 | core-java-main | by topic | ⏳ |
| 5 | Core-Java-master | by topic | ⏳ |
| 6 | core-java-master11 | by topic | ⏳ |
| 7 | CoreJava_Modules | 13-memory-gc-classloading (modules) / by topic | ⏳ |
| 8 | CoreJava-develop | by topic | ⏳ |
| 9 | fork-and-join-examples | 15-concurrency | ✅ |
| 10 | fucking-java-concurrency-master | 15-concurrency | ⏳ |
| 11 | High-Performance-with-Java-main | 13-memory-gc-classloading / 15-concurrency | ⏳ |
| 12 | java-17-for-absolute-beginners-main | 02-language-basics … 12-modern-java | ⏳ |
| 13 | java-8-lambdas-exercises-master | 09-functional-streams | ⏳ |
| 14 | Java-8-master | 09-functional-streams / 11-date-time | ⏳ |
| 15 | java-best-practices-master | 16-design-patterns | ⏳ |
| 16 | Java-Concurrency-and-Parallelism-main | 15-concurrency | ⏳ |
| 17 | java-concurrency-in-practice-master | 15-concurrency | ⏳ |
| 18 | java-concurrency-main | 15-concurrency | ⏳ |
| 19 | java-concurrency-master | 15-concurrency | ⏳ |
| 20 | Java-Concurrency-Multithreading-in-Practice-master | 15-concurrency | ⏳ |
| 21 | java-concurrency-patterns-master | 15-concurrency | ⏳ |
| 22 | java-lambdas-and-parallel-streams-master | 09-functional-streams | ⏳ |
| 23 | Java-master | by topic | ⏳ |
| 24 | java-read-write-excel-file-using-apache-poi-master | 10-io-nio-serialization (needs the Apache POI dependency) | ⏳ |
| 25 | java-streams-master | 09-functional-streams | ⏳ |
| 26 | java-thread-intrinsic-lock | 15-concurrency | ⏳ |
| 27 | Java8InAction-master | 09-functional-streams | ⏳ |
| 28 | JavaInterviewQuestionsAndAnswers-master | 17-interview-prep | ⏳ |
| 29 | lambda-tuples-master | 09-functional-streams | ⏳ |
| 30 | Learn-Java-21-Programming-Third-Edition-main | by topic | ⏳ |
| 31 | learn-java-core-main | by topic | ⏳ |
| 32 | LearnJavaLatestFeatures-master | 12-modern-java | ⏳ |
| 33 | OnJava8-Examples-master | by topic (very large) | ⏳ |
| 34 | programming-in-java-master | by topic | ⏳ |
| 35 | Source-Code-from-Tutorials-master | by topic | ⏳ |
| 36 | stackabuse-tutorials-master | by topic | ⏳ |
| 37 | stream-api-exercises-main | 09-functional-streams | ⏳ |
| 38 | The-Complete-Coding-Interview-Guide-in-Java-master | 17-interview-prep (very large) | ⏳ |

## Conventions for each port
* Package: `com.javaprep.<module>.<short-repo-name>`.
* Each program: `Check.section` per topic, a `Check` line for every claim, `Check.summary()` at the end; timings and machine-dependent values via `Check.show`.
* Bugs: fixed in the code, listed in `notes/Ported-<Repo>.md` with effect and fix.
* Tests: each module's `PortedExamplesTest` runs every ported program and fails on ✘.
* Concurrency programs are stress-run under load before they are committed.
