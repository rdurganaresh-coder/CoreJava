# AllAboutLambdas: the book's examples, ported

The examples from the **AllAboutLambdas** project (Madhusudhan Konda, package `com.madhusudhan.wr.allaboutlambdas`) now live in this module under
`com.javaprep.functionalstreams.allaboutlambdas`. They use the same data and scenarios (trades, movies, employees, the hospital and the diner) in this project's style:

* **Six self-checking programs** instead of 68 small files. Every claim prints a ✔/✘ line through `Check`, and the real output is in `sample-output/`.
* **Everything runs.** In the original, most calls in each `main()` were commented out, and several classes had an empty `main()`.
* **Java 21.** The domain JavaBeans became records (`trade.quantity()` instead of `trade.getQuantity()`), and `toList()`, `Optional.orElseThrow()` and similar replace older forms.
* **Deterministic output.** Threads are joined, maps are collected into `TreeMap`, and timing or thread names are printed with `Check.show` (no assertion).
* `AllAboutLambdasTest` runs all six programs and fails the build if any check prints ✘.

## Where each original file went

| Original package / file | New program | Section |
|---|---|---|
| `introduction/Runnables` | `LambdaBasicsDemo` | 1. Anonymous class → lambda → method reference |
| `introduction/Examples` | `LambdaBasicsDemo` | 4. Callable lambda (fetchMovies is in `StreamOperationsDemo` §2) |
| `introduction/Streaming` | `StreamOperationsDemo` | 1. Loop vs stream vs parallel stream |
| `introducinglambdas/DissectingLambda`, `LambdaTasters`, `GreetingExample`, `TradeMerger` | `LambdaBasicsDemo` | 3. Lambda syntax forms |
| `newfeatures/TradableLambda`, `TradableLambdaUsingPredicate` | `LambdaBasicsDemo` | 2. Custom functional interface vs Predicate |
| `newfeatures/Finder` | `LambdaBasicsDemo` | 5. @FunctionalInterface with a default method |
| `newfeatures/Component` | `DefaultMethodsDemo` | 2. Static + default in one interface |
| `newfeatures/StreamsFeature` | `StreamOperationsDemo` | 2. Internal iteration (classics) |
| `newfeatures/ParallelStreamsFeature` | `AdvancedCollectorsDemo` | 5. Parallel streams |
| `workingwithlambdas/CapturingLambda`, `EffectivelyFinalLambda`, `LambdaRedeclaringVariables` | `LambdaBasicsDemo` | 6. Capturing variables |
| `workingwithlambdas/LambdaAnonymousScope`, `LambdaThisStaticSuperAccess`, `SuperScope` | `LambdaBasicsDemo` | 7. `this` in a lambda vs an anonymous class |
| `interfaces/IntersectionTypes` | `LambdaBasicsDemo` | 8. Intersection types & serializable lambdas |
| `interfaces/Diner`, `DinerImpl` | `DefaultMethodsDemo` | 1. Default and static methods |
| `interfaces/InheritanceRules`, `InheritanceRules2` | `DefaultMethodsDemo` | 3. Resolving conflicts (3 rules) |
| `interfaces/InheritingBehaviour` | `DefaultMethodsDemo` | 4. Inheriting behaviour from several interfaces |
| `interfaces/Interfaces` | `DefaultMethodsDemo` | 5. Functional interfaces in the hospital model |
| `functions/Predicates` | `FunctionCatalogDemo` | 1. Predicate |
| `functions/Functions` | `FunctionCatalogDemo` | 2. Function |
| `functions/Consumers` | `FunctionCatalogDemo` | 3. Consumer |
| `functions/Suppliers` | `FunctionCatalogDemo` | 4. Supplier |
| `functions/RecurringFunctions` | `FunctionCatalogDemo` | 8. Home-made interfaces vs the JDK ones |
| `specialisedfunctions/BiFunctions`, `BiPredicates`, `BiConsumers` | `FunctionCatalogDemo` | 5. Two-argument functions |
| `specialisedfunctions/Primitives` | `FunctionCatalogDemo` | 6. Operators |
| `specialisedfunctions/SpecialisedFunctions` | `FunctionCatalogDemo` | 7. Primitive specialisations |
| `advancedlambdas/References`, `ReferenceUtil` | `MethodReferencesDemo` | 1–3. Static, bound and unbound references |
| `advancedlambdas/Employee` | `MethodReferencesDemo` | 4. Constructor references |
| `advancedlambdas/ArrayReferences` | `MethodReferencesDemo` | 5. Array constructor references |
| `streams/StreamsBasics`, `DissectingStreams` | `StreamOperationsDemo` | 1–2 |
| `workingwithstreams/CreatingStreams` | `StreamOperationsDemo` | 3. Creating streams |
| `workingwithstreams/IterationStrategy` | `StreamOperationsDemo` | 2. External vs internal iteration |
| `workingwithstreams/LazyAndEagerStreams` | `StreamOperationsDemo` | 4. Lazy vs eager |
| `workingwithstreams/PrimitiveStreams` | `StreamOperationsDemo` | 11. Primitive streams |
| `streamoperations/StreamCommonOperations` | `StreamOperationsDemo` | 5–10. filter/map, flatMap, collect, distinct/limit/skip, find/match, reduce |
| `streamoperations/OptionalType` | `StreamOperationsDemo` | 12. Optional |
| `advancedstreams/CustomCollector` | `AdvancedCollectorsDemo` | 1. collect(supplier, accumulator, combiner) |
| `advancedstreams/GroupingAndPartitioning` | `AdvancedCollectorsDemo` | 2–3. groupingBy, partitioningBy |
| `advancedstreams/Stats` | `AdvancedCollectorsDemo` | 4. Statistics, range, rangeClosed |
| `parallellstreams/ParallelStreams`, `PerformanceMeasurement` | `AdvancedCollectorsDemo` | 5–6. Parallel streams, measuring |
| `domain/*` | `allaboutlambdas/domain/*` | Records: Trade, Movie, Actor, Employee, Manager, Patient, Student, Teacher, Book |
| `util/TradeUtil`, `MovieUtil`, `EmployeeUtil` | `SampleData` | Same data, as immutable lists |

`domain/Address`, `EncryptedTrade` and `Vehicle` were placeholders that no example read, so they were dropped.

## Bugs in the original, and what the port shows instead

| Original | Problem | In the port |
|---|---|---|
| `StreamCommonOperations.anyMatch` tests `status.equals("CANCELLED")` | The data uses `"CANCEL"`, so the answer is always `false` | Both versions are shown in `StreamOperationsDemo` §9 |
| `ParallelStreams.changeParallellism` calls `System.setProperty("…common.parallelism", "10")` at runtime | The common pool already exists by then, so the property is ignored | `AdvancedCollectorsDemo` §5 proves it, and shows the working alternatives: the `-D` JVM flag, or running inside your own `ForkJoinPool` |
| `ParallelStreams.howManyThreads` creates `new ForkJoinPool(10)` and never shuts it down | Thread leak | try-with-resources (`ForkJoinPool` is `AutoCloseable` since Java 19) |
| `OptionalType.usingOrElseThrow` calls a method on an `Optional` variable set to `null` | NPE, not the exception it meant to show | `Optional.ofNullable(null).orElseThrow(IllegalArgumentException::new)` |
| `BiPredicates.tradeComparer` compares `t1.getId() == t1.getId()` | Always true (compares t1 with itself) | Dropped; BiPredicate composition is shown with employees and managers |
| `EmployeeUtil` adds the same employee twice, and gives two employees id 3 | Accidental duplicates | Kept on purpose in `employees()` to make `distinct()` visible; ids fixed; `detailedEmployees()` has no duplicate |
| `CreatingStreams.testInfiniteStreams` calls `forEach` on `Stream.generate`/`iterate` with no limit | Never terminates | `.limit(5)`, plus the Java 9 `iterate(seed, hasNext, next)` |
| `CreatingStreams.testFileStream` reads `/Users/mkonda/Temp/tmp.txt` | Only works on the author's machine, and the streams were never closed | Writes a temp file, and uses try-with-resources for `Files.lines` / `Files.find` |
| `Employee.ratings` defaults to 10 and `bonusEligible` is `ratings > 10` | No employee is ever eligible | Ratings vary (12, 8, 11, 10, 10) in `SampleData.employees()` |

## Points worth saying in an interview

* A lambda is **not** an anonymous class. It has no `.class` file and is a hidden class created by `LambdaMetafactory`. Inside a lambda, `this` is the enclosing instance.
* A lambda body shares its enclosing method's scope, so it **cannot redeclare** a local. Captured locals must be effectively final.
* `obj::method` evaluates `obj` **when the reference is created** (NPE immediately if `obj` is null). The lambda `x -> obj.method(x)` only fails when it is called.
* `Stream.of(list)` is a stream of **one** element (the list). Use `list.stream()`.
* `allMatch` on an empty stream is `true`.
* `reduce(seed, op)` adds the seed once in a serial stream. In a parallel stream it is added once per chunk, so the seed must be the identity (0 for sum).
* `partitioningBy` always returns both `true` and `false` keys.
* `orElse(x)` evaluates `x` eagerly; `orElseGet(supplier)` evaluates it only when the Optional is empty.
* Static interface methods are **not inherited** by implementing classes. Call them on the interface name.
* When default methods conflict, three rules decide: a class method wins, then a more specific sub-interface wins, otherwise you must override (and may call `X.super.m()`).

⬅️ [Module README](../README.md)
