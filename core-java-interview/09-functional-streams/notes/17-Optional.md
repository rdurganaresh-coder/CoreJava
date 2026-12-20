# 17 — Optional: Purpose, Every Method, Rules

## 1. What it's for
`Optional<T>` is a container that holds a value or nothing. It's designed as a **return type** for methods that may have no result, so the caller is forced to think about absence instead of getting a surprise `null` (Brian Goetz: "Optional is intended to provide a limited mechanism for library method return types where there needed to be a clear way to represent 'no result'").

It's a final, immutable, value-based class: don't synchronise on it, compare with `==`, or rely on identity.

## 2. Every method
| Group | Methods |
|---|---|
| Create | `Optional.of(v)` (NPE if null), `Optional.ofNullable(v)`, `Optional.empty()` |
| Test | `isPresent()`, `isEmpty()` (11) |
| Get | `get()` (throws `NoSuchElementException`, avoid it), `orElseThrow()` (10, same but honestly named), `orElseThrow(Supplier)`, `orElse(default)`, `orElseGet(Supplier)` |
| Act | `ifPresent(Consumer)`, `ifPresentOrElse(Consumer, Runnable)` (9) |
| Transform | `map(f)` (a null result becomes empty), `flatMap(f)` (f returns an Optional), `filter(p)`, `or(Supplier<Optional>)` (9) |
| Bridge | `stream()` (9): 0 or 1 elements; great with `flatMap(Optional::stream)` |
| Primitive | `OptionalInt`, `OptionalLong`, `OptionalDouble` (`getAsInt()`, …; no map/filter) |

## 3. `orElse` vs `orElseGet` — the classic trap
```java
String name = opt.orElse(loadDefaultFromDatabase());       // loadDefault... ALWAYS runs, even if opt has a value
String name = opt.orElseGet(() -> loadDefaultFromDatabase()); // runs only when empty
```

## 4. Good and bad usage

| ✔ Do | ✘ Don't |
|---|---|
| return `Optional<User> findById(id)` | use Optional for fields (it isn't `Serializable`, adds an allocation) |
| chain `map`/`filter`/`orElse` | `if (opt.isPresent()) opt.get()` (that's just a verbose null check) |
| `orElseThrow(() -> new NotFound(id))` | Optional method parameters (overload instead, or accept null) |
| return an empty collection instead of `Optional<List>` | `Optional<List<T>>` |
| `Optional.ofNullable(legacyCall())` at boundaries | return `null` from a method declared to return Optional |
| `OptionalInt` for primitives | use Optional in performance-critical loops |

## 5. Refactoring nested null checks
```java
// before
String city = "unknown";
if (user != null && user.getAddress() != null && user.getAddress().getCity() != null) city = user.getAddress().getCity();
// after
String city = Optional.ofNullable(user).map(User::getAddress).map(Address::getCity).orElse("unknown");
```

## 6. Interview questions
1. **Why not use Optional for fields?** Not serializable, extra allocation and indirection, and the field could still be null; it was designed for return types.
2. **`map` vs `flatMap`?** `flatMap` is for functions that already return an Optional (avoids `Optional<Optional<T>>`).
3. **What does `Optional.of(null)` do?** Throws NPE; use `ofNullable`.
4. **`orElse` vs `orElseGet`?** Eager vs lazy evaluation of the default.
5. **Is Optional a monad?** Roughly (unit = `of`, bind = `flatMap`), but `map` collapses a null result into empty, which breaks the monad law in a corner case.

▶ Run: [`MyOptional`](../src/main/java/com/javaprep/functionalstreams/MyOptional.java) (a from-scratch Optional checked against the JDK's)

➡️ Next module: [10 — I/O, NIO, Serialization](../../10-io-nio-serialization/notes/19-IO-NIO.md)
