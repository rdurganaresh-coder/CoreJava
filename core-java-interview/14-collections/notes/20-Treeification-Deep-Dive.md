# 20 — Treeification Deep Dive: How a HashMap Bucket Becomes a Red-Black Tree (and Back)

Treeification was added in **Java 8** (JEP 180, "Handle Frequent HashMap Collisions with Balanced Trees"). It's the most-asked HashMap internals question at senior level, and the easiest one to get subtly wrong. This chapter traces the real behaviour with output from [`src/custom/CustomHashMap.java`](../src/main/java/com/javaprep/collections/custom/CustomHashMap.java), which implements every step and is checked against `java.util.HashMap` over 200,000 random operations with forced collisions.

---

## 1. Why it exists

Before Java 8, a bucket was always a linked list. If many keys share a bucket (a bad `hashCode()`, or an attacker who sends colliding keys on purpose, known as **hash flooding**), every `get` and `put` on that bucket costs **O(n)**, and n inserts cost **O(n²)**.

Java 8 turns a crowded bucket into a **red-black tree**, so the worst case becomes **O(log n)** per operation.

```
Java 7 — bad hash, 1,000 colliding keys        Java 8+ — same keys
[42] → k1 → k2 → k3 → … → k1000                 [42] → TREE (height ≈ 2·log₂1000 ≈ 20)
get = up to 1,000 equals() calls                get = ~10–20 comparisons
```

---

## 2. The three constants

```java
static final int TREEIFY_THRESHOLD    = 8;   // list → tree
static final int UNTREEIFY_THRESHOLD  = 6;   // tree → list
static final int MIN_TREEIFY_CAPACITY = 64;  // smallest table that may hold tree bins
```

| Question | Answer |
|---|---|
| Why 8? | With a decent hash and load factor 0.75, bucket sizes follow a **Poisson distribution with λ ≈ 0.5**. P(bucket has 8 nodes) ≈ 0.00000006, so trees appear essentially only with bad hashes or attacks. |
| Why 6 and not 8 to go back? | **Hysteresis.** Without the gap, a bucket at 7↔8 nodes would flip list↔tree on every put/remove. |
| Why a minimum of 64? | In a small table, collisions are usually caused by the table being small, not by a bad hash. **Doubling the table** spreads the keys and is cheaper than building a tree (a TreeNode is about 2× a Node). |

---

## 3. When exactly does treeify happen? (The "9th node" detail)

The JDK code inside `putVal`:
```java
for (int binCount = 0; ; ++binCount) {
    if ((e = p.next) == null) {
        p.next = newNode(hash, key, value, null);
        if (binCount >= TREEIFY_THRESHOLD - 1)   // -1 for 1st
            treeifyBin(tab, hash);
        break;
    }
    ...
    p = e;
}
```
`binCount` is the index of `p`. Once the new node is appended, the bucket holds `binCount + 2` nodes. `binCount >= 7` therefore means **the bucket just grew from 8 to 9 nodes**. So:

> A bucket is treeified when a **9th** node is added to an 8-node list, and only if `table.length >= 64`. Otherwise the table is **resized** instead.

You can see it in the demo output (12 keys, all with `hashCode() == 42`, default table of 16):
```
put(C1) … put(C8)                                         ← list grows to 8, nothing happens
put(C9)
   [treeifyBin] bin 10 has 9 nodes but table is only 16 (< 64) → RESIZE instead of treeify
   [resize]     16 → 32 buckets
put(C10)
   [treeifyBin] bin 10 has 10 nodes but table is only 32 (< 64) → RESIZE instead of treeify
   [resize]     32 → 64 buckets
put(C11)
   [treeify]    bin 42: linked list of 11 nodes → red-black tree (height 4, table 64)
```
Notice that the resizes didn't help, because identical hash codes stay together whatever the capacity. The map still did two pointless resizes before treeifying. That's the price of the "resize first" heuristic when a hash code really is bad.

### `treeifyBin`
```java
final void treeifyBin(Node<K,V>[] tab, int hash) {
    int n, index; Node<K,V> e;
    if (tab == null || (n = tab.length) < MIN_TREEIFY_CAPACITY)
        resize();                                           // small table → grow instead
    else if ((e = tab[index = (n - 1) & hash]) != null) {
        TreeNode<K,V> hd = null, tl = null;
        do {                                                // 1. replace every Node with a TreeNode,
            TreeNode<K,V> p = replacementTreeNode(e, null); //    keeping a doubly linked list (prev/next)
            if (tl == null) hd = p; else { p.prev = tl; tl.next = p; }
            tl = p;
        } while ((e = e.next) != null);
        if ((tab[index] = hd) != null)
            hd.treeify(tab);                                // 2. build the red-black tree over that list
    }
}
```

```mermaid
flowchart TD
    A["putVal appends node #9 to a list bin"] --> B{"table.length >= 64?"}
    B -- no --> R["resize(): double the table<br/>(the bin may shrink after the lo/hi split)"]
    B -- yes --> C["replacementTreeNode for each Node<br/>(keeps prev/next list order)"]
    C --> D["treeify(): insert each node into a red-black tree<br/>balanceInsertion after each"]
    D --> E["moveRootToFront(): the root becomes tab[i]<br/>and the first node of the list"]
```

---

## 4. How nodes are ordered inside the tree

A HashMap key doesn't need to be `Comparable`, so the tree needs an order that works for **any** key:

| Step | Rule | JDK method |
|---|---|---|
| 1 | compare **hash** values | `ph > h` / `ph < h` |
| 2 | if hashes are equal and both keys are the **same class implementing `Comparable<ThatClass>`** → `compareTo` | `comparableClassFor`, `compareComparables` |
| 3 | still tied → compare **class names**, then `System.identityHashCode` | `tieBreakOrder` |

`comparableClassFor(x)` returns `x.getClass()` only if the class implements `Comparable<C>` where `C` is **that same class**. That's checked by reading the generic interfaces with reflection, with a fast path for `String`. A class implementing `Comparable<Object>` is therefore treated as **not comparable** for tree ordering.

**Consequence for lookups (`TreeNode.find`):**
```java
else if ((kc != null || (kc = comparableClassFor(k)) != null) &&
         (dir = compareComparables(kc, k, pk)) != 0)
    p = (dir < 0) ? pl : pr;                  // comparable → one direction, O(log n)
else if ((q = pr.find(h, k, kc)) != null)     // can't decide → search the RIGHT subtree…
    return q;
else
    p = pl;                                   // …then continue LEFT
```
* **Comparable keys** with the same hash: O(log n).
* **Non-comparable keys** with the same hash: the search may visit both subtrees, which degrades towards **O(n)** for that bucket. Treeification only fully protects you when colliding keys are Comparable. `String` is, which is exactly why HTTP-parameter flooding with colliding Strings was neutralised.

Demo 4 in `CustomHashMap.main` puts 20 non-comparable keys with an identical hash into a tree bin, then looks one up with a *different but equal* instance. It's found by the two-sided search.

---

## 5. TreeNode: what a tree bin really is

```java
static final class TreeNode<K,V> extends LinkedHashMap.Entry<K,V> {   // ← extends LinkedHashMap.Entry!
    TreeNode<K,V> parent, left, right;
    TreeNode<K,V> prev;      // needed to unlink on deletion
    boolean red;
}
// LinkedHashMap.Entry extends HashMap.Node  →  hash, key, value, next, before, after
```
A tree bin is **two structures over the same nodes at once**:
```
                    tab[i] ──► root (also the FIRST node of the list)
  red-black tree:          C8                      doubly linked list (next/prev):
                         /    \                    C8 ⇄ C1 ⇄ C2 ⇄ … ⇄ C12
                       C4*     C10
                      /  \    /   \
                    C2   C6  C9   C12
                   / \   / \        /
                 C1  C3 C5 C7     C11*
```
* The **tree** gives O(log n) search.
* The **list** (`next`) is kept so that iteration, `split()` during resize, and `untreeify()` work exactly as they do for plain bins. `moveRootToFront` keeps the root as the first list node so `tab[i]` points to both.
* `TreeNode extends LinkedHashMap.Entry` so one node class works for both HashMap and LinkedHashMap. In a plain HashMap the unused `before`/`after` fields are wasted, but tree bins are rare. Size: **~56 bytes** per TreeNode, against 32 for a Node (compressed oops, standard headers).

> **CustomHashMap's simplification:** a `TreeBin` holder whose `TNode`s *wrap* the existing `Node` objects, so treeify/untreeify never replace nodes. The JDK has to replace them (`replacementTreeNode`, `replacementNode`), and LinkedHashMap copies the `before`/`after` links across with `transferLinks`. The resulting behaviour is the same, as the 150,000-operation differential test against `java.util.LinkedHashMap` in `MyLinkedHashMap.java` shows.

---

## 6. Inserting into a tree bin: `putTreeVal`

```
1. Walk down from the root using the ordering above. If an equal key is found → return it (the caller replaces the value).
2. If the hash and compareTo tie and the key hasn't been searched for yet → search BOTH subtrees once ("searched" flag).
3. Otherwise dir = tieBreakOrder(k, pk), and keep walking down.
4. Attach the new TreeNode as a leaf; also link it into the list right after its tree parent (xp.next = x).
5. balanceInsertion(root, x) → recolour / rotate; moveRootToFront().
```
CustomHashMap uses `findTree` first (steps 1–2) and then inserts by a **total** order (hash → compareTo → class name → identityHashCode → creation sequence). The extra sequence number makes the order total, so the left-leaning red-black tree can delete by navigating down to the node. The JDK's `tieBreakOrder` instead returns an arbitrary −1 or 1, and the JDK deletes using **parent pointers**, so it never has to "find" a node by comparison.

---

## 7. Going back: the three untreeify paths

| When | JDK rule | CustomHashMap |
|---|---|---|
| **Resize split** (`TreeNode.split`) | each half (lo / hi) with `<= UNTREEIFY_THRESHOLD (6)` nodes becomes a plain list; a half with more nodes becomes a new tree; if one half is empty the existing tree moves over **without being rebuilt** | same |
| **Removal** (`removeTreeNode`) | *structural* "too small" check before removing: `root == null \|\| root.right == null \|\| (rl = root.left) == null \|\| rl.left == null` → untreeify. In practice this fires at roughly **2–6** nodes depending on the tree's shape | count-based: `size <= 6` after removal (simpler, deterministic) |
| `clear()` | the table is wiped | same |

Resize-split demo (12 keys whose hashes are 5 or 69, in a 64-bucket table: all in bucket 5; when the table grows to 128, bit 64 sends half of them to bucket 69):
```
before resize:  [  5] TREE (12 nodes, height 4)
[resize]     64 → 128 buckets
[untreeify]  resize split put only 6 nodes in bin 5 (<= 6) → back to a linked list
[untreeify]  resize split put only 6 nodes in bin 69 (<= 6) → back to a linked list
   [  5] LIST (6): H0 → H2 → H4 → H6 → H8 → H10
   [ 69] LIST (6): H1 → H3 → H5 → H7 → H9 → H11
```

Removal demo:
```
remove(C1) … remove(C6)
   [untreeify]  bin 42 shrank to 6 nodes after remove → back to a linked list
   [ 42] LIST (6): C7 → C8 → C9 → C10 → C11 → C12
```

---

## 8. The red-black tree itself

The JDK uses the classic CLR algorithms (`balanceInsertion`, `balanceDeletion`, `rotateLeft`, `rotateRight`). The four rules are: every node is red or black; the root is black; there are no two reds in a row; and every root→null path has the same number of black nodes. Together they guarantee **height ≤ 2·log₂(n+1)**.

CustomHashMap uses a **left-leaning red-black tree** (Sedgewick), which is equivalent to a 2-3 tree and needs only three fix-ups:
```
right child red, left child black  → rotateLeft
left child red AND left.left red    → rotateRight
both children red                   → flipColors
```
`checkInvariants()` verifies on every test run that each tree bin is a valid red-black tree, that its size fields are correct, that the in-order traversal is strictly increasing, that every node is in the correct bucket, and that **no tree bin has 6 or fewer nodes** (otherwise it should have been untreeified).

---

## 9. Treeification in ConcurrentHashMap: `TreeBin`

CHM can't let `get()` block while a writer rebalances a tree, so the slot holds a **`TreeBin`** wrapper (hash `TREEBIN = -2`) rather than a TreeNode root, with a small read/write lock built into an `int lockState`:

| bit | meaning |
|---|---|
| `WRITER = 1` | a writer is restructuring the tree |
| `WAITER = 2` | a writer is waiting for readers to finish |
| `READER = 4` (count) | each active tree reader adds 4 |

```mermaid
sequenceDiagram
    participant R as Reader (get)
    participant TB as TreeBin
    participant W as Writer (put, already holds synchronized(TreeBin))
    R->>TB: lockState has WRITER/WAITER?
    alt writer active
        R->>TB: walk the linked list (first → next …), O(n) but never blocks
    else no writer
        R->>TB: CAS lockState += READER, search tree O(log n), then -= READER
    end
    W->>TB: lockRoot(): CAS 0 → WRITER (if readers present: set WAITER, wait)
    W->>TB: rebalance tree
    W->>TB: unlockRoot(): lockState = 0
```
So **`get()` never blocks**: while a writer is active, readers fall back to a linear scan of the bucket's list.

[`src/custom/MyConcurrentHashMap.java`](../src/main/java/com/javaprep/collections/custom/MyConcurrentHashMap.java) (`Java8Map.TreeBin`) implements exactly this protocol. It has been stress-tested with 6 writer threads and 2 lock-free reader threads on colliding keys while the table grows from 4 to 8,192 buckets. Every per-key count was exact, and no reader ever saw a value go backwards or disappear.

---

## 10. Interview answers in one breath

* **"When does a HashMap bucket become a tree?"** When a list bucket gets its 9th node (binCount ≥ 7), and only if the table has at least 64 buckets; otherwise the table is resized instead.
* **"When does it go back?"** When a resize split leaves 6 or fewer nodes in a half, or when removals make the tree "too small" (a structural check, roughly 2–6 nodes).
* **"Do keys need to be Comparable?"** No. Order is hash, then compareTo if both keys are the same Comparable class, then class name and identityHashCode. But only Comparable keys get guaranteed O(log n); non-comparable colliding keys may need a two-sided search.
* **"What's the memory cost?"** A TreeNode is about 56 bytes versus 32 for a Node, which is one reason 8 is a high threshold.
* **"Does iteration order change after treeify?"** Within that bucket it can: `moveRootToFront` puts the tree root first, and new nodes are linked in after their tree parent. HashMap order was never guaranteed anyway. LinkedHashMap order is unaffected, because its `before`/`after` links are transferred.

➡️ Next: [21 — Modern Java Collections: Java 8 → 27](21-Modern-Java-Collections-8-to-27.md)
