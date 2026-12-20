# Design Patterns ✎ Interview Notes

All 23 Gang of Four patterns · Java examples · JDK & Spring uses · traps full syllabus

★ The 3 families — learn the question each one answers

**One-liner:** A design pattern is a proven, reusable solution to a common design problem — a template you adapt, not code you copy. Named by the "Gang of Four" (Gamma, Helm, Johnson, Vlissides) in their 1994 book.

[Basics](#basics) [Principles](#solid) [Creational](#creational) [Structural](#structural) [Behavioral](#behavioral) [Look-alikes](#pairs) [In JDK & Spring](#spring) [Beyond GoF](#beyond) [Rapid Q&A](#qa) [Last-minute](#revise)

## Basics

- Every pattern has 4 parts: name · problem · solution · consequences (trade-offs).
- Patterns give a **shared vocabulary** — "use a Strategy here" says a lot in 3 words.
- Don't force them. Pattern-itis = adding patterns where a simple `if` works → more classes, less clarity.
- Most patterns = **composition + interfaces** to make code open for extension, closed for modification.

### How to answer any pattern question (4-step formula)

1. **Intent** in one line
2. **Problem** it solves (the pain without it)
3. **Structure** — draw the small diagram, name the roles
4. **Real example** from JDK / Spring / your project + one trade-off

UML key used in these notes → **▷ hollow triangle** = extends / implements (dashed = implements) · **→ open arrow** = uses / calls / has-a

## Principles behind the patterns

### SOLID

- S — Single Responsibility: one class, one reason to change.
- O — Open/Closed: open for extension, closed for modification → Strategy, Decorator, Observer.
- L — Liskov Substitution: a subclass must work wherever the parent works (Square-extends-Rectangle breaks it).
- I — Interface Segregation: many small interfaces > one fat interface.
- D — Dependency Inversion: depend on abstractions, not concrete classes → basis of Spring DI.

### Also say these

- **Composition over inheritance** — "has-a" is more flexible than "is-a".
- **Program to an interface**, not an implementation.
- **Encapsulate what varies** — find what changes, put it behind an interface.
- DRY · KISS · YAGNI · loose coupling, high cohesion.

## Creational patterns

[Singleton](#singleton) [Factory Method](#factory) [Abstract Factory](#abstract-factory) [Builder](#builder) [Prototype](#prototype)

### 1.Singleton

Only one instance of a class, with a global access point.

- **Use when:** one shared thing — config, cache, logger, connection pool manager.
- **JDK:** `Runtime.getRuntime()`, `Desktop.getDesktop()`.
- **Cons:** global state, hidden dependencies, hard to unit test, breaks SRP (manages own lifecycle).

```
// ✓ Best: Bill Pugh / holder idiom — lazy + thread-safe, no locks
public final class Config {
    private Config() { }
    private static class Holder { static final Config INSTANCE = new Config(); }
    public static Config getInstance() { return Holder.INSTANCE; }
}

// ✓ Double-checked locking — volatile is MUST (stops half-built object being seen)
private static volatile Config instance;
public static Config getInstance() {
    if (instance == null) {
        synchronized (Config.class) {
            if (instance == null) instance = new Config();
        }
    }
    return instance;
}

// ✓✓ Safest (Effective Java): enum — beats reflection AND serialization
public enum AppCache { INSTANCE; public void put(String k, Object v) { … } }
```

**Ways to break a Singleton (asked a lot!):**\
① Reflection → throw in constructor if instance exists\
② Serialization → add `readResolve()` returning INSTANCE\
③ Cloning → override `clone()` to throw\
④ Multiple class loaders\
Enum fixes ①②③.

**Spring singleton ≠ GoF singleton** → Spring = one bean per container (you can still `new` it); GoF = one per class loader.

### 2.Factory Method

Let subclasses decide which object to create — client asks a method, not `new`.

- **Use when:** the exact class isn't known until runtime, or you want to hide creation logic.
- **JDK / Spring:** `Collection.iterator()`, `NumberFormat.getInstance()`, Spring `FactoryBean`, `BeanFactory.getBean()`.

```
interface Notification { void send(String msg); }
class EmailNotification implements Notification { public void send(String m) { … } }
class SmsNotification   implements Notification { public void send(String m) { … } }

// "Simple factory" (static) — most common in interviews
class NotificationFactory {
    static Notification create(String type) {
        return switch (type) {
            case "EMAIL" -> new EmailNotification();
            case "SMS"   -> new SmsNotification();
            default -> throw new IllegalArgumentException(type);
        };
    }
}

// True GoF Factory Method — subclass overrides the creator method
abstract class Dialog {
    abstract Button createButton();               // factory method
    void render() { createButton().draw(); }      // uses product, doesn't know which
}
class WindowsDialog extends Dialog { Button createButton() { return new WinButton(); } }
```

**Clear the confusion:** *Simple Factory* = one class with a switch (not an official GoF pattern). *Factory Method* = inheritance, subclass picks the product.

### 3.Abstract Factory

A factory of factories — creates **families** of related objects that must be used together.

- **Use when:** products come in matching sets — Windows vs Mac UI, AWS vs Azure clients, MySQL vs Postgres DAOs.
- **JDK:** `DocumentBuilderFactory`, `TransformerFactory`, JDBC `Connection` (makes Statements, matching driver).
- **Cons:** adding a new *product type* (e.g. Slider) means changing every factory.

```
interface GUIFactory { Button createButton(); Checkbox createCheckbox(); }
class WinFactory implements GUIFactory {
    public Button createButton()     { return new WinButton(); }
    public Checkbox createCheckbox() { return new WinCheckbox(); }
}
class App {
    App(GUIFactory f) { f.createButton().draw(); f.createCheckbox().draw(); } // never mixes Win + Mac
}
```

### 4.Builder

Build a complex object step by step; same steps can make different results.

- **Problem:** telescoping constructors — `new Pizza(true, false, true, null, 2)` 😵 unreadable, error-prone.
- **Use when:** many optional fields, immutable objects, validation before creation.
- **JDK / libs:** `StringBuilder`, `HttpRequest.newBuilder()`, `Stream.Builder`, Lombok `@Builder`, Spring `UriComponentsBuilder`, `MockMvcRequestBuilders`.

```
public final class User {
    private final String name;   // required
    private final int age;       // optional
    private final String phone;  // optional
    private User(Builder b) { name = b.name; age = b.age; phone = b.phone; }

    public static Builder builder(String name) { return new Builder(name); }
    public static class Builder {
        private final String name; private int age; private String phone;
        private Builder(String name) { this.name = name; }
        public Builder age(int a)      { this.age = a; return this; }   // return this → chaining
        public Builder phone(String p) { this.phone = p; return this; }
        public User build() {
            if (age < 0) throw new IllegalStateException("age");        // validate once
            return new User(this);
        }
    }
}
User u = User.builder("Amit").age(25).phone("98xxxx").build();
```

**Builder vs Factory:** Factory = which object (one call). Builder = how to assemble one complex object (many steps).

### 5.Prototype

Create new objects by copying an existing one (clone) instead of building from scratch.

- **Use when:** creation is costly (DB / network / heavy setup) and objects differ only a little.
- **JDK / Spring:** `Object.clone()` + `Cloneable`, copy constructors, Spring `@Scope("prototype")` (new bean each time — similar idea, different mechanism).

```
class Shape implements Cloneable {
    List<Point> points = new ArrayList<>();
    @Override public Shape clone() {
        try {
            Shape copy = (Shape) super.clone();       // shallow: same list reference!
            copy.points = new ArrayList<>(points);    // deep copy the mutable parts
            return copy;
        } catch (CloneNotSupportedException e) { throw new AssertionError(e); }
    }
}
```

Shallow vs deep copy — shallow shares inner objects (change one, both change); deep copies them too. Prefer a **copy constructor** over `clone()` in modern Java (clone is considered broken by Effective Java).

## Structural patterns

[Adapter](#adapter) [Bridge](#bridge) [Composite](#composite) [Decorator](#decorator) [Facade](#facade) [Flyweight](#flyweight) [Proxy](#proxy)

### 6.Adapter

Make incompatible interfaces work together — like a travel plug adapter.

- **Use when:** plugging in a legacy class or 3rd-party library whose methods don't match what your code expects.
- **JDK / Spring:** `Arrays.asList()`, `InputStreamReader` (byte stream → char reader), Spring MVC `HandlerAdapter`.
- **Two kinds:** object adapter (composition ✓ preferred) · class adapter (inheritance).

```
interface PaymentGateway { void pay(double rupees); }          // what our app uses
class LegacyPayPal { void makePayment(String usd) { … } }      // can't change it

class PayPalAdapter implements PaymentGateway {
    private final LegacyPayPal paypal = new LegacyPayPal();
    public void pay(double rupees) {
        paypal.makePayment(String.valueOf(rupees / 83.0));    // translate the call
    }
}
```

### 7.Bridge

Split abstraction from implementation so both can grow independently.

- **Problem:** class explosion — RedCircle, BlueCircle, RedSquare, BlueSquare… (M × N classes). Bridge → M + N.
- **Use when:** two dimensions vary: shape × color, notification × channel, remote × device.
- **JDK:** JDBC — the `Connection`/`Statement` API (abstraction) vs each vendor's driver (implementation).

```
interface Color { String fill(); }
class Red implements Color { public String fill() { return "red"; } }

abstract class Shape {
    protected final Color color;              // ← the bridge (composition)
    Shape(Color c) { this.color = c; }
    abstract String draw();
}
class Circle extends Shape {
    Circle(Color c) { super(c); }
    String draw() { return "Circle in " + color.fill(); }
}
new Circle(new Red()).draw();
```

**Bridge vs Adapter:** Bridge is designed up front to keep things separate. Adapter is a retrofit to make existing things fit.

### 8.Composite

Treat a single object and a group of objects the same way — tree structures.

- **Use when:** part-whole hierarchies — file system, org chart, menu with sub-menus, UI containers.
- **JDK:** Swing `Container` extends `Component`; JSF / DOM nodes.

```
interface FileSystemItem { long size(); }
class File implements FileSystemItem {
    private final long bytes; File(long b) { bytes = b; }
    public long size() { return bytes; }                       // leaf
}
class Folder implements FileSystemItem {
    private final List<FileSystemItem> children = new ArrayList<>();
    void add(FileSystemItem i) { children.add(i); }
    public long size() {                                       // recursion
        return children.stream().mapToLong(FileSystemItem::size).sum();
    }
}
```

### 9.Decorator

Add behaviour to an object at runtime by wrapping it — no subclass explosion.

- **Use when:** optional add-ons that combine freely — toppings, logging, compression, encryption.
- **JDK:** java.io — `new BufferedReader(new InputStreamReader(new FileInputStream(f)))`; `Collections.unmodifiableList()`, `synchronizedList()`; `HttpServletRequestWrapper`.
- **Key rule:** decorator **implements the same interface** AND **holds** one of it.

```
interface Coffee { double cost(); }
class SimpleCoffee implements Coffee { public double cost() { return 100; } }

abstract class CoffeeDecorator implements Coffee {          // is-a Coffee
    protected final Coffee inner;                           // has-a Coffee
    CoffeeDecorator(Coffee c) { inner = c; }
}
class Milk extends CoffeeDecorator {
    Milk(Coffee c) { super(c); }
    public double cost() { return inner.cost() + 20; }
}
class Sugar extends CoffeeDecorator {
    Sugar(Coffee c) { super(c); }
    public double cost() { return inner.cost() + 10; }
}
Coffee order = new Milk(new Sugar(new SimpleCoffee()));   // 130
```

### 10.Facade

One simple front door to a complex subsystem.

- **Use when:** clients need only a few common operations of a messy subsystem; to reduce coupling between layers.
- **Examples:** SLF4J (over Logback / Log4j), Spring `JdbcTemplate` (hides Connection / Statement / ResultSet), a service layer method like `placeOrder()`.
- Subsystem classes are **still accessible** — facade doesn't lock them away.

```
class OrderFacade {
    private final InventoryService inv; private final PaymentService pay; private final ShippingService ship;
    OrderFacade(InventoryService i, PaymentService p, ShippingService s) { inv = i; pay = p; ship = s; }

    public String placeOrder(Cart cart) {
        inv.reserve(cart.items());
        pay.charge(cart.total());
        return ship.schedule(cart.address());     // client calls 1 method, not 3 services
    }
}
```

### 11.Flyweight

Save memory by sharing the common (intrinsic) part of many similar objects.

- **Intrinsic state** = shared, immutable (tree type, font glyph) · **Extrinsic state** = unique, passed in (x, y position).
- **JDK:** Integer cache `Integer.valueOf()` for −128..127, String pool / `intern()`, `Boolean.valueOf()`.
- **Use when:** huge numbers of objects — game particles, characters in an editor, map markers.

```
record TreeType(String name, String color) { }              // intrinsic, immutable
class TreeFactory {
    private static final Map<String, TreeType> cache = new ConcurrentHashMap<>();
    static TreeType of(String name, String color) {
        return cache.computeIfAbsent(name + color, k -> new TreeType(name, color));
    }
}
record Tree(int x, int y, TreeType type) { }                // extrinsic + shared ref
```

**Classic trap:** `Integer a = 127, b = 127; a == b` → true (cached). With 128 → false. Always use `equals()`!

### 12.Proxy

A stand-in that controls access to the real object.

- **Types:** virtual (lazy load) · protection (security check) · remote (RMI / gRPC stub) · caching · logging.
- **Spring:** AOP — `@Transactional`, `@Cacheable`, `@Async`, `@PreAuthorize` all work through proxies. Hibernate lazy loading = proxy.
- **JDK dynamic proxy** (needs an interface) vs **CGLIB** (subclass, Spring Boot default).

```
interface Image { void display(); }
class RealImage implements Image {
    RealImage(String file) { /* heavy disk load */ }
    public void display() { … }
}
class LazyImageProxy implements Image {
    private final String file; private RealImage real;
    LazyImageProxy(String f) { file = f; }
    public void display() {
        if (real == null) real = new RealImage(file);   // load only when needed
        real.display();
    }
}
```

**Spring trap — self-invocation:** calling a `@Transactional` method from inside the same class skips the proxy → no transaction! Also `final`/`private` methods can't be proxied.

## Behavioral patterns

[Chain of Resp.](#chain) [Command](#command) [Interpreter](#interpreter) [Iterator](#iterator) [Mediator](#mediator) [Memento](#memento) [Observer](#observer) [State](#state) [Strategy](#strategy) [Template Method](#template) [Visitor](#visitor)

### 13.Chain of Responsibility

Pass a request along a chain of handlers; each handles it or passes it on.

- **Use when:** several objects may handle a request, decided at runtime — validation steps, approval levels (manager → director → CEO), support tiers.
- **JDK / Spring:** Servlet `FilterChain`, Spring Security filter chain, Spring MVC `HandlerInterceptor`s, `java.util.logging` handlers.

```
abstract class Approver {
    private Approver next;
    Approver setNext(Approver n) { this.next = n; return n; }
    void approve(double amount) {
        if (canApprove(amount)) System.out.println(getClass().getSimpleName() + " approved");
        else if (next != null) next.approve(amount);
        else throw new IllegalStateException("nobody can approve " + amount);
    }
    abstract boolean canApprove(double amount);
}
class Manager  extends Approver { boolean canApprove(double a) { return a <= 10_000; } }
class Director extends Approver { boolean canApprove(double a) { return a <= 1_00_000; } }

Approver chain = new Manager(); chain.setNext(new Director());
chain.approve(50_000);   // Director approved
```

### 14.Command

Wrap a request as an object → queue it, log it, undo it.

- **Roles:** Invoker (button / remote) → Command (execute, undo) → Receiver (does the real work).
- **Use when:** undo / redo, task queues, scheduling, macro recording, transactions.
- **JDK:** `Runnable`, `Callable` submitted to an `ExecutorService`; Swing `Action`.

```
interface Command { void execute(); void undo(); }
class LightOnCommand implements Command {
    private final Light light; LightOnCommand(Light l) { light = l; }
    public void execute() { light.on(); }
    public void undo()    { light.off(); }
}
class Remote {
    private final Deque<Command> history = new ArrayDeque<>();
    void press(Command c) { c.execute(); history.push(c); }
    void undo() { if (!history.isEmpty()) history.pop().undo(); }
}
```

### 15.Interpreter

Define a grammar and evaluate sentences of a small language as a tree of expressions.

- **Use when:** simple rule languages — search filters, rule engines, math expressions.
- **Real:** `java.util.regex.Pattern`, Spring SpEL (`@PreAuthorize("hasRole('X')")`), SQL parsers, `java.text.Format`.
- **Cons:** big grammars → too many classes; use a parser generator (ANTLR) instead. Least asked GoF pattern.

```
interface Expr { boolean interpret(String context); }
record Contains(String word) implements Expr {
    public boolean interpret(String c) { return c.contains(word); }
}
record And(Expr l, Expr r) implements Expr {
    public boolean interpret(String c) { return l.interpret(c) && r.interpret(c); }
}
new And(new Contains("java"), new Contains("spring")).interpret("java spring dev"); // true
```

### 16.Iterator

Walk through a collection without exposing its insides.

- **JDK:** `Iterator` / `Iterable` — enables the for-each loop; `Spliterator` for streams.
- Fail-fast (ArrayList, HashMap) → modifying while iterating throws `ConcurrentModificationException`. Use `iterator.remove()` or `removeIf()`.
- Fail-safe / weakly consistent (ConcurrentHashMap, CopyOnWriteArrayList) → no exception, may not see latest changes.

```
class Playlist implements Iterable<Song> {
    private final Song[] songs;
    Playlist(Song... s) { songs = s; }
    public Iterator<Song> iterator() {
        return new Iterator<>() {
            int i = 0;
            public boolean hasNext() { return i < songs.length; }
            public Song next() {
                if (!hasNext()) throw new NoSuchElementException();
                return songs[i++];
            }
        };
    }
}
for (Song s : playlist) { … }   // works because of Iterable
```

### 17.Mediator

Objects talk through a central hub instead of directly to each other.

- **Problem:** N objects all referencing each other → N×(N−1) links, spaghetti. Mediator → N links.
- **Examples:** air-traffic control tower, chat room, UI form where fields enable / disable each other, Spring MVC `DispatcherServlet` coordinating handlers and views.
- **Risk:** mediator turns into a "God object". Keep it focused.

```
class ChatRoom {
    private final List<User> users = new ArrayList<>();
    void join(User u) { users.add(u); }
    void send(String msg, User from) {
        users.stream().filter(u -> u != from).forEach(u -> u.receive(msg));
    }
}
class User {
    private final ChatRoom room; User(ChatRoom r) { room = r; r.join(this); }
    void send(String m) { room.send(m, this); }   // knows only the room, not other users
    void receive(String m) { … }
}
```

### 18.Memento

Save and restore an object's state snapshot without breaking encapsulation.

- **Roles:** Originator (creates / restores) · Memento (immutable snapshot) · Caretaker (stores history, never looks inside).
- **Use when:** undo, checkpoints, game save, rollback of a form wizard.
- **Cons:** memory — snapshots of big objects pile up; limit history size.

```
class Editor {
    private String text = "";
    void type(String s) { text += s; }
    Memento save() { return new Memento(text); }
    void restore(Memento m) { text = m.text(); }
    record Memento(String text) { }               // immutable snapshot
}
Deque<Editor.Memento> history = new ArrayDeque<>();   // caretaker
history.push(editor.save()); editor.type("oops");
editor.restore(history.pop());                         // undo
```

**Command vs Memento for undo:** Command stores *how to reverse an action*; Memento stores *the whole old state*.

### 19.Observer

When one object changes, all its subscribers are notified automatically (one-to-many).

- **Use when:** event systems, notifications, UI listeners, stock price updates.
- **JDK / Spring:** `PropertyChangeListener`, Swing listeners, Spring ApplicationEventPublisher + `@EventListener`, `@TransactionalEventListener`, Reactor / RxJava.
- `java.util.Observable` is deprecated (since Java 9) — don't use it.
- **Watch out:** memory leaks if observers never unsubscribe; notification order not guaranteed; slow observer blocks others (make async).

```
interface Subscriber { void update(String video); }
class Channel {
    private final List<Subscriber> subs = new CopyOnWriteArrayList<>();
    void subscribe(Subscriber s)   { subs.add(s); }
    void unsubscribe(Subscriber s) { subs.remove(s); }
    void upload(String video)      { subs.forEach(s -> s.update(video)); }   // push model
}

// Spring style
@Component class OrderService {
    private final ApplicationEventPublisher events;
    OrderService(ApplicationEventPublisher e) { events = e; }
    void place(Order o) { /* save */ events.publishEvent(new OrderPlaced(o.id())); }
}
@Component class EmailListener {
    @EventListener void on(OrderPlaced e) { /* send mail */ }
}
```

**Observer vs Pub/Sub:** Observer → subject knows its observers directly, same process. Pub/Sub → a broker (Kafka, RabbitMQ) in the middle; publisher and subscriber don't know each other.

### 20.State

Object changes its behaviour when its internal state changes — looks like it changed class.

- **Problem:** huge `if (state == DRAFT) … else if (state == PUBLISHED) …` in every method.
- **Use when:** order lifecycle, vending machine, ATM, traffic light, TCP connection, document workflow.
- **Spring:** Spring State Machine project; simple cases → enum with abstract methods.

```
interface DocState { DocState publish(); DocState reject(); }
class Draft implements DocState {
    public DocState publish() { return new Moderation(); }
    public DocState reject()  { return this; }
}
class Moderation implements DocState {
    public DocState publish() { return new Published(); }
    public DocState reject()  { return new Draft(); }
}
class Published implements DocState {
    public DocState publish() { return this; }
    public DocState reject()  { throw new IllegalStateException("already live"); }
}
class Document {
    private DocState state = new Draft();
    void publish() { state = state.publish(); }    // no if-else here
}
```

### 21.Strategy

A family of interchangeable algorithms; pick one at runtime.

- **Use when:** many ways to do one job — payment methods, sorting, discounts, compression, routing.
- **JDK / Spring:** Comparator passed to `sort()`, `ThreadPoolExecutor` rejection policies, Spring `PasswordEncoder`, `Resource` loading strategies.
- Kills if-else / switch chains → **Open/Closed**: new strategy = new class, no edits.

```
interface PaymentStrategy { void pay(double amt); String type(); }
@Component class UpiPayment  implements PaymentStrategy { public void pay(double a) { … } public String type() { return "UPI"; } }
@Component class CardPayment implements PaymentStrategy { public void pay(double a) { … } public String type() { return "CARD"; } }

// ★ Spring trick: inject ALL strategies, pick by key — zero if-else
@Service class Checkout {
    private final Map<String, PaymentStrategy> byType;
    Checkout(List<PaymentStrategy> all) {
        byType = all.stream().collect(Collectors.toMap(PaymentStrategy::type, s -> s));
    }
    void pay(String type, double amt) { byType.get(type).pay(amt); }
}

// Java 8+: strategies are often just lambdas
list.sort(Comparator.comparing(Employee::salary).reversed());
```

**Strategy vs State:** Strategy → client chooses the algorithm, strategies don't know each other. State → object switches itself, states know the next state.

### 22.Template Method

Parent fixes the skeleton of an algorithm; subclasses fill in some steps.

- **Hook** = optional step with a default (empty) body that subclasses may override.
- **JDK / Spring:** `HttpServlet.service()` → calls your `doGet()`/`doPost()`; `AbstractList`; Spring JdbcTemplate, RestTemplate, TransactionTemplate (callback flavour — pass a lambda instead of subclassing).
- "Hollywood principle": *don't call us, we'll call you*.

```
abstract class DataParser {
    public final void parse(String path) {   // final → skeleton can't be changed
        String raw = read(path);
        List<Row> rows = parseRows(raw);      // varies
        if (shouldValidate()) validate(rows); // hook
        save(rows);
    }
    private String read(String p) { … }
    protected abstract List<Row> parseRows(String raw);
    protected boolean shouldValidate() { return true; }
    private void validate(List<Row> r) { … }
    private void save(List<Row> r) { … }
}
class CsvParser extends DataParser { protected List<Row> parseRows(String raw) { … } }
```

**Template vs Strategy:** Template = inheritance, varies *parts* of an algorithm. Strategy = composition, swaps the *whole* algorithm.

### 23.Visitor

Add new operations to a set of classes without changing those classes.

- **Trick:** double dispatch — `element.accept(visitor)` calls `visitor.visit(this)`, so the right method is chosen by *both* types.
- **Use when:** class set is stable but operations keep growing — tax / shipping on cart items, compilers walking an AST, report exports.
- **JDK:** `FileVisitor` with `Files.walkFileTree()`, annotation processing `ElementVisitor`.
- **Cons:** adding a new *element* class means updating every visitor. Java 21 sealed interfaces + pattern-matching `switch` often replace it.

```
interface Item { double accept(Visitor v); }
record Book(double price)  implements Item { public double accept(Visitor v) { return v.visit(this); } }
record Fruit(double kg)    implements Item { public double accept(Visitor v) { return v.visit(this); } }

interface Visitor { double visit(Book b); double visit(Fruit f); }
class TaxVisitor implements Visitor {
    public double visit(Book b)  { return b.price() * 0.05; }
    public double visit(Fruit f) { return 0; }              // new operation, items untouched
}
double tax = cart.stream().mapToDouble(i -> i.accept(new TaxVisitor())).sum();
```

## Look-alike pairs (interview favourites)

| Pair | The difference in one line |
| --- | --- |
| Adapter · Decorator · Proxy | All wrap an object. Adapter changes the interface; Decorator adds behaviour, same interface; Proxy controls access, same interface. |
| Factory Method · Abstract Factory · Builder | One product via subclass · a family of products · one complex product built step by step. |
| Strategy · State | Client picks the algorithm · object switches its own state. |
| Strategy · Template Method | Composition, whole algorithm swapped · inheritance, only steps change. |
| Strategy · Command | *How* to do a job · *what* job to do (can be queued / undone). |
| Facade · Mediator | One-way simplified entry into a subsystem · two-way hub between peers. |
| Facade · Adapter | New simpler interface over many classes · makes one existing interface match another. |
| Bridge · Adapter | Designed early to keep two hierarchies apart · added later to make things fit. |
| Composite · Decorator | Both recursive. Composite = tree of many children · Decorator = a chain of one wrapped object. |
| Observer · Pub/Sub | Direct list of listeners · broker in the middle, fully decoupled. |
| Chain of Resp. · Decorator | A handler may **stop** the request · every decorator always passes it on. |
| Prototype · Spring prototype scope | Clone an existing object · container creates a fresh bean each request. |

## Where they live in the JDK & Spring

| Pattern | JDK | Spring |
| --- | --- | --- |
| Singleton | `Runtime` | default bean scope |
| Factory | `Calendar.getInstance()`, `List.of()` | `BeanFactory`, `FactoryBean` |
| Builder | `StringBuilder`, `HttpRequest.Builder` | `UriComponentsBuilder`, `ResponseEntity.ok()…` |
| Proxy | `java.lang.reflect.Proxy` | AOP: `@Transactional`, `@Cacheable` |
| Decorator | `java.io` streams | `BeanPostProcessor` wrapping beans |
| Adapter | `InputStreamReader` | `HandlerAdapter` |
| Template Method | `AbstractList`, `HttpServlet` | `JdbcTemplate`, `RestTemplate` |
| Observer | `PropertyChangeListener` | `ApplicationEvent`, `@EventListener` |
| Strategy | `Comparator` | `PasswordEncoder`, `ResourceLoader` |
| Chain of Resp. | `FilterChain` | Security filters, interceptors |
| Flyweight | `Integer.valueOf`, String pool | — |
| Front Controller | — | `DispatcherServlet` |

## Beyond GoF — also asked

### Enterprise / architecture

- **Dependency Injection / IoC** — framework creates and passes dependencies; constructor injection preferred (immutable, testable).
- **MVC** — Model (data) · View (UI) · Controller (handles input). Spring MVC.
- **Front Controller** — one entry point for all requests → `DispatcherServlet`.
- **Repository / DAO** — hide persistence behind an interface (`JpaRepository`). DAO = table-oriented, Repository = domain-collection-oriented.
- **DTO** — plain object to carry data between layers / over the network (Java `record`s are ideal).
- **Service Locator** — registry you ask for dependencies; considered an anti-pattern vs DI (hidden dependencies).
- **Null Object** — return a "do-nothing" object instead of `null` (or use `Optional`).

### Microservices

- API Gateway — single entry, routing, auth, rate limit (Spring Cloud Gateway).
- Circuit Breaker — stop calling a failing service; states closed → open → half-open (Resilience4j).
- Saga — distributed transaction as local steps + compensating actions (choreography vs orchestration).
- CQRS — separate write model and read model. **Event Sourcing** — store events, not current state.
- **Transactional Outbox** — save event in same DB transaction, publish later → no lost messages.
- **Database per service**, **Strangler Fig** (migrate monolith piece by piece), **Sidecar**, **Bulkhead**, **Retry with backoff**.

### Anti-patterns to name

- God Object · Spaghetti code · Golden Hammer ("Singleton everywhere") · Lava flow (dead code nobody dares remove) · Copy-paste programming · Premature optimisation.

## Rapid-fire Q & A

1. **Why are design patterns useful?** → proven solutions, shared vocabulary, flexible & maintainable code.
2. **Thread-safe Singleton?** → holder idiom, double-checked locking with `volatile`, or enum.
3. **Why `volatile` in DCL?** → prevents instruction reordering, so no thread sees a half-constructed object.
4. **Is Singleton an anti-pattern?** → can be: global state, hard to test. Prefer DI-managed single beans.
5. **Factory vs Abstract Factory?** → one product vs a family of related products.
6. **When Builder over constructors?** → 4+ params, many optional, immutability, validation.
7. **Decorator vs inheritance?** → decorators combine at runtime; inheritance is fixed at compile time and explodes into many subclasses.
8. **How does Spring `@Transactional` work?** → proxy pattern via AOP wraps the bean, begins / commits / rolls back around the call.
9. **JDK proxy vs CGLIB?** → JDK needs an interface; CGLIB subclasses the class (can't proxy final).
10. **Remove a long if-else on type?** → Strategy (+ Map of strategies) or polymorphism / State.
11. **Observer pattern in Spring?** → `ApplicationEventPublisher` + `@EventListener`.
12. **Which patterns are in java.io?** → Decorator (buffered streams), Adapter (InputStreamReader).
13. **What is double dispatch?** → choosing a method by two runtime types — Visitor's `accept` + `visit`.
14. **Patterns for undo?** → Command (reverse the action) or Memento (restore snapshot).
15. **Which pattern is the Spring Security filter chain?** → Chain of Responsibility (+ Proxy for DelegatingFilterProxy).
16. **Composition over inheritance — example?** → Strategy / Decorator / Bridge all use has-a instead of extends.
17. **Design a parking lot / elevator / vending machine?** → State (machine states), Strategy (pricing / scheduling), Factory (vehicle / slot types), Singleton (the lot), Observer (display boards).
18. **Design a logger?** → Singleton / DI bean + Chain (levels) + Strategy (appenders) + Facade (SLF4J).

## Last-minute revision ✓

★ **Creational (5)** → "Some Awesome Folks Build Prototypes" = Singleton, Abstract Factory, Factory Method, Builder, Prototype

★ **Structural (7)** → "A Bridge Can Decorate Fancy Flying Planes" = Adapter, Bridge, Composite, Decorator, Facade, Flyweight, Proxy

★ **Behavioral (11)** → "CC II MM O SS TV" = Chain, Command · Interpreter, Iterator · Mediator, Memento · Observer · State, Strategy · Template, Visitor

| Pattern | Remember it as… |
| --- | --- |
| Singleton | one president |
| Factory Method | pizza shop decides which pizza |
| Abstract Factory | IKEA furniture sets that match |
| Builder | Subway sandwich, step by step |
| Prototype | photocopy |
| Adapter | travel plug |
| Bridge | TV remote ↔ any TV brand |
| Composite | folders in folders |
| Decorator | coffee + milk + sugar |
| Facade | hotel reception |
| Flyweight | shared tree textures in a game |
| Proxy | security guard / credit card for cash |
| Chain of Resp. | leave approval: manager → HR → director |
| Command | restaurant order slip |
| Interpreter | calculator reading "2 + 3" |
| Iterator | TV channel next button |
| Mediator | air-traffic control |
| Memento | Ctrl + Z snapshot |
| Observer | YouTube subscribe bell |
| State | traffic light |
| Strategy | Google Maps: car / bike / walk |
| Template Method | recipe with fixed steps |
| Visitor | tax officer visiting different shops |

**Topper tip:** never just define a pattern — draw the 3-box diagram + give one JDK/Spring example + one trade-off. That's what separates a 6/10 answer from a 10/10. All the best! ✌