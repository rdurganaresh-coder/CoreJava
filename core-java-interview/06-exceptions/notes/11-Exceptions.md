# 11 — Exceptions in Depth

## 1. The hierarchy

```
                         Throwable  (message, cause, stack trace, suppressed[])
                ┌────────────┴─────────────┐
              Error                     Exception
   (don't catch: JVM problems)       ┌──────┴────────────────────────┐
   OutOfMemoryError             (checked)                     RuntimeException (unchecked)
   StackOverflowError           IOException                   NullPointerException
   NoClassDefFoundError         SQLException                  IllegalArgumentException
   ExceptionInInitializerError  InterruptedException          ├─ NumberFormatException
   AssertionError               ClassNotFoundException        IllegalStateException
   LinkageError                 TimeoutException              IndexOutOfBoundsException
                                CloneNotSupportedException    ├─ ArrayIndexOutOfBoundsException
                                ReflectiveOperationException  ├─ StringIndexOutOfBoundsException
                                                              ClassCastException, ArithmeticException
                                                              UnsupportedOperationException
                                                              ConcurrentModificationException
                                                              ArrayStoreException, DateTimeException, UncheckedIOException
```

| | Checked | Unchecked |
|---|---|---|
| Which | `Exception` and subclasses **except** `RuntimeException` | `RuntimeException` + `Error` and their subclasses |
| Compiler | must be caught or declared (`throws`) | no requirement |
| Meaning | recoverable conditions outside the program's control (I/O, network) | programming bugs (null, bad index) or unrecoverable failures |

Checking is a **compile-time-only** concept: the JVM doesn't distinguish them. Kotlin, Scala and C# have no checked exceptions; Lombok's `@SneakyThrows` and generic tricks can throw checked exceptions without declaring them.

## 2. `ClassNotFoundException` vs `NoClassDefFoundError`
* **ClassNotFoundException** (checked): you asked by *name* at run time (`Class.forName`, `loadClass`) and the class isn't on the class path.
* **NoClassDefFoundError** (error): the class was present at *compile* time but is missing at run time, or its static initialiser failed earlier (the first failure throws `ExceptionInInitializerError`, later attempts throw `NoClassDefFoundError`).

## 3. try / catch / finally semantics

```java
try {
    risky();
} catch (FileNotFoundException e) {          // more specific first (otherwise: compile error, unreachable catch)
    …
} catch (IOException | SQLException e) {     // multi-catch (Java 7): e is implicitly final; types can't be subclasses of each other
    …
} finally {
    cleanup();                                // runs whether or not an exception was thrown, and on return/break/continue
}
```

**finally rules (classic interview material):**
1. `finally` runs even if `try` or `catch` executes `return`.
2. The return **value** is evaluated *before* `finally` runs. For a primitive or immutable value, changing the variable in finally doesn't change the result; for a mutable object, mutating it does show.
3. A `return` in finally **overrides** the try's return and **swallows** any exception in flight. Never return or throw from finally.
4. `finally` doesn't run if the JVM exits (`System.exit`, `Runtime.halt`), the process is killed, the thread is a daemon at JVM shutdown, or there's an infinite loop or deadlock in `try`.
5. An exception thrown in finally replaces the original one (which is lost), which is one reason try-with-resources exists.

```java
static int f() { int x = 1; try { return x; } finally { x = 2; } }          // returns 1
static int g() { try { return 1; } finally { return 2; } }                   // returns 2
static int h() { try { throw new RuntimeException(); } finally { return 3; } }   // returns 3, exception swallowed
static List<Integer> k() { List<Integer> l = new ArrayList<>(); try { return l; } finally { l.add(9); } }   // returns [9]
```

**How javac compiles finally:** it **duplicates** the finally block at every exit of the try and catch blocks, plus an "any" exception handler that runs finally and rethrows. See the bytecode with `javap -c`.

## 4. try-with-resources (Java 7) and how it desugars

```java
try (var in = new FileInputStream(a); var out = new FileOutputStream(b)) {   // resources: AutoCloseable
    in.transferTo(out);
}
// closed in REVERSE order (out, then in), even if the body throws
```

Desugared (simplified JLS 14.20.3):
```java
final var in = new FileInputStream(a);
Throwable primary = null;
try {
    body…
} catch (Throwable t) {
    primary = t;
    throw t;
} finally {
    if (in != null) {
        if (primary != null) {
            try { in.close(); } catch (Throwable s) { primary.addSuppressed(s); }   // close failure is SUPPRESSED
        } else {
            in.close();
        }
    }
}
```
* If the body throws **and** close throws, the body's exception propagates and the close exception is attached as **suppressed** (`e.getSuppressed()`). With a hand-written finally, the close exception would have *replaced* the body's exception.
* Java 9: effectively final variables can be used directly: `try (in; out) { … }`.
* A resource that's `null` is skipped (no NPE).
* `AutoCloseable.close() throws Exception`; `Closeable.close() throws IOException` and must be idempotent.

`src/main/java/.../TryWithResourcesDesugared.java` runs the two versions side by side.

## 5. Throwing and rethrowing
```java
throw new IllegalArgumentException("age must be ≥ 0, was " + age);        // a message with context
throw new ServiceException("load failed for id " + id, e);                  // ALWAYS chain the cause
```
* **Precise rethrow** (Java 7): `catch (Exception e) { log(e); throw e; }` may declare only the checked exceptions the try block can actually throw, if `e` is effectively final.
* **Exception translation**: convert low-level exceptions into domain exceptions at layer boundaries (`SQLException` → `RepositoryException`), keeping the cause.
* `throws` in a method signature is part of its contract; overriding methods can't add broader checked exceptions (chapter 06).
* `Throwable.getCause()`, `initCause()`, `getStackTrace()`, `setStackTrace()`, `fillInStackTrace()`, `addSuppressed()`, `getSuppressed()`, `printStackTrace()`, `getLocalizedMessage()`.

## 6. Custom exceptions
```java
public class InsufficientFundsException extends BusinessException {   // checked or unchecked: choose deliberately
    private final long shortfallCents;
    public InsufficientFundsException(String accountId, long shortfallCents) {
        super("account " + accountId + " short by " + shortfallCents);
        this.shortfallCents = shortfallCents;
    }
    public long shortfallCents() { return shortfallCents; }   // carry data for handlers
}
```
* Extend `RuntimeException` for most application errors (modern frameworks like Spring prefer unchecked); extend `Exception` only when callers can realistically recover and you want to force them to decide.
* Provide the four standard constructors: `()`, `(String)`, `(String, Throwable)`, `(Throwable)`.
* Make them serializable-friendly (`serialVersionUID`) and immutable.
* A hierarchy per domain: `AppException` → `NotFoundException`, `ValidationException`, `ConflictException`, mapped to HTTP 404/400/409 in one central handler.

## 7. Performance: exceptions are expensive because of the stack trace
Creating a `Throwable` calls `fillInStackTrace()`, which walks the stack: that's the cost, not the `throw`. Options for exceptions used as control flow on hot paths: a constructor that disables it, `super(msg, null, false, false)` (no suppression, no writable stack trace), or a preallocated instance. HotSpot also has `-XX:+OmitStackTraceInFastThrow`, which, after many throws of the same *implicit* exception (NPE, AIOOBE, ClassCastException) at the same site, starts throwing a preallocated exception **with no stack trace**. If logs show `NullPointerException` with no stack trace, that's why (look for the earliest occurrence, or run with `-XX:-OmitStackTraceInFastThrow`).

## 8. Helpful NullPointerExceptions (JDK 14, JEP 358; on by default since 15)
```
Cannot invoke "String.length()" because "<local1>.address.city" is null
```
The JVM computes the message lazily from the bytecode; local names appear when compiled with `-g`.

## 9. Best practices
1. Catch the most specific exception you can handle; don't catch `Exception`/`Throwable` except at the top level (a request boundary, a thread's run loop).
2. **Never swallow**: an empty catch hides bugs. At minimum log it; for `InterruptedException`, restore the flag (`Thread.currentThread().interrupt()`).
3. Log **or** rethrow, not both (otherwise the same error appears many times in the logs).
4. Fail fast: validate arguments at the start (`Objects.requireNonNull`, `IllegalArgumentException`).
5. Don't use exceptions for normal control flow.
6. Clean up with try-with-resources, not finally.
7. Include context in messages (ids, values), never secrets.
8. Prefer standard exceptions (`IllegalArgumentException`, `IllegalStateException`, `UnsupportedOperationException`, `NoSuchElementException`).
9. Document with `@throws` in Javadoc.
10. In streams and lambdas: checked exceptions don't fit `java.util.function` types. Wrap them (`UncheckedIOException`), use a helper (`Unchecked.function(...)`), or return a result type.

## 10. Interview questions
1. **Difference between `throw` and `throws`?** `throw` throws an instance; `throws` declares what a method may throw.
2. **Can we have try without catch?** Yes, with finally, or as try-with-resources.
3. **Does finally run if there's a return in try?** Yes (except on `System.exit`, a crash, etc.).
4. **What happens if both try and finally return?** Finally's value wins and any exception is swallowed.
5. **What are suppressed exceptions?** Exceptions from `close()` during try-with-resources attached to the primary exception via `addSuppressed`.
6. **Can a catch block catch an exception thrown by another catch block of the same try?** No; it propagates (finally still runs).
7. **Is it OK to catch `Error`?** Rarely: OOM might leave the program in an inconsistent state. Acceptable at top-level boundaries for logging, or for `StackOverflowError` in a recursive parser that limits depth.
8. **What is exception chaining?** Wrapping a cause inside a new exception (`new X(msg, cause)`) so the root cause isn't lost.
9. **Checked exceptions: good or bad?** For: they document recoverable failures, and the compiler enforces handling. Against: boilerplate, leaky abstractions, and they don't compose with lambdas. Mainstream practice: unchecked domain exceptions, checked only for truly recoverable cases.
10. **Output?** `try { System.out.print("A"); throw new RuntimeException(); } catch (Exception e) { System.out.print("B"); } finally { System.out.print("C"); } System.out.print("D");` prints **`ABCD`**.

▶ Run: [`ExceptionsDemo`](../src/main/java/com/javaprep/exceptions/ExceptionsDemo.java) · [`TryWithResourcesDesugared`](../src/main/java/com/javaprep/exceptions/TryWithResourcesDesugared.java) · [`BankingExceptionHierarchy`](../src/main/java/com/javaprep/exceptions/BankingExceptionHierarchy.java)

➡️ Next module: [07 — Generics](../../07-generics/notes/12-Generics.md)
