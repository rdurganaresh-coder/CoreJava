# 09 — Nested Classes: Static Nested, Inner, Local, Anonymous

```mermaid
graph TD
    N[Nested classes] --> S["static nested class<br/>no outer instance"]
    N --> I["inner classes<br/>(have an implicit Outer.this)"]
    I --> M["member inner class"]
    I --> L["local class<br/>(declared in a block)"]
    I --> A["anonymous class<br/>(declared + instantiated in one expression)"]
```

## 1. Static nested class
```java
public class Outer {
    private static int counter;
    private int instanceField;
    public static class Builder {                // no reference to an Outer instance
        void f() { counter++; /* instanceField++; ✘ no Outer instance */ }
    }
}
Outer.Builder b = new Outer.Builder();
```
Use it for helpers tightly bound to the outer class: builders, `Map.Entry`-style nodes (`HashMap.Node`, `LinkedList.Node`), private implementation classes. **Default choice** for nested classes: if it doesn't need the outer instance, make it static.

## 2. Member inner class
```java
public class Outer {
    private int x = 10;
    public class Inner {
        private int x = 20;
        void show(int x) {
            System.out.println(x);              // parameter (30)
            System.out.println(this.x);         // Inner.x (20)
            System.out.println(Outer.this.x);   // Outer.x (10)
        }
    }
}
Outer o = new Outer();
Outer.Inner in = o.new Inner();               // needs an outer instance
in.show(30);
```
* Every instance holds a hidden reference `this$0` to its outer instance (since JDK 18, javac omits it when the inner class never uses the outer instance; see `MemoryLeaksDemo` in module 13). **Memory leak risk**: a long-lived inner object (a listener, a callback, a cached iterator) keeps the outer object alive. A classic Android leak: a non-static Handler or AsyncTask holding an Activity.
* Since JDK 16 (JEP 395), inner classes may declare **static members** (previously only constants).
* Access to the outer class's private members: before JDK 11, javac generated synthetic `access$000` methods; since JDK 11 **nestmates** allow direct private access at the JVM level.

## 3. Local class
Declared inside a method or block; visible only there; can capture **effectively final** locals.
```java
void process(List<String> items, String prefix) {
    class Formatter { String fmt(String s) { return prefix + s; } }   // captures prefix
    Formatter f = new Formatter();
    items.forEach(s -> System.out.println(f.fmt(s)));
}
```
Local records, enums and interfaces (JDK 16) are implicitly **static**: they can't capture locals or `this`.

## 4. Anonymous class
```java
Comparator<String> byLen = new Comparator<>() {          // diamond with anonymous classes: JDK 9
    @Override public int compare(String a, String b) { return Integer.compare(a.length(), b.length()); }
};
Thread t = new Thread() { @Override public void run() { System.out.println("run"); } };
```
* No name, no constructor (use an instance initialiser block; constructor arguments go to the superclass constructor), extends one class **or** implements one interface.
* Compiled to `Outer$1.class`, `Outer$2.class`, ….
* Declared in an instance context, it's an inner class: it can capture the enclosing `this` (older javac versions always stored it, even when unused, so treat it as a potential leak).
* **Double-brace initialisation** anti-pattern: `new HashMap<>() {{ put("a", 1); }}` creates an anonymous subclass per use site, captures `this` (leaks), and breaks `equals` on `getClass()`. Use `Map.of`.

## 5. Why captured variables must be effectively final
The local class or lambda gets a **copy** of the value (stored in a synthetic field `val$prefix`). If the variable could change afterwards, the copy and the original would diverge, so Java forbids it rather than offering confusing semantics. Workarounds for a mutable counter: a one-element array, `AtomicInteger`, or (better) a stream reduction.

## 6. Anonymous class vs lambda

| | Anonymous class | Lambda |
|---|---|---|
| Target | any class or interface | functional interface only |
| `this` | the anonymous instance | the **enclosing** instance |
| Shadowing | can declare variables that shadow enclosing ones | can't redeclare an enclosing local |
| State | can have fields | no fields |
| Compilation | a separate `.class` file per anonymous class | `invokedynamic` + `LambdaMetafactory`; a hidden class spun at run time |
| Object identity | a new object per evaluation | non-capturing lambdas are typically a cached singleton |

## 7. Interview questions
1. **Static nested vs inner class?** Static nested has no outer-instance reference; inner does (`Outer.this`).
2. **How do you instantiate an inner class from outside?** `outer.new Inner()`.
3. **Can an anonymous class have a constructor?** No, but it can have an instance initialiser and pass arguments to its superclass constructor.
4. **Can an inner class access the outer's private fields?** Yes (nestmates in JDK 11+, synthetic accessors before).
5. **Why might an inner class cause a memory leak?** Its implicit reference keeps the outer object reachable.
6. **What does `this` mean inside a lambda?** The enclosing instance, not the lambda.

▶ Run: [`src/demos/NestedClassesDemo.java`](../src/main/java/com/javaprep/oop/NestedClassesDemo.java)

➡️ Next: [10 — Wrapper Classes & Autoboxing](../../05-wrappers-numbers/notes/10-Wrapper-Classes-Autoboxing.md)
