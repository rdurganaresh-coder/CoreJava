# 25 — Design Principles and the 23 GoF Patterns in Modern Java

## 1. Principles first
| Principle | One-line meaning |
|---|---|
| **SOLID** | Single responsibility · Open/closed · Liskov substitution · Interface segregation · Dependency inversion (chapter 05) |
| **DRY / KISS / YAGNI** | don't repeat knowledge · keep it simple · don't build what you don't need yet |
| **Composition over inheritance** | assemble behaviour from parts (chapter 06) |
| **Program to an interface** | depend on `List`, not `ArrayList`; on `PaymentGateway`, not `StripeClient` |
| **Law of Demeter** | talk to friends, not strangers: avoid `a.getB().getC().doIt()` |
| **Tell, don't ask** | `account.withdraw(x)` rather than `if (account.getBalance() >= x) account.setBalance(…)` |
| **High cohesion, low coupling** | things that change together live together |

## 2. Creational patterns

| Pattern | Intent | JDK examples | Modern-Java form |
|---|---|---|---|
| **Singleton** | one instance, global access | `Runtime.getRuntime()`, `Desktop` | enum singleton or holder class; better: a DI container scope |
| **Factory Method** | subclasses or a static method decide which class to create | `List.of`, `Calendar.getInstance`, `NumberFormat.getInstance`, `Path.of` | static factories with descriptive names (`of`, `from`, `valueOf`, `newInstance`) |
| **Abstract Factory** | families of related objects | `DocumentBuilderFactory`, `javax.xml.*Factory`, `Executors` | interface of factory methods; `Supplier`s |
| **Builder** | construct complex objects step by step, immutable result | `StringBuilder`, `HttpRequest.newBuilder()`, `Stream.builder()`, `Locale.Builder` | records + builder or "withers"; telescoping constructors are the smell it fixes |
| **Prototype** | create by copying | `Object.clone()`, copy constructors | copy constructors / `copyOf` |

**Singleton, every variant and its attacks** (see `CreationalPatterns`):
1. Eager static final: simple, thread-safe, not lazy.
2. Lazy `synchronized getInstance()`: correct, contended lock on every call.
3. **Double-checked locking**: needs a `volatile` field (otherwise another thread can see a partially constructed object; JMM, concurrency module).
4. **Holder class** (initialisation-on-demand): lazy, thread-safe, lock-free via class initialisation.
5. **Enum**: also safe against reflection and serialization.

Attacks on non-enum singletons: reflection (`setAccessible` on the private constructor → guard with a flag that throws), serialization (→ `readResolve`), cloning (→ don't implement `Cloneable` or throw), multiple class loaders (one instance per loader).

Why singletons are often an anti-pattern: hidden global state, hard to test (can't substitute a fake), and they hide dependencies. Prefer dependency injection with a singleton *scope*.

## 3. Structural patterns

| Pattern | Intent | JDK examples |
|---|---|---|
| **Adapter** | make an incompatible interface fit | `Arrays.asList`, `InputStreamReader` (bytes → chars), `Collections.enumeration` |
| **Decorator** | add behaviour by wrapping, same interface | `BufferedInputStream`, `Collections.unmodifiableList/synchronizedList`, `Comparator.reversed()` |
| **Proxy** | control access to an object (lazy, remote, security, caching, logging) | `java.lang.reflect.Proxy`, RMI stubs, Spring AOP and JPA lazy loading (module 08) |
| **Composite** | treat individual objects and groups uniformly (trees) | AWT/Swing `Container`, `java.nio.file` paths, JSON trees |
| **Facade** | a simple interface over a complex subsystem | `java.net.http.HttpClient`, `javax.script.ScriptEngineManager`, SLF4J (library) |
| **Flyweight** | share immutable fine-grained objects | `Integer.valueOf` cache, string pool, `Boolean.TRUE`, enum constants |
| **Bridge** | separate abstraction from implementation so both vary independently | JDBC (`DriverManager` + `Driver`), SLF4J API + bindings, `Collections` views |

Decorator vs Proxy vs Adapter: decorator **adds** behaviour (same interface, stackable), proxy **controls access** (same interface, usually one level), adapter **changes** the interface.

## 4. Behavioural patterns

| Pattern | Intent | JDK examples / modern form |
|---|---|---|
| **Strategy** | interchangeable algorithms | `Comparator`, `ThreadPoolExecutor.RejectedExecutionHandler`; with lambdas a strategy is just a `Function` |
| **Observer** | notify subscribers of changes | `java.beans.PropertyChangeListener`, `Flow.Subscriber`, event buses, reactive streams |
| **Command** | an action as an object (queue, undo, log) | `Runnable`, `Callable`, `javax.swing.Action` |
| **Template Method** | a skeleton algorithm with overridable steps | `AbstractList`, `HttpServlet.service → doGet`, `InputStream.read(byte[])`; with lambdas: pass the steps as functions |
| **Iterator** | sequential access without exposing internals | `Iterator`, `Spliterator`, for-each |
| **State** | behaviour changes with internal state | enum-based state machines, sealed states + pattern switch |
| **Chain of Responsibility** | pass a request along handlers until one handles it | servlet `Filter`/`FilterChain`, logging handlers, Spring Security filter chain |
| **Visitor** | add operations to a type hierarchy without changing it | `FileVisitor`, `javax.lang.model.element.ElementVisitor`; modern form: sealed types + pattern switch (module 12) |
| **Mediator** | centralise communication between components | `java.util.Timer`, `ExecutorService`, MVC controllers, chat rooms |
| **Memento** | capture and restore state without breaking encapsulation | `Serializable` snapshots, undo stacks with immutable records |
| **Interpreter** | evaluate sentences of a small language | `java.util.regex.Pattern`, `java.text.Format`, the expression evaluator in module 12 |

## 5. Patterns that lambdas and records simplify
* Strategy, Command, Template Method → pass a `Function`, `Runnable` or `Consumer` instead of declaring a class hierarchy.
* Observer → `List<Consumer<Event>>`.
* Factory → `Map<String, Supplier<Shape>>` registry.
* Builder → records with withers for small types; keep builders for many optional parameters.
* Visitor → sealed interfaces + exhaustive pattern switches.
* Null Object / Optional → `Optional` return types.

## 6. Enterprise and concurrency patterns worth knowing
Dependency injection, Repository, Unit of Work, DTO, Service Layer, Circuit Breaker, Retry with backoff, Bulkhead, Rate Limiter, Saga, Outbox, CQRS, Event Sourcing; Producer–Consumer, Thread Pool, Future/Promise, Read–Write Lock, Immutable Object, Thread-per-request vs event loop (concurrency module, chapter 17).

## 7. Interview questions
1. **Which patterns does the JDK use?** See the tables (decorator in `java.io`, flyweight in `Integer.valueOf`, iterator, proxy, strategy via `Comparator`, template in `AbstractList`, builder in `StringBuilder`/`HttpRequest`).
2. **How do you write a thread-safe singleton? Which variant would you choose?** Enum or holder class; explain DCL and why it needs `volatile`.
3. **Decorator vs inheritance?** Decorators compose at run time and avoid a class explosion (BufferedGzipEncryptedStream…).
4. **Strategy vs State?** Same structure; a strategy is chosen by the client, a state changes itself as the object transitions.
5. **Factory Method vs Abstract Factory?** One product via an overridable method vs a family of related products via a factory object.
6. **What is dependency injection, and why is it better than a singleton?** Dependencies are passed in (constructor), so they're explicit and replaceable in tests.
7. **Design a parking lot / an elevator / a vending machine.** Identify entities, responsibilities and states; use enums or sealed types for states, strategies for pricing, and keep concurrency in mind (see `ParkingLotDesign`).

▶ Run: [`CreationalPatterns`](../src/main/java/com/javaprep/designpatterns/CreationalPatterns.java) · [`StructuralPatterns`](../src/main/java/com/javaprep/designpatterns/StructuralPatterns.java) · [`BehavioralPatterns`](../src/main/java/com/javaprep/designpatterns/BehavioralPatterns.java) · [`ParkingLotDesign`](../src/main/java/com/javaprep/designpatterns/ParkingLotDesign.java)

➡️ Next module: [17 — Interview Preparation](../../17-interview-prep/notes/26-Interview-Questions-By-Level.md)
