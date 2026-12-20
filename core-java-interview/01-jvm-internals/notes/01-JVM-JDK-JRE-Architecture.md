# 01 — JDK, JRE, JVM and How Java Code Runs

## 1. The three layers

```
┌──────────────────────────── JDK (Java Development Kit) ────────────────────────────┐
│  javac  java  jar  javadoc  jshell  jlink  jpackage  jdeps  jcmd  jstack  jmap  jfr  │
│  ┌──────────────────────── Runtime (formerly "JRE") ──────────────────────────┐     │
│  │  Class libraries: java.base, java.sql, java.net.http, …  (modules, JDK 9+) │     │
│  │  ┌──────────────────────── JVM (HotSpot) ────────────────────────────┐     │     │
│  │  │ Class loader subsystem · Runtime data areas · Execution engine     │     │     │
│  │  │ (interpreter + C1/C2 JIT) · Garbage collectors · JNI / FFM         │     │     │
│  │  └────────────────────────────────────────────────────────────────────┘     │     │
│  └──────────────────────────────────────────────────────────────────────────────┘     │
└──────────────────────────────────────────────────────────────────────────────────────┘
```

| Term | What it is |
|---|---|
| **JVM** | an abstract machine *specification* (JVMS) plus implementations (HotSpot, OpenJ9, GraalVM). It executes **bytecode**, not Java. |
| **JRE** | JVM + class libraries. Since JDK 11 there's no separate JRE download; you build a trimmed runtime with **`jlink`**. |
| **JDK** | the runtime + development tools (compiler, debugger, profilers). |
| **Bytecode** | the instruction set of the JVM, stored in `.class` files. It's the same on every OS: "write once, run anywhere". |

Kotlin, Scala, Groovy and Clojure also compile to bytecode, which is why they run on the JVM.

## 2. From source to running machine code

```mermaid
flowchart LR
    A[Hello.java] -->|javac: parse, attribute, desugar, generate| B[Hello.class<br/>bytecode + constant pool]
    B -->|java Hello| C[Class loader<br/>load → link → init]
    C --> D[Interpreter<br/>bytecode by bytecode]
    D -->|method hot: invocation & loop counters| E[C1 JIT<br/>fast compile, profiling]
    E -->|still hot + profile| F[C2 JIT<br/>aggressive optimisation]
    F -->|assumption broken| G[Deoptimise → back to interpreter]
    G --> D
```

`javac` does almost **no optimisation**; it only folds constants and desugars (enhanced for, autoboxing, lambdas, string switch, records). The real optimisation happens at run time in the JIT, which can use **profile data** no static compiler has (which branch is taken, which concrete class a virtual call actually sees).

Single-file launch (JDK 11, JEP 330): `java Hello.java` compiles in memory and runs. Multi-file source programs (JDK 22, JEP 458): `java Main.java` can reference other source files in the same directory. Compact source files and instance `main` (final in JDK 25, JEP 512):

```java
void main() {                 // no class declaration, no static, no String[] args
    IO.println("Hello");       // java.lang.IO (JDK 25)
}
```

## 3. Inside a `.class` file

```
ClassFile {
  u4 magic = 0xCAFEBABE
  u2 minor_version, major_version     // 65 = Java 21, 69 = Java 25, 71 = Java 27
  constant_pool[]                      // strings, class refs, method refs, numbers, bootstrap methods
  access_flags, this_class, super_class, interfaces[]
  fields[], methods[]                   // methods carry a Code attribute: max_stack, max_locals, bytecode
  attributes[]                         // SourceFile, InnerClasses, NestMembers, Record, PermittedSubclasses, BootstrapMethods…
}
```

See it with `javap -c -v Hello.class`. Example: `int add(int a, int b) { return a + b; }` compiles to:

```
iload_1      // push local 1 (a)
iload_2      // push local 2 (b)
iadd         // pop two, push sum
ireturn
```

The JVM is a **stack machine**: operands live on a per-frame operand stack, not in registers. `src/custom/MyMiniJVM.java` implements a small interpreter in exactly this style.

**The five invoke instructions**

| Instruction | Used for | Dispatch |
|---|---|---|
| `invokestatic` | static methods | none (direct) |
| `invokespecial` | constructors, `private` (pre-JDK 11), `super.m()` | none (direct) |
| `invokevirtual` | instance methods on classes | vtable |
| `invokeinterface` | methods called through an interface type | itable search |
| `invokedynamic` | lambdas, string concatenation (JDK 9+), records' equals/hashCode/toString, pattern switch | a bootstrap method links the call site once, at first execution |

## 4. Runtime data areas

```
                 shared by all threads                              per thread
┌──────────────────────────────────────────────┐   ┌────────────────────────────────────┐
│ HEAP  (objects, arrays; GC-managed)           │   │ PC register (current bytecode idx)  │
│  ├─ Young: Eden + Survivor S0/S1              │   │ JVM stack: one FRAME per call        │
│  └─ Old (tenured)    [G1/ZGC use regions]     │   │   ├─ local variable array           │
├──────────────────────────────────────────────┤   │   ├─ operand stack                  │
│ METASPACE (native memory, JDK 8+)             │   │   └─ ref to constant pool, return   │
│  class metadata, method bytecode, runtime     │   │ Native method stack                  │
│  constant pools  (replaced PermGen)           │   └────────────────────────────────────┘
├──────────────────────────────────────────────┤
│ Code cache (JIT-compiled machine code)        │
│ String pool: a hashtable in the heap (JDK 7+) │
└──────────────────────────────────────────────┘
```

| Area | Error when exhausted | Tuning |
|---|---|---|
| Heap | `OutOfMemoryError: Java heap space` | `-Xms`, `-Xmx`, `-XX:MaxRAMPercentage` |
| Metaspace | `OutOfMemoryError: Metaspace` (class-loader leaks) | `-XX:MaxMetaspaceSize` |
| Thread stack | `StackOverflowError` (deep or infinite recursion) | `-Xss` |
| Direct memory | `OutOfMemoryError: Direct buffer memory` | `-XX:MaxDirectMemorySize` |
| Code cache | JIT stops compiling (warning) | `-XX:ReservedCodeCacheSize` |

**Where do variables live?**
* Local primitives and references → the stack frame.
* Objects (including arrays and the objects a local reference points to) → the heap, unless **escape analysis** proves the object never escapes the method; then C2 may *scalar-replace* it (break it into locals, no allocation at all).
* Static fields → stored with the `Class` mirror object, which lives in the heap (since JDK 8).

## 5. Class loading in one picture (details in chapter 23)

```mermaid
flowchart LR
    L[Loading<br/>find bytes, create Class] --> V[Verification<br/>bytecode is type-safe]
    V --> P[Preparation<br/>static fields = default values]
    P --> R[Resolution<br/>symbolic refs → direct, lazily]
    R --> I["Initialization<br/>run &lt;clinit&gt;: static initialisers in textual order"]
```

Loaders: **Bootstrap** (native, loads `java.base`) → **Platform** (other JDK modules) → **Application/System** (your class path / module path). Parent-first delegation means you can't replace `java.lang.String` with your own.

## 6. Execution engine: interpreter + tiered JIT

| Tier | What runs | Purpose |
|---|---|---|
| 0 | interpreter | starts instantly, collects counts |
| 1–3 | C1 code (with increasing profiling) | quick compile, gathers type and branch profiles |
| 4 | C2 code | heavy optimisation using the profile |

Key JIT optimisations: **inlining** (the mother of all optimisations, enabled by profiles), escape analysis and scalar replacement, lock elision and coarsening, loop unrolling, range-check elimination, vectorisation (SIMD), **devirtualisation** (a call site that has only ever seen one class becomes a direct call guarded by a cheap type check), intrinsics (`System.arraycopy`, `String.equals`, `Math.*`, CRC32 → special CPU instructions), dead code elimination, constant folding.

**Deoptimisation:** if a speculative assumption breaks (a new subclass is loaded, a never-taken branch is taken) the compiled frame is converted back into an interpreter frame and recompiled later.

Startup and warm-up work (Project Leyden): CDS/AppCDS archives (pre-parsed classes), **AOT class loading and linking** (JDK 24, JEP 483), AOT method profiling (JDK 25), AOT object caching with any GC (JDK 26, JEP 516). GraalVM Native Image compiles ahead of time to a native binary (closed world, no JIT warm-up).

## 7. The garbage collector at a glance (details in chapter 22)

Objects die young (the *weak generational hypothesis*), so the heap is split into young and old generations. Collectors in the JDK today:

| GC | Flag | Goal |
|---|---|---|
| Serial | `-XX:+UseSerialGC` | tiny heaps, single core |
| Parallel | `-XX:+UseParallelGC` | throughput (batch) |
| **G1** | `-XX:+UseG1GC` | balanced latency/throughput; **default** (since JDK 9 on server-class machines, **in all environments since JDK 27**) |
| ZGC | `-XX:+UseZGC` | sub-millisecond pauses, huge heaps; generational by default since JDK 23 |
| Shenandoah | `-XX:+UseShenandoahGC` | low pause, concurrent compaction |
| Epsilon | `-XX:+UseEpsilonGC` | no-op (testing) |

## 8. Object layout (HotSpot, 64-bit)

```
┌─────────────── object header ───────────────┐
│ mark word (8 B): hash, GC age, lock bits      │   compact object headers (JEP 519, JDK 25 product;
│ klass pointer (4 B compressed)                │   default in JDK 27): mark + klass in 8 bytes total
├───────────────────────────────────────────────┤
│ fields (reordered: longs/doubles, ints, shorts, bytes, refs) │
│ padding to 8-byte alignment                    │
└───────────────────────────────────────────────┘
new Object()      → 16 bytes (12 header + 4 padding); 8 bytes with compact headers
new Integer(5)    → 16 bytes
int[10]           → 16 header (incl. length) + 40 = 56 bytes
```

## 9. Tools every Java developer should know

| Tool | Use |
|---|---|
| `javap -c -v` | disassemble bytecode |
| `jshell` | REPL (JDK 9) |
| `jcmd <pid> help` | the Swiss Army knife: `GC.heap_info`, `Thread.print`, `VM.flags`, `GC.class_histogram`, `JFR.start` |
| `jstack`, `jmap`, `jstat` | thread dumps, heap dumps and histograms, GC statistics |
| JFR + JMC | low-overhead always-on profiling and its viewer |
| `jdeps` | dependency analysis (for modularisation) |
| `jlink`, `jpackage` | custom runtime images, native installers |
| `-Xlog:gc*`, `-XX:+PrintFlagsFinal` | unified logging, show every flag value |

## 10. Interview questions

1. **Is Java compiled or interpreted?** Both. `javac` compiles to bytecode; the JVM interprets it and JIT-compiles hot methods to machine code.
2. **Why is Java platform independent but the JVM isn't?** The bytecode is portable; each OS and CPU needs its own JVM build.
3. **What replaced PermGen and why?** Metaspace (JDK 8), in native memory. PermGen had a fixed maximum that caused `OutOfMemoryError: PermGen` with dynamic class generation; interned strings and statics moved to the heap.
4. **Where are static variables stored?** In the heap, with the `Class` object (JDK 8+); class *metadata* is in metaspace.
5. **What's the difference between `StackOverflowError` and `OutOfMemoryError`?** The first means a thread's stack is full (recursion depth). The second means the heap, metaspace, direct memory or native threads ran out.
6. **What is JIT warm-up?** Early requests run interpreted or under C1; peak performance arrives after profiling and C2 compilation. That's why benchmarks need warm-up (use JMH) and why Leyden/CDS exist.
7. **What is `invokedynamic`?** An instruction whose target is linked at run time by a bootstrap method, then cached. It's used for lambdas (`LambdaMetafactory`), string concatenation (`StringConcatFactory`), records (`ObjectMethods`) and pattern switch (`SwitchBootstraps`).

▶ Run: [`src/demos/JvmInfoDemo.java`](../src/main/java/com/javaprep/jvminternals/JvmInfoDemo.java) · [`src/custom/MyMiniJVM.java`](../src/main/java/com/javaprep/jvminternals/MyMiniJVM.java)

➡️ Next: [02 — Data Types, Variables, Operators](../../02-language-basics/notes/02-Data-Types-Operators.md)
