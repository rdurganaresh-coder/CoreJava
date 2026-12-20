# 08-enums-annotations-reflection

**Level 2 · 2–5 yrs** — Enum internals, EnumSet/EnumMap, annotations, reflection, method handles, dynamic proxies; mini Spring DI, AOP and Jackson built from scratch.

## Notes

- [13 — Enums in Depth](notes/13-Enums.md)
- [14 — Annotations, Reflection, Method Handles and Dynamic Proxies](notes/14-Annotations-Reflection.md)

## Programs (each prints ✔/✘ checks; real output in `sample-output/`)

| Program | Run |
|---|---|
| [`EnumsDemo`](src/main/java/com/javaprep/enumsannotationsreflection/EnumsDemo.java) | `mvn -q -pl 08-enums-annotations-reflection exec:java -Dexec.mainClass=com.javaprep.enumsannotationsreflection.EnumsDemo` |
| [`MyAopProxy`](src/main/java/com/javaprep/enumsannotationsreflection/MyAopProxy.java) | `mvn -q -pl 08-enums-annotations-reflection exec:java -Dexec.mainClass=com.javaprep.enumsannotationsreflection.MyAopProxy` |
| [`MyDIContainer`](src/main/java/com/javaprep/enumsannotationsreflection/MyDIContainer.java) | `mvn -q -pl 08-enums-annotations-reflection exec:java -Dexec.mainClass=com.javaprep.enumsannotationsreflection.MyDIContainer` |
| [`MyJsonSerializer`](src/main/java/com/javaprep/enumsannotationsreflection/MyJsonSerializer.java) | `mvn -q -pl 08-enums-annotations-reflection exec:java -Dexec.mainClass=com.javaprep.enumsannotationsreflection.MyJsonSerializer` |
| [`MyTypesafeEnum`](src/main/java/com/javaprep/enumsannotationsreflection/MyTypesafeEnum.java) | `mvn -q -pl 08-enums-annotations-reflection exec:java -Dexec.mainClass=com.javaprep.enumsannotationsreflection.MyTypesafeEnum` |
| [`ReflectionDemo`](src/main/java/com/javaprep/enumsannotationsreflection/ReflectionDemo.java) | `mvn -q -pl 08-enums-annotations-reflection exec:java -Dexec.mainClass=com.javaprep.enumsannotationsreflection.ReflectionDemo` |

## Tests

`mvn -pl 08-enums-annotations-reflection test` runs: `ReflectionFrameworksTest`

⬅️ [All modules](../README.md)
