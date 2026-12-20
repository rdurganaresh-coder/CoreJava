# 20 — Java Serialization: How It Works, Customisation, Pitfalls, Security

## 1. Basics
```java
class User implements Serializable {                  // marker interface
    @Serial private static final long serialVersionUID = 1L;
    private String name;
    private transient String password;                 // skipped → default value (null/0/false) after deserialization
    private static int count;                          // statics are never serialized (they belong to the class)
}
try (var out = new ObjectOutputStream(new FileOutputStream("u.ser"))) { out.writeObject(user); }
try (var in = new ObjectInputStream(new FileInputStream("u.ser")))    { User u = (User) in.readObject(); }
```

## 2. What actually happens
* **Writing**: the stream writes a class descriptor (name, `serialVersionUID`, field names and types) once per class, then the field values, recursively for every referenced object. It keeps a **handle table**, so shared references and **cycles** are written once and restored with the same shape (identity is preserved within one stream).
* **Reading**: the **no-arg constructor of the first non-serializable superclass** is run (for most classes that's `Object()`); **constructors of serializable classes are NOT called**, and field initialisers don't run. Fields are then filled from the stream. So:
  * a non-serializable superclass must have an accessible no-arg constructor (otherwise `InvalidClassException`), and its fields are re-initialised by that constructor, not restored;
  * `transient` fields get default values, not their initialiser values (`transient int x = 5;` → 0);
  * invariants checked in constructors are bypassed, a security hole.
* A non-serializable field type (that isn't transient) → `NotSerializableException` at write time.

## 3. `serialVersionUID`
* A version stamp compared on read; a mismatch throws `InvalidClassException: local class incompatible`.
* If you don't declare one, it's **computed** from the class structure (fields, methods, interfaces, even compiler-generated synthetic members), so a harmless change or a different compiler can break deserialization. **Always declare it.**
* Compatible changes (keep the same UID): adding fields (they get defaults), adding methods, changing access modifiers of fields. Incompatible: changing a field's type, changing the class hierarchy, making a class non-serializable, changing `writeObject`/`readObject` formats without care.

## 4. Customisation hooks
```java
@Serial private void writeObject(ObjectOutputStream out) throws IOException {
    out.defaultWriteObject();                 // non-transient fields
    out.writeUTF(encrypt(password));          // plus custom data
}
@Serial private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
    in.defaultReadObject();
    password = decrypt(in.readUTF());
    if (name == null) throw new InvalidObjectException("name required");   // re-check invariants!
}
@Serial private Object writeReplace() { return new SerializationProxy(this); }   // substitute on write
@Serial private Object readResolve()  { return INSTANCE; }                       // substitute on read (singletons)
@Serial private static final ObjectStreamField[] serialPersistentFields = { new ObjectStreamField("name", String.class) };
```
* **Singletons** need `readResolve()` (otherwise deserialization creates a second instance); enums don't.
* **Serialization proxy pattern** (Effective Java item 90): `writeReplace` writes a simple private static nested proxy; the proxy's `readResolve` rebuilds the object through the public constructor or factory, so invariants are always enforced. The real class's `readObject` throws, to block forged streams.
* **`Externalizable`**: `writeExternal`/`readExternal`, with full control of the format; requires a **public no-arg constructor** (which *is* called).
* **Records** (JDK 16) are serialized by their components and deserialized **through the canonical constructor**, so validation runs. That's the safest kind of class to make Serializable.

## 5. Security: deserialization is dangerous
Reading an untrusted stream can instantiate **any** serializable class on the class path and run its `readObject`/`readResolve`/`finalize` logic. "Gadget chains" in common libraries (Apache Commons Collections 2015, Spring, Groovy) led to remote code execution in WebLogic, JBoss, Jenkins and others. Mitigations:
1. **Don't deserialize untrusted data.** Use JSON, Protobuf or Avro with explicit schemas.
2. **Deserialization filters** (JEP 290, Java 9; context-specific filter factories in JEP 415, Java 17): `ObjectInputFilter.Config.createFilter("com.myapp.*;java.base/*;!*")`, plus limits on depth, references, array length and stream bytes. Can be set per stream or JVM-wide (`jdk.serialFilter`).
3. Keep dependencies patched; avoid gadget libraries on the class path.
4. Billion-laughs style attacks: nested `HashSet`s can make deserialization take exponential time (limit depth).

## 6. Alternatives
| Format | Pros | Cons |
|---|---|---|
| Java serialization | built in, handles graphs and cycles | insecure, slow, large, Java-only, brittle versioning |
| JSON (Jackson, Gson) | human readable, universal | no cycles by default, larger, reflection cost |
| Protobuf / Avro / Thrift | compact, fast, schema evolution | schema and code generation |
| Kryo | fast Java graphs | needs class registration for safety |

## 7. Interview questions
1. **What is `transient`?** It excludes a field from default serialization; it comes back with its default value.
2. **Is a constructor called during deserialization?** Not for serializable classes; only the no-arg constructor of the first non-serializable superclass (for Externalizable, the public no-arg constructor; for records, the canonical constructor).
3. **What if a superclass isn't Serializable?** Its fields aren't saved; it needs an accessible no-arg constructor, which re-initialises them.
4. **Why declare `serialVersionUID`?** Otherwise a computed value changes with harmless class edits, breaking compatibility.
5. **How do you keep a singleton a singleton through serialization?** `readResolve()` returning the instance, or use an enum.
6. **Serializable vs Externalizable?** Automatic (with optional hooks) vs fully manual and requiring a public no-arg constructor.
7. **Are static fields serialized?** No.
8. **Why is Java deserialization a security risk, and how do you mitigate it?** It instantiates arbitrary classes and runs their code; use filters (JEP 290/415), allow-lists, or avoid it.

▶ Run: [`SerializationDemo`](../src/main/java/com/javaprep/ionioserialization/SerializationDemo.java)

➡️ Next module: [11 — Date & Time](../../11-date-time/notes/21-Date-Time-API.md)
