# 07 — HashMap (Internals + Every Map Method)

```java
public class HashMap<K,V> extends AbstractMap<K,V> implements Map<K,V>, Cloneable, Serializable
```

## 1. Key facts
* Stores **key → value** pairs; keys unique, values may repeat.
* **One `null` key** (always bucket 0) and many `null` values.
* **No ordering** guarantee; order may change after resize.
* Average **O(1)** `get/put/remove`; worst case **O(log n)** since Java 8 (tree bins).
* Not synchronized.

## 2. Internal structure

```java
transient Node<K,V>[] table;     // the bucket array (length always power of 2)
transient int size;
int threshold;                   // capacity * loadFactor → resize point
final float loadFactor;          // default 0.75
static final int DEFAULT_INITIAL_CAPACITY = 16;
static final int TREEIFY_THRESHOLD = 8;
static final int UNTREEIFY_THRESHOLD = 6;
static final int MIN_TREEIFY_CAPACITY = 64;

static class Node<K,V> implements Map.Entry<K,V> {
    final int hash;
    final K key;
    V value;
    Node<K,V> next;    // chain in the same bucket
}
```

```
table (capacity 16)
 ┌────┐
 │ 0  │──► [hash|null|"v0"|•]                      ← null key lives in bucket 0
 ├────┤
 │ 1  │
 ├────┤
 │ 2  │──► [hash|"Aa"|1|•]──►[hash|"BB"|2|null]   ← collision: same bucket, linked list
 ├────┤
 │ 3  │──► [hash|"Ravi"|30|null]
 ├────┤
 │... │
 ├────┤
 │ 9  │──► TreeNode (Red-Black tree)               ← ≥ 8 nodes & capacity ≥ 64
 ├────┤
 │ 15 │
 └────┘
```

## 3. How `put(key, value)` works

### Step 1 — hash spreading
```java
static final int hash(Object key) {
    int h;
    return (key == null) ? 0 : (h = key.hashCode()) ^ (h >>> 16);
}
```
XOR with the upper 16 bits mixes high bits into low bits, because the index only uses the low bits.

### Step 2 — index
```java
index = (n - 1) & hash;   // same as hash % n, because n is a power of 2
```
Example: `n = 16`, `hash = 0b...1011_0101` → `15 & hash = 0101` → bucket **5**.

### Step 3 — insert
```mermaid
flowchart TD
    A["put(k, v)"] --> B{table null/empty?}
    B -- yes --> R0["resize() → create table 16"] --> C
    B -- no --> C["i = (n-1) & hash(k)"]
    C --> D{"table[i] empty?"}
    D -- yes --> E["table[i] = new Node"]
    D -- no --> F{"same hash && key.equals?"}
    F -- yes --> G["replace value, return old"]
    F -- no --> H{bucket is TreeNode?}
    H -- yes --> I["putTreeVal O(log n)"]
    H -- no --> J["walk chain; replace if found else append at tail"]
    J --> K{"chain length ≥ 8?"}
    K -- yes --> L{"capacity ≥ 64?"}
    L -- yes --> M[treeifyBin → Red-Black tree]
    L -- no --> N[resize instead]
    E --> O{"++size > threshold?"}
    I --> O
    J --> O
    O -- yes --> P["resize(): double capacity"]
```

### Step 4 — resize (rehash)
* Triggered when `size > capacity × loadFactor` (16 × 0.75 = **12**).
* New capacity = **2 × old**. Each node either stays at index `i` or moves to `i + oldCap`,
  decided by one bit: `(hash & oldCap) == 0`. No full rehash needed — the chain is split in two.

```
old cap 16, bucket 5: [hash=5] → [hash=21] → [hash=37]
   hash & 16:              0         16          0
new cap 32: bucket 5  → [5] → [37]
            bucket 21 → [21]
```

### `get(key)`
`hash(key)` → index → compare first node (`hash ==` and `equals`) → walk chain or tree → return value or `null`.

## 4. Collisions & treeification
* Two different keys mapping to the same bucket = **collision** (e.g. `"Aa".hashCode() == "BB".hashCode() == 2112`).
* Java 7: chain only → worst case O(n).
* **Java 8+:** a bucket with ≥ **8** nodes (and table ≥ 64) becomes a **Red-Black tree** → O(log n).
  It turns back into a list when ≤ **6** nodes.

## 5. Why must `equals()` and `hashCode()` be overridden for keys?
```java
class Emp { String id; }            // no equals/hashCode
map.put(new Emp("1"), "A");
map.get(new Emp("1"));               // null! different identity hash codes
```
Best keys: **immutable** objects — `String`, `Integer`, `record`s, enums.

## 6. Constructors
| Constructor | |
|---|---|
| `HashMap()` | cap 16, lf 0.75 |
| `HashMap(int initialCapacity)` | rounded up to power of 2 |
| `HashMap(int initialCapacity, float loadFactor)` | |
| `HashMap(Map m)` | |
| `HashMap.newHashMap(int numMappings)` | Java 19 — no resize for n entries |

## 7. Complete Map Method Reference

### Basic
| Method | Returns | Description |
|--------|---------|-------------|
| `put(K, V)` | previous value or `null` | Insert / overwrite |
| `get(Object key)` | `V` or `null` | |
| `remove(Object key)` | removed value or `null` | |
| `containsKey(Object)` | `boolean` | O(1) |
| `containsValue(Object)` | `boolean` | **O(n)** — scans everything |
| `size()`, `isEmpty()`, `clear()` | | |
| `putAll(Map m)` | `void` | |

### Views (live, backed by the map)
| Method | Returns | |
|--------|---------|--|
| `keySet()` | `Set<K>` | removing from it removes from map |
| `values()` | `Collection<V>` | |
| `entrySet()` | `Set<Map.Entry<K,V>>` | **most efficient way to iterate** |

### Java 8 default methods (very important)
| Method | Description | Example |
|--------|-------------|---------|
| `getOrDefault(k, def)` | value or default | `map.getOrDefault("x", 0)` |
| `putIfAbsent(k, v)` | put only if absent / null-valued | |
| `remove(k, v)` | remove only if mapped to v | |
| `replace(k, v)` | replace only if present | |
| `replace(k, old, new)` | compare-and-replace | |
| `replaceAll(BiFunction)` | transform every value | `map.replaceAll((k,v) -> v*2)` |
| `forEach(BiConsumer)` | | `map.forEach((k,v) -> ...)` |
| `computeIfAbsent(k, fn)` | compute & insert if absent; returns value | `map.computeIfAbsent(k, x -> new ArrayList<>()).add(v)` |
| `computeIfPresent(k, biFn)` | recompute if present; `null` result removes | |
| `compute(k, biFn)` | always recompute (v may be null) | `map.compute(w, (k,v) -> v == null ? 1 : v+1)` |
| `merge(k, v, biFn)` | insert v, or combine with old | `map.merge(w, 1, Integer::sum)` ← word count |

### Static factories (Java 9+, immutable)
`Map.of(k1,v1, … up to 10)`, `Map.ofEntries(Map.entry(k,v), …)`, `Map.copyOf(map)`, `Map.entry(k, v)`.

### Map.Entry methods
`getKey()`, `getValue()`, `setValue(v)` (writes through), `Map.Entry.comparingByKey()`, `comparingByValue()`, `comparingByKey(cmp)`, `comparingByValue(cmp)`, `Map.Entry.copyOf(e)` (17).

## 8. Examples
```java
Map<String, Integer> ages = new HashMap<>();
ages.put("Ravi", 30);
ages.put("Anu", 25);
ages.put("Ravi", 31);                         // overwrites, returns 30
ages.getOrDefault("Kiran", -1);               // -1
ages.putIfAbsent("Anu", 99);                  // no change
ages.computeIfPresent("Anu", (k, v) -> v + 1);// 26
ages.merge("Kiran", 1, Integer::sum);         // Kiran=1

for (Map.Entry<String, Integer> e : ages.entrySet())
    System.out.println(e.getKey() + " -> " + e.getValue());

// Word frequency in one line
Map<String, Integer> freq = new HashMap<>();
for (String w : "a b a c b a".split(" ")) freq.merge(w, 1, Integer::sum);   // {a=3, b=2, c=1}

// Grouping (multimap)
Map<Integer, List<String>> byLen = new HashMap<>();
for (String s : List.of("hi", "yo", "hey")) byLen.computeIfAbsent(s.length(), k -> new ArrayList<>()).add(s);

// Sort map by value
ages.entrySet().stream()
    .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
    .forEach(System.out::println);
```

## 9. Performance tuning
* Expected `n` entries → `new HashMap<>((int) (n / 0.75f) + 1)` or `HashMap.newHashMap(n)`.
* Good `hashCode()` = uniform distribution; `Objects.hash(a, b, c)` is convenient.

## 10. Interview quick hits
* HashMap vs Hashtable vs ConcurrentHashMap → see [08](08-LinkedHashMap-TreeMap-Hashtable-Others.md) and [12](12-Concurrent-Collections.md).
* Why capacity a power of 2? → `(n-1) & hash` is a fast modulo and resize splitting is a single bit test.
* Why load factor 0.75? → balance between memory and collision probability (Poisson analysis in JDK source).
* Can HashMap be used concurrently? → No: lost updates; in Java 7, resize could even create an infinite loop.

▶️ Code: [`src/demos/HashMapDemo.java`](../src/main/java/com/javaprep/collections/demos/HashMapDemo.java) · Build-your-own: [`src/custom/CustomHashMap.java`](../src/main/java/com/javaprep/collections/custom/CustomHashMap.java)
➡️ Next: [08 — Other Maps](08-LinkedHashMap-TreeMap-Hashtable-Others.md)
