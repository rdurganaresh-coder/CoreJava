# 04-oop

**Level 1 · 0–2 yrs** — Classes, constructors, initialisation order, access control, inheritance, overload resolution, overriding, vtables, interfaces, sealed types, `Object` methods, nested classes.

## Notes

- [05 — OOP Foundations: Classes, Objects, Constructors, Initialisation, Access Control](notes/05-OOP-Classes-Objects.md)
- [06 — Inheritance, Overloading, Overriding and Dynamic Dispatch](notes/06-Inheritance-Polymorphism.md)
- [07 — Interfaces, Default Methods, Abstract Classes, Sealed Types](notes/07-Interfaces-Abstract-Classes.md)
- [08 — The `Object` Class: equals, hashCode, toString, clone, getClass, finalize](notes/08-Object-Class-Methods.md)
- [09 — Nested Classes: Static Nested, Inner, Local, Anonymous](notes/09-Nested-Inner-Anonymous-Classes.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`DeepCopyStrategies`](src/main/java/com/javaprep/oop/DeepCopyStrategies.java) | `mvn -q -pl 04-oop exec:java -Dexec.mainClass=com.javaprep.oop.DeepCopyStrategies` |
| [`EqualsHashCodeContract`](src/main/java/com/javaprep/oop/EqualsHashCodeContract.java) | `mvn -q -pl 04-oop exec:java -Dexec.mainClass=com.javaprep.oop.EqualsHashCodeContract` |
| [`ImmutableClassDesign`](src/main/java/com/javaprep/oop/ImmutableClassDesign.java) | `mvn -q -pl 04-oop exec:java -Dexec.mainClass=com.javaprep.oop.ImmutableClassDesign` |
| [`InterfacesDemo`](src/main/java/com/javaprep/oop/InterfacesDemo.java) | `mvn -q -pl 04-oop exec:java -Dexec.mainClass=com.javaprep.oop.InterfacesDemo` |
| [`NestedClassesDemo`](src/main/java/com/javaprep/oop/NestedClassesDemo.java) | `mvn -q -pl 04-oop exec:java -Dexec.mainClass=com.javaprep.oop.NestedClassesDemo` |
| [`ObjectMethodsDemo`](src/main/java/com/javaprep/oop/ObjectMethodsDemo.java) | `mvn -q -pl 04-oop exec:java -Dexec.mainClass=com.javaprep.oop.ObjectMethodsDemo` |
| [`OopInitOrderDemo`](src/main/java/com/javaprep/oop/OopInitOrderDemo.java) | `mvn -q -pl 04-oop exec:java -Dexec.mainClass=com.javaprep.oop.OopInitOrderDemo` |
| [`PolymorphismDemo`](src/main/java/com/javaprep/oop/PolymorphismDemo.java) | `mvn -q -pl 04-oop exec:java -Dexec.mainClass=com.javaprep.oop.PolymorphismDemo` |

## Tests

`mvn -pl 04-oop test` runs: `OopTest`

⬅️ [All modules](../README.md)
