# 10 — Comparable vs Comparator

Sorting collections (`Collections.sort`, `List.sort`, `TreeSet`, `TreeMap`, `PriorityQueue`, `stream().sorted()`) needs a way to compare two objects.

## 1. Comparable<T> — natural ordering (inside the class)
```java
public interface Comparable<T> { int compareTo(T o); }
```
Return **negative** if `this < o`, **0** if equal, **positive** if `this > o`.

```java
class Student implements Comparable<Student> {
    String name; int marks;
    Student(String n, int m) { name = n; marks = m; }
    @Override public int compareTo(Student o) {
        return Integer.compare(this.marks, o.marks);   // ✅ never use this.marks - o.marks (overflow!)
    }
}
Collections.sort(students);   // by marks ascending
```
Built-in Comparables: `String` (lexicographic), `Integer`/wrappers, `LocalDate`, `BigDecimal`, enums (ordinal).

## 2. Comparator<T> — external, many orderings
```java
@FunctionalInterface
public interface Comparator<T> { int compare(T a, T b); }
```

### Comparator methods (Java 8+)
| Method | Type | Description |
|--------|------|-------------|
| `compare(a, b)` | abstract | |
| `reversed()` | default | reverse this comparator |
| `thenComparing(Comparator)` | default | tie-breaker |
| `thenComparing(Function keyExtractor)` | default | tie-breaker by key |
| `thenComparing(Function, Comparator)` | default | |
| `thenComparingInt/Long/Double(fn)` | default | primitive, no boxing |
| `Comparator.comparing(Function)` | static | by key |
| `Comparator.comparing(Function, Comparator)` | static | by key with key-comparator |
| `comparingInt/Long/Double(fn)` | static | |
| `naturalOrder()` / `reverseOrder()` | static | |
| `nullsFirst(cmp)` / `nullsLast(cmp)` | static | null-safe |

```java
List<Student> list = ...;
list.sort(Comparator.comparing(s -> s.name));                         // by name
list.sort(Comparator.comparingInt((Student s) -> s.marks).reversed()); // marks desc
list.sort(Comparator.comparingInt((Student s) -> s.marks)
                    .reversed()
                    .thenComparing(s -> s.name));                       // marks desc, then name asc
list.sort(Comparator.comparing((Student s) -> s.name, Comparator.nullsLast(Comparator.naturalOrder())));

// old style anonymous class
Collections.sort(list, new Comparator<Student>() {
    public int compare(Student a, Student b) { return a.name.compareTo(b.name); }
});
```

```mermaid
flowchart LR
    A[compare a, b] --> B{marks differ?}
    B -- yes --> C[order by marks desc]
    B -- no --> D{names differ?}
    D -- yes --> E[order by name asc]
    D -- no --> F[0 → considered equal]
```

## 3. Comparison
| | Comparable | Comparator |
|--|--|--|
| Package | `java.lang` | `java.util` |
| Method | `compareTo(T o)` | `compare(T a, T b)` |
| Where defined | inside the class | separate class / lambda |
| Number of orderings | one (natural) | unlimited |
| Modify class? | yes | no (works on 3rd-party classes) |
| Used by | `Collections.sort(list)`, `TreeSet()` | `sort(list, cmp)`, `new TreeSet<>(cmp)` |

## 4. Consistency with equals
If `compare(a,b) == 0` but `!a.equals(b)`, sorted collections treat them as **duplicates** (`TreeSet` drops one; `TreeMap` overwrites). Example: `BigDecimal("1.0")` vs `BigDecimal("1.00")` — `equals` false, `compareTo` 0 → `HashSet` size 2, `TreeSet` size 1.

## 5. Rules for a correct comparator
1. **Antisymmetric**: `sgn(compare(a,b)) == -sgn(compare(b,a))`
2. **Transitive**: a>b and b>c ⇒ a>c
3. Consistent: `compare(a,b)==0` ⇒ same sign vs any c.
Breaking these can make TimSort throw `IllegalArgumentException: Comparison method violates its general contract!`

▶️ Code: [`src/demos/ComparatorDemo.java`](../src/main/java/com/javaprep/collections/demos/ComparatorDemo.java)
➡️ Next: [11 — Collections & Arrays utilities](11-Collections-and-Arrays-Utilities.md)
