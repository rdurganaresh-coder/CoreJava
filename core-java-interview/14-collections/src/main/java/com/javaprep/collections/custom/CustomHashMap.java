package com.javaprep.collections.custom;

import java.util.*;
import java.util.function.*;

/**
 * CustomHashMap — a from-scratch re-implementation of java.util.HashMap with ALL the Java 8 → 21 internals:
 *
 *   Java 8   hash spreading            h ^ (h >>> 16)
 *   Java 8   tail insertion            (Java 7 inserted at head → resize could create cycles)
 *   Java 8   TREEIFICATION             list → red-black tree when a bin grows past 8 nodes (and table >= 64)
 *   Java 8   resize instead of treeify when table < 64 (MIN_TREEIFY_CAPACITY)
 *   Java 8   lo/hi split on resize     node stays at j or moves to j + oldCap (one bit test, no rehash)
 *   Java 8   tree split + UNTREEIFY    a split tree half with <= 6 nodes turns back into a list
 *   Java 8   untreeify after removals  (tree bin shrinks to <= 6 nodes)
 *   Java 8   tree ordering             hash → compareTo (if same Comparable class) → tieBreakOrder
 *   Java 8   getOrDefault, putIfAbsent, remove(k,v), replace, replaceAll, forEach,
 *            computeIfAbsent, computeIfPresent, compute, merge
 *   Java 9   ConcurrentModificationException if a compute/merge function modifies the map
 *   Java 19  newHashMap(int numMappings)  — sized so n mappings never trigger a resize
 *   Hooks    newNode / afterNodeAccess / afterNodeInsertion / afterNodeRemoval
 *            (exactly how java.util.LinkedHashMap extends HashMap — see MyLinkedHashMap.java)
 *
 * Simplification vs the JDK (explained in notes/20): the JDK's TreeNode *extends* the list node and stores the
 * tree inside the bin slot; here a tree bin is a TreeBin holder whose TNodes wrap the SAME Node objects, so
 * treeify/untreeify never replace nodes (which keeps LinkedHashMap's before/after links intact automatically).
 * The tree is a left-leaning red-black tree; the JDK uses a classic CLR red-black tree.
 *
 * Run:  javac CustomHashMap.java && java CustomHashMap
 */
public class CustomHashMap<K, V> implements Iterable<Map.Entry<K, V>> {

    // ------------------------------------------------------------------ constants (same values as the JDK)
    static final int DEFAULT_INITIAL_CAPACITY = 1 << 4;   // 16
    static final int MAXIMUM_CAPACITY = 1 << 30;
    static final float DEFAULT_LOAD_FACTOR = 0.75f;
    static final int TREEIFY_THRESHOLD = 8;               // list → tree when bin would exceed 8 nodes
    static final int UNTREEIFY_THRESHOLD = 6;             // tree → list when a bin has <= 6 nodes
    static final int MIN_TREEIFY_CAPACITY = 64;           // below this, resize instead of treeify

    static boolean verbose = true;                        // print treeify / untreeify / resize events

    // ------------------------------------------------------------------ node types
    /** Plain bin node (singly linked chain). LinkedHashMap subclasses it to add before/after. */
    static class Node<K, V> implements Map.Entry<K, V> {
        final int hash;
        final K key;
        V value;
        Node<K, V> next;
        final long seq;                                  // creation order: final tie-breaker inside tree bins
        Node(int hash, K key, V value, Node<K, V> next, long seq) {
            this.hash = hash; this.key = key; this.value = value; this.next = next; this.seq = seq;
        }
        public final K getKey() { return key; }
        public final V getValue() { return value; }
        public final V setValue(V v) { V old = value; value = v; return old; }
        public final String toString() { return key + "=" + value; }
        public final int hashCode() { return Objects.hashCode(key) ^ Objects.hashCode(value); }
        public final boolean equals(Object o) {
            return o instanceof Map.Entry<?, ?> e && Objects.equals(key, e.getKey()) && Objects.equals(value, e.getValue());
        }
    }

    /** A red-black tree node inside a tree bin. It WRAPS the original Node (never copies it). */
    static final class TNode<K, V> {
        Node<K, V> e;
        TNode<K, V> left, right;
        boolean red;
        int size;                                        // subtree size (lets us count bin size cheaply)
        TNode(Node<K, V> e) { this.e = e; this.red = true; this.size = 1; }
    }

    /** What sits in a table slot when the bin has been treeified (JDK: the TreeNode root itself). */
    static final class TreeBin<K, V> {
        TNode<K, V> root;
        int size() { return root == null ? 0 : root.size; }
    }

    // ------------------------------------------------------------------ fields
    Object[] table;            // each slot: null | Node (list head) | TreeBin
    int size;
    int modCount;
    int threshold;             // before the table exists: initial capacity; after: capacity * loadFactor
    final float loadFactor;
    private long seqGen;
    boolean putFirstMode;      // used by MyLinkedHashMap.putFirst (Java 21 SequencedMap)

    // statistics for the demo / tests
    int treeifications, untreeifications, resizes, resizeInsteadOfTreeify;

    // ------------------------------------------------------------------ construction
    public CustomHashMap() { this.loadFactor = DEFAULT_LOAD_FACTOR; }

    public CustomHashMap(int initialCapacity) { this(initialCapacity, DEFAULT_LOAD_FACTOR); }

    public CustomHashMap(int initialCapacity, float loadFactor) {
        if (initialCapacity < 0) throw new IllegalArgumentException("Illegal initial capacity: " + initialCapacity);
        if (loadFactor <= 0 || Float.isNaN(loadFactor)) throw new IllegalArgumentException("Illegal load factor: " + loadFactor);
        this.loadFactor = loadFactor;
        this.threshold = tableSizeFor(Math.min(initialCapacity, MAXIMUM_CAPACITY));   // table is created lazily
    }

    /** Java 19: HashMap.newHashMap(n) — capacity chosen so that n mappings fit without resizing. */
    public static <K, V> CustomHashMap<K, V> newHashMap(int numMappings) {
        if (numMappings < 0) throw new IllegalArgumentException("Negative number of mappings: " + numMappings);
        return new CustomHashMap<>((int) Math.ceil(numMappings / (double) DEFAULT_LOAD_FACTOR));
    }

    /** Smallest power of two >= cap (JDK uses the same bit trick). */
    static int tableSizeFor(int cap) {
        int n = -1 >>> Integer.numberOfLeadingZeros(cap - 1);
        return (n < 0) ? 1 : (n >= MAXIMUM_CAPACITY) ? MAXIMUM_CAPACITY : n + 1;
    }

    /** Spread the high 16 bits into the low 16 bits; null key → 0 (always bucket 0). */
    static int hash(Object key) {
        int h;
        return (key == null) ? 0 : (h = key.hashCode()) ^ (h >>> 16);
    }

    // ------------------------------------------------------------------ hooks for LinkedHashMap
    Node<K, V> newNode(int hash, K key, V value) { return new Node<>(hash, key, value, null, seqGen++); }
    void afterNodeAccess(Node<K, V> e) { }
    void afterNodeInsertion(boolean evict) { }
    void afterNodeRemoval(Node<K, V> e) { }

    // ================================================================== tree-bin ordering
    /** JDK comparableClassFor (simplified): the key's class if it implements Comparable, else null. */
    static Class<?> comparableClassFor(Object x) { return (x instanceof Comparable) ? x.getClass() : null; }

    /** compareTo only if both keys are of exactly the same Comparable class; otherwise 0 ("can't tell"). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static int compareComparables(Class<?> kc, Object k, Object x) {
        return (x == null || x.getClass() != kc) ? 0 : ((Comparable) k).compareTo(x);
    }

    /**
     * Total order of nodes inside a tree bin:
     *   1. hash   2. compareTo when same Comparable class   3. tieBreakOrder: class name, identityHashCode
     *   4. creation sequence (makes the order total so our tree can delete by navigation;
     *      the JDK's tieBreakOrder instead returns an arbitrary -1/1 and deletes via parent pointers).
     */
    static int compareNodes(Node<?, ?> a, Node<?, ?> b) {
        if (a.hash != b.hash) return a.hash < b.hash ? -1 : 1;
        Class<?> kc = comparableClassFor(a.key);
        if (kc != null) {
            int d = compareComparables(kc, a.key, b.key);
            if (d != 0) return d;
        }
        String an = a.key == null ? "" : a.key.getClass().getName();
        String bn = b.key == null ? "" : b.key.getClass().getName();
        int d = an.compareTo(bn);
        if (d != 0) return d;
        int ia = System.identityHashCode(a.key), ib = System.identityHashCode(b.key);
        if (ia != ib) return ia < ib ? -1 : 1;
        return Long.compare(a.seq, b.seq);
    }

    /**
     * Find a key in a tree bin — mirrors JDK TreeNode.find():
     * go by hash; on equal hash try equals; then compareTo; if compareTo can't decide, search BOTH subtrees.
     */
    static <K, V> TNode<K, V> findTree(TNode<K, V> p, int h, Object k) {
        Class<?> kc = null;
        boolean kcLooked = false;
        while (p != null) {
            int ph = p.e.hash;
            if (ph > h) p = p.left;
            else if (ph < h) p = p.right;
            else {
                Object pk = p.e.key;
                if (pk == k || (k != null && k.equals(pk))) return p;
                if (p.left == null) p = p.right;
                else if (p.right == null) p = p.left;
                else {
                    if (!kcLooked) { kc = comparableClassFor(k); kcLooked = true; }
                    int dir;
                    if (kc != null && (dir = compareComparables(kc, k, pk)) != 0) p = (dir < 0) ? p.left : p.right;
                    else {
                        TNode<K, V> q = findTree(p.right, h, k);      // can't decide → search right subtree
                        if (q != null) return q;
                        p = p.left;                                  // ...then continue left
                    }
                }
            }
        }
        return null;
    }

    // ---------------- left-leaning red-black tree primitives (per tree bin)
    private static boolean isRed(TNode<?, ?> x) { return x != null && x.red; }
    private static int sz(TNode<?, ?> x) { return x == null ? 0 : x.size; }

    private static <K, V> TNode<K, V> rotateLeft(TNode<K, V> h) {
        TNode<K, V> x = h.right; h.right = x.left; x.left = h;
        x.red = h.red; h.red = true; x.size = h.size; h.size = 1 + sz(h.left) + sz(h.right);
        return x;
    }
    private static <K, V> TNode<K, V> rotateRight(TNode<K, V> h) {
        TNode<K, V> x = h.left; h.left = x.right; x.right = h;
        x.red = h.red; h.red = true; x.size = h.size; h.size = 1 + sz(h.left) + sz(h.right);
        return x;
    }
    private static void flipColors(TNode<?, ?> h) { h.red = !h.red; h.left.red = !h.left.red; h.right.red = !h.right.red; }
    private static <K, V> TNode<K, V> fixUp(TNode<K, V> h) {
        if (isRed(h.right) && !isRed(h.left)) h = rotateLeft(h);
        if (isRed(h.left) && isRed(h.left.left)) h = rotateRight(h);
        if (isRed(h.left) && isRed(h.right)) flipColors(h);
        h.size = 1 + sz(h.left) + sz(h.right);
        return h;
    }
    private static <K, V> TNode<K, V> moveRedLeft(TNode<K, V> h) {
        flipColors(h);
        if (isRed(h.right.left)) { h.right = rotateRight(h.right); h = rotateLeft(h); flipColors(h); }
        return h;
    }
    private static <K, V> TNode<K, V> moveRedRight(TNode<K, V> h) {
        flipColors(h);
        if (isRed(h.left.left)) { h = rotateRight(h); flipColors(h); }
        return h;
    }

    static <K, V> void treeInsert(TreeBin<K, V> tb, Node<K, V> e) {
        e.next = null;
        tb.root = insert(tb.root, e);
        tb.root.red = false;
    }
    private static <K, V> TNode<K, V> insert(TNode<K, V> h, Node<K, V> e) {
        if (h == null) return new TNode<>(e);
        if (compareNodes(e, h.e) < 0) h.left = insert(h.left, e); else h.right = insert(h.right, e);
        return fixUp(h);
    }

    static <K, V> void treeDelete(TreeBin<K, V> tb, Node<K, V> target) {
        if (!isRed(tb.root.left) && !isRed(tb.root.right)) tb.root.red = true;
        tb.root = delete(tb.root, target);
        if (tb.root != null) tb.root.red = false;
    }
    private static <K, V> TNode<K, V> delete(TNode<K, V> h, Node<K, V> t) {
        if (compareNodes(t, h.e) < 0) {
            if (!isRed(h.left) && !isRed(h.left.left)) h = moveRedLeft(h);
            h.left = delete(h.left, t);
        } else {
            if (isRed(h.left)) h = rotateRight(h);
            if (h.e == t && h.right == null) return null;
            if (!isRed(h.right) && !isRed(h.right.left)) h = moveRedRight(h);
            if (h.e == t) {
                TNode<K, V> m = h.right; while (m.left != null) m = m.left;
                h.e = m.e;                                    // successor's node takes this tree position
                h.right = deleteMin(h.right);
            } else h.right = delete(h.right, t);
        }
        return fixUp(h);
    }
    private static <K, V> TNode<K, V> deleteMin(TNode<K, V> h) {
        if (h.left == null) return null;
        if (!isRed(h.left) && !isRed(h.left.left)) h = moveRedLeft(h);
        h.left = deleteMin(h.left);
        return fixUp(h);
    }

    static <K, V> void inOrder(TNode<K, V> x, List<Node<K, V>> out) {
        if (x == null) return;
        inOrder(x.left, out); out.add(x.e); inOrder(x.right, out);
    }
    static int height(TNode<?, ?> x) { return x == null ? 0 : 1 + Math.max(height(x.left), height(x.right)); }

    // ================================================================== treeify / untreeify
    /** JDK treeifyBin: small table → resize instead; otherwise convert the chain at `index` into a tree. */
    void treeifyBin(Object[] tab, int index) {
        if (tab.length < MIN_TREEIFY_CAPACITY) {
            resizeInsteadOfTreeify++;
            log("[treeifyBin] bin %d has %d nodes but table is only %d (< %d) → RESIZE instead of treeify",
                    index, chainLength((Node<?, ?>) tab[index]), tab.length, MIN_TREEIFY_CAPACITY);
            resize();
            return;
        }
        Object b = tab[index];
        if (!(b instanceof Node)) return;                       // already a tree (or emptied)
        TreeBin<K, V> tb = new TreeBin<>();
        @SuppressWarnings("unchecked") Node<K, V> e = (Node<K, V>) b;
        while (e != null) { Node<K, V> next = e.next; treeInsert(tb, e); e = next; }
        tab[index] = tb;
        treeifications++;
        log("[treeify]    bin %d: linked list of %d nodes → red-black tree (height %d, table %d)",
                index, tb.size(), height(tb.root), tab.length);
    }

    /** Turn a list of nodes back into a plain chain (JDK TreeNode.untreeify). */
    static <K, V> Node<K, V> untreeify(List<Node<K, V>> nodes) {
        Node<K, V> head = null, tail = null;
        for (Node<K, V> n : nodes) {
            n.next = null;
            if (tail == null) head = n; else tail.next = n;
            tail = n;
        }
        return head;
    }

    static int chainLength(Node<?, ?> e) { int c = 0; for (; e != null; e = e.next) c++; return c; }

    // ================================================================== lookup
    @SuppressWarnings("unchecked")
    final Node<K, V> getNode(Object key) {
        Object[] tab = table;
        if (tab == null) return null;
        int h = hash(key);
        Object b = tab[(tab.length - 1) & h];
        if (b instanceof TreeBin<?, ?> tb) {
            TNode<K, V> p = findTree(((TreeBin<K, V>) tb).root, h, key);
            return p == null ? null : p.e;
        }
        for (Node<K, V> e = (Node<K, V>) b; e != null; e = e.next)
            if (e.hash == h && (e.key == key || (key != null && key.equals(e.key)))) return e;
        return null;
    }

    public V get(Object key) { Node<K, V> e = getNode(key); return e == null ? null : e.value; }
    public boolean containsKey(Object key) { return getNode(key) != null; }
    public V getOrDefault(Object key, V def) { Node<K, V> e = getNode(key); return e == null ? def : e.value; }

    public boolean containsValue(Object value) {
        for (Map.Entry<K, V> e : this) if (Objects.equals(value, e.getValue())) return true;
        return false;
    }

    // ================================================================== insert
    public V put(K key, V value) { return putVal(hash(key), key, value, false); }
    public V putIfAbsent(K key, V value) { return putVal(hash(key), key, value, true); }

    @SuppressWarnings("unchecked")
    final V putVal(int hash, K key, V value, boolean onlyIfAbsent) {
        Object[] tab = table;
        if (tab == null || tab.length == 0) tab = resize();                       // 1. lazy table
        int n = tab.length, i = (n - 1) & hash;
        Object b = tab[i];
        Node<K, V> existing = null;

        if (b == null) {
            tab[i] = newNode(hash, key, value);                                  // 2. empty bin
        } else if (b instanceof TreeBin<?, ?> raw) {                             // 3. tree bin: O(log n)
            TreeBin<K, V> tb = (TreeBin<K, V>) raw;
            TNode<K, V> p = findTree(tb.root, hash, key);
            if (p != null) existing = p.e;
            else treeInsert(tb, newNode(hash, key, value));
        } else {                                                                 // 4. list bin
            Node<K, V> p = (Node<K, V>) b;
            for (int binCount = 0; ; ++binCount) {
                if (p.hash == hash && (p.key == key || (key != null && key.equals(p.key)))) { existing = p; break; }
                if (p.next == null) {
                    p.next = newNode(hash, key, value);                          //    TAIL insertion (Java 8+)
                    // binCount = index of p; the bin now holds binCount + 2 nodes.
                    // binCount >= 7  ⇔  the chain just grew from 8 to 9+ nodes  → try to treeify.
                    if (binCount >= TREEIFY_THRESHOLD - 1) treeifyBin(tab, i);
                    break;
                }
                p = p.next;
            }
        }

        if (existing != null) {                                                  // 5. key already present
            V old = existing.value;
            if (!onlyIfAbsent || old == null) existing.value = value;
            afterNodeAccess(existing);
            return old;
        }
        ++modCount;
        if (++size > threshold) resize();                                        // 6. grow
        afterNodeInsertion(true);
        return null;
    }

    public void putAll(Map<? extends K, ? extends V> m) { m.forEach(this::put); }

    // ================================================================== resize (with tree split / untreeify)
    @SuppressWarnings("unchecked")
    final Object[] resize() {
        Object[] oldTab = table;
        int oldCap = (oldTab == null) ? 0 : oldTab.length;
        int oldThr = threshold, newCap, newThr = 0;
        if (oldCap > 0) {
            if (oldCap >= MAXIMUM_CAPACITY) { threshold = Integer.MAX_VALUE; return oldTab; }
            newCap = oldCap << 1;
            if (newCap < MAXIMUM_CAPACITY && oldCap >= DEFAULT_INITIAL_CAPACITY) newThr = oldThr << 1;
        } else if (oldThr > 0) newCap = oldThr;                                  // capacity requested in constructor
        else { newCap = DEFAULT_INITIAL_CAPACITY; newThr = (int) (DEFAULT_LOAD_FACTOR * DEFAULT_INITIAL_CAPACITY); }
        if (newThr == 0) {
            float ft = newCap * loadFactor;
            newThr = (newCap < MAXIMUM_CAPACITY && ft < MAXIMUM_CAPACITY) ? (int) ft : Integer.MAX_VALUE;
        }
        threshold = newThr;
        Object[] newTab = new Object[newCap];
        table = newTab;
        if (oldTab != null) {
            resizes++;
            log("[resize]     %d → %d buckets (%d entries committed so far, new threshold=%d)", oldCap, newCap, size, newThr);
            for (int j = 0; j < oldCap; j++) {
                Object b = oldTab[j];
                if (b == null) continue;
                oldTab[j] = null;
                if (b instanceof TreeBin<?, ?> tb) splitTree((TreeBin<K, V>) tb, newTab, j, oldCap);
                else {
                    // lo/hi split preserving order — the single bit (hash & oldCap) decides
                    Node<K, V> loHead = null, loTail = null, hiHead = null, hiTail = null, next;
                    for (Node<K, V> e = (Node<K, V>) b; e != null; e = next) {
                        next = e.next;
                        e.next = null;
                        if ((e.hash & oldCap) == 0) { if (loTail == null) loHead = e; else loTail.next = e; loTail = e; }
                        else { if (hiTail == null) hiHead = e; else hiTail.next = e; hiTail = e; }
                    }
                    newTab[j] = loHead;
                    newTab[j + oldCap] = hiHead;
                }
            }
        }
        return newTab;
    }

    /** JDK TreeNode.split: divide a tree bin into lo/hi halves; each half stays a tree or untreeifies. */
    private void splitTree(TreeBin<K, V> tb, Object[] newTab, int j, int oldCap) {
        List<Node<K, V>> all = new ArrayList<>(tb.size());
        inOrder(tb.root, all);
        List<Node<K, V>> lo = new ArrayList<>(), hi = new ArrayList<>();
        for (Node<K, V> e : all) ((e.hash & oldCap) == 0 ? lo : hi).add(e);
        newTab[j] = buildBin(lo, hi.isEmpty() ? tb : null, j);
        newTab[j + oldCap] = buildBin(hi, lo.isEmpty() ? tb : null, j + oldCap);
    }

    private Object buildBin(List<Node<K, V>> nodes, TreeBin<K, V> reusable, int index) {
        if (nodes.isEmpty()) return null;
        if (nodes.size() <= UNTREEIFY_THRESHOLD) {
            untreeifications++;
            log("[untreeify]  resize split put only %d nodes in bin %d (<= %d) → back to a linked list",
                    nodes.size(), index, UNTREEIFY_THRESHOLD);
            return untreeify(nodes);
        }
        if (reusable != null) return reusable;                    // whole tree moved to one side: reuse it
        TreeBin<K, V> t = new TreeBin<>();
        for (Node<K, V> e : nodes) treeInsert(t, e);
        return t;
    }

    // ================================================================== remove
    public V remove(Object key) {
        Node<K, V> e = removeNode(hash(key), key, null, false);
        return e == null ? null : e.value;
    }
    public boolean remove(Object key, Object value) { return removeNode(hash(key), key, value, true) != null; }

    @SuppressWarnings("unchecked")
    final Node<K, V> removeNode(int hash, Object key, Object value, boolean matchValue) {
        Object[] tab = table;
        if (tab == null) return null;
        int i = (tab.length - 1) & hash;
        Object b = tab[i];
        if (b instanceof TreeBin<?, ?> raw) {
            TreeBin<K, V> tb = (TreeBin<K, V>) raw;
            TNode<K, V> p = findTree(tb.root, hash, key);
            if (p == null || (matchValue && !Objects.equals(value, p.e.value))) return null;
            Node<K, V> node = p.e;
            treeDelete(tb, node);
            if (tb.size() <= UNTREEIFY_THRESHOLD) {                // tree became too small → list again
                List<Node<K, V>> rest = new ArrayList<>(tb.size());
                inOrder(tb.root, rest);
                tab[i] = untreeify(rest);
                untreeifications++;
                log("[untreeify]  bin %d shrank to %d nodes after remove → back to a linked list", i, rest.size());
            }
            ++modCount; --size;
            afterNodeRemoval(node);
            return node;
        }
        Node<K, V> prev = null;
        for (Node<K, V> e = (Node<K, V>) b; e != null; prev = e, e = e.next) {
            if (e.hash == hash && (e.key == key || (key != null && key.equals(e.key)))) {
                if (matchValue && !Objects.equals(value, e.value)) return null;
                if (prev == null) tab[i] = e.next; else prev.next = e.next;
                e.next = null;
                ++modCount; --size;
                afterNodeRemoval(e);
                return e;
            }
        }
        return null;
    }

    public void clear() {
        if (table != null && size > 0) { modCount++; size = 0; Arrays.fill(table, null); }
    }

    // ================================================================== Java 8 default-method family
    public boolean replace(K key, V oldValue, V newValue) {
        Node<K, V> e = getNode(key);
        if (e != null && Objects.equals(e.value, oldValue)) { e.value = newValue; afterNodeAccess(e); return true; }
        return false;
    }
    public V replace(K key, V value) {
        Node<K, V> e = getNode(key);
        if (e == null) return null;
        V old = e.value; e.value = value; afterNodeAccess(e); return old;
    }

    /** Java 9+: throws ConcurrentModificationException if mappingFunction modifies this map. */
    public V computeIfAbsent(K key, Function<? super K, ? extends V> fn) {
        Objects.requireNonNull(fn);
        Node<K, V> e = getNode(key);
        if (e != null && e.value != null) { afterNodeAccess(e); return e.value; }
        int mc = modCount;
        V v = fn.apply(key);
        if (mc != modCount) throw new ConcurrentModificationException("mapping function modified the map");
        if (v == null) return null;
        if (e != null) { e.value = v; afterNodeAccess(e); return v; }
        putVal(hash(key), key, v, false);
        return v;
    }

    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> fn) {
        Objects.requireNonNull(fn);
        Node<K, V> e = getNode(key);
        if (e == null || e.value == null) return null;
        int mc = modCount;
        V v = fn.apply(key, e.value);
        if (mc != modCount) throw new ConcurrentModificationException();
        if (v == null) { removeNode(e.hash, key, null, false); return null; }
        e.value = v; afterNodeAccess(e);
        return v;
    }

    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> fn) {
        Objects.requireNonNull(fn);
        Node<K, V> e = getNode(key);
        V old = e == null ? null : e.value;
        int mc = modCount;
        V v = fn.apply(key, old);
        if (mc != modCount) throw new ConcurrentModificationException();
        if (e != null) {
            if (v == null) removeNode(e.hash, key, null, false); else { e.value = v; afterNodeAccess(e); }
        } else if (v != null) putVal(hash(key), key, v, false);
        return v;
    }

    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> fn) {
        Objects.requireNonNull(value); Objects.requireNonNull(fn);           // merge rejects null values
        Node<K, V> e = getNode(key);
        if (e == null) { putVal(hash(key), key, value, false); return value; }
        V v;
        if (e.value == null) v = value;
        else {
            int mc = modCount;
            v = fn.apply(e.value, value);
            if (mc != modCount) throw new ConcurrentModificationException();
        }
        if (v == null) removeNode(e.hash, key, null, false); else { e.value = v; afterNodeAccess(e); }
        return v;
    }

    public void forEach(BiConsumer<? super K, ? super V> action) {
        int mc = modCount;
        for (Map.Entry<K, V> e : this) action.accept(e.getKey(), e.getValue());
        if (mc != modCount) throw new ConcurrentModificationException();
    }

    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> fn) {
        int mc = modCount;
        for (Map.Entry<K, V> e : this) e.setValue(fn.apply(e.getKey(), e.getValue()));
        if (mc != modCount) throw new ConcurrentModificationException();
    }

    // ================================================================== size & iteration
    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }
    int capacity() { return table == null ? 0 : table.length; }

    /** Fail-fast iterator over all entries, bin by bin (tree bins are walked in tree order). */
    @Override public Iterator<Map.Entry<K, V>> iterator() {
        return new Iterator<>() {
            int bin = 0, expectedModCount = modCount;
            final Object[] tab = table;
            Iterator<Node<K, V>> current = Collections.emptyIterator();
            Node<K, V> lastReturned;

            @SuppressWarnings("unchecked")
            private void advance() {
                while (!current.hasNext() && tab != null && bin < tab.length) {
                    Object b = tab[bin++];
                    if (b == null) continue;
                    List<Node<K, V>> nodes = new ArrayList<>();
                    if (b instanceof TreeBin<?, ?> tb) inOrder(((TreeBin<K, V>) tb).root, nodes);
                    else for (Node<K, V> e = (Node<K, V>) b; e != null; e = e.next) nodes.add(e);
                    current = nodes.iterator();
                }
            }
            public boolean hasNext() { advance(); return current.hasNext(); }
            public Map.Entry<K, V> next() {
                if (modCount != expectedModCount) throw new ConcurrentModificationException();
                if (!hasNext()) throw new NoSuchElementException();
                return lastReturned = current.next();
            }
            public void remove() {
                if (lastReturned == null) throw new IllegalStateException();
                if (modCount != expectedModCount) throw new ConcurrentModificationException();
                removeNode(lastReturned.hash, lastReturned.key, null, false);
                lastReturned = null;
                expectedModCount = modCount;
            }
        };
    }

    /** All keys (used by MyHashSet). */
    public List<K> keys() { List<K> out = new ArrayList<>(size); for (Map.Entry<K, V> e : this) out.add(e.getKey()); return out; }

    public Map<K, V> toJdkMap() { Map<K, V> m = new HashMap<>(); for (Map.Entry<K, V> e : this) m.put(e.getKey(), e.getValue()); return m; }

    @Override public String toString() {
        StringJoiner sj = new StringJoiner(", ", "{", "}");
        for (Map.Entry<K, V> e : this) sj.add(e.getKey() + "=" + e.getValue());
        return sj.toString();
    }

    // ================================================================== diagnostics
    void log(String fmt, Object... args) { if (verbose) System.out.println("   " + String.format(fmt, args)); }

    /** Visual dump: one line per non-empty bin, saying LIST or TREE. */
    @SuppressWarnings("unchecked")
    public String dump() {
        StringBuilder sb = new StringBuilder();
        if (table == null) return "   (no table yet)\n";
        for (int i = 0; i < table.length; i++) {
            Object b = table[i];
            if (b == null) continue;
            if (b instanceof TreeBin<?, ?> tb) {
                TreeBin<K, V> t = (TreeBin<K, V>) tb;
                sb.append(String.format("   [%3d] TREE (%d nodes, height %d, root %s)%n", i, t.size(), height(t.root), t.root.e.key));
            } else {
                sb.append(String.format("   [%3d] LIST (%d): ", i, chainLength((Node<?, ?>) b)));
                for (Node<K, V> e = (Node<K, V>) b; e != null; e = e.next) sb.append(e.key).append(e.next != null ? " → " : "");
                sb.append('\n');
            }
        }
        return sb.toString();
    }

    /** Sideways picture of one tree bin (rotate your head left; * = red link). */
    @SuppressWarnings("unchecked")
    public String drawTreeBin(Object key) {
        Object b = table[(table.length - 1) & hash(key)];
        if (!(b instanceof TreeBin<?, ?> tb)) return "   (bin is a list)\n";
        StringBuilder sb = new StringBuilder();
        draw(((TreeBin<K, V>) tb).root, "   ", sb);
        return sb.toString();
    }
    private void draw(TNode<K, V> x, String indent, StringBuilder sb) {
        if (x == null) return;
        draw(x.right, indent + "        ", sb);
        sb.append(indent).append(x.e.key).append(x.red ? "*" : "").append('\n');
        draw(x.left, indent + "        ", sb);
    }

    /** Verifies every tree bin: red-black rules, sizes, and that every node is in the right bucket. */
    @SuppressWarnings("unchecked")
    boolean checkInvariants() {
        int counted = 0;
        for (int i = 0; table != null && i < table.length; i++) {
            Object b = table[i];
            if (b instanceof TreeBin<?, ?> tb) {
                TNode<K, V> r = ((TreeBin<K, V>) tb).root;
                if (r == null || r.red || blackHeight(r) < 0 || !sizesOk(r)) return false;
                if (r.size <= UNTREEIFY_THRESHOLD) return false;              // should have been untreeified
                List<Node<K, V>> nodes = new ArrayList<>(); inOrder(r, nodes);
                for (int k = 1; k < nodes.size(); k++) if (compareNodes(nodes.get(k - 1), nodes.get(k)) >= 0) return false;
                for (Node<K, V> n : nodes) if (((table.length - 1) & n.hash) != i) return false;
                counted += nodes.size();
            } else for (Node<K, V> e = (Node<K, V>) b; e != null; e = e.next) {
                if (((table.length - 1) & e.hash) != i) return false;
                counted++;
            }
        }
        return counted == size;
    }
    private int blackHeight(TNode<K, V> x) {
        if (x == null) return 0;
        if (isRed(x.right)) return -1;                                   // left-leaning rule
        if (isRed(x) && isRed(x.left)) return -1;                        // no two reds in a row
        int l = blackHeight(x.left), r = blackHeight(x.right);
        if (l < 0 || r < 0 || l != r) return -1;
        return l + (x.red ? 0 : 1);
    }
    private boolean sizesOk(TNode<K, V> x) {
        return x == null || (x.size == 1 + sz(x.left) + sz(x.right) && sizesOk(x.left) && sizesOk(x.right));
    }

    // ================================================================== demo + self-test
    /** Every instance has the SAME hashCode → all land in one bucket. Comparable → tree can order them. */
    record Colliding(int id) implements Comparable<Colliding> {
        @Override public int hashCode() { return 42; }
        @Override public int compareTo(Colliding o) { return Integer.compare(id, o.id); }
        @Override public String toString() { return "C" + id; }
    }
    /** Same hashCode, NOT Comparable → tree falls back to tieBreakOrder and searches both subtrees. */
    record NoCompare(int id) {
        @Override public int hashCode() { return 7; }
        @Override public String toString() { return "N" + id; }
    }
    /** Controls the hash bits exactly (for the lo/hi split demo). */
    record Hashed(int id, int h) implements Comparable<Hashed> {
        @Override public int hashCode() { return h; }
        @Override public int compareTo(Hashed o) { return Integer.compare(id, o.id); }
        @Override public String toString() { return "H" + id; }
    }

    public static void main(String[] args) {
        System.out.println("════════ 1. TREEIFICATION: 12 keys with the same hashCode, default table 16 ════════");
        CustomHashMap<Colliding, Integer> m = new CustomHashMap<>();
        for (int i = 1; i <= 12; i++) {
            System.out.println("put(C" + i + ")");
            m.put(new Colliding(i), i);
        }
        System.out.print(m.dump());
        System.out.println("Tree bin picture (rotate head left, * = red):");
        System.out.print(m.drawTreeBin(new Colliding(1)));
        System.out.println("get(C7) = " + m.get(new Colliding(7)) + "   (a NEW instance → found via hash + compareTo)");

        System.out.println("\n════════ 2. UNTREEIFY after removals (tree shrinks to <= 6) ════════");
        for (int i = 1; i <= 6; i++) { System.out.println("remove(C" + i + ")"); m.remove(new Colliding(i)); }
        System.out.print(m.dump());

        System.out.println("\n════════ 3. UNTREEIFY during resize: a 12-node tree split 6 / 6 ════════");
        verbose = false;
        CustomHashMap<Object, Integer> s = new CustomHashMap<>(64);
        for (int i = 0; i < 12; i++) s.put(new Hashed(i, 5 + (i % 2) * 64), i);   // all → bin 5 in a 64 table; bit 64 alternates
        verbose = true;
        System.out.println("before resize:"); System.out.print(s.dump());
        System.out.println("adding 37 ordinary Integer keys (bins 10..46) to exceed threshold 48 …");
        for (int i = 0; i < 37; i++) s.put(10 + i, i);                          // Integer keys land in bins 10..46, not 5/69
        System.out.println("bins 5 and 69 after the resize:");
        for (String line : s.dump().split("\n")) if (line.contains("[  5]") || line.contains("[ 69]")) System.out.println(line);

        System.out.println("\n════════ 4. Non-Comparable colliding keys → tieBreakOrder + two-sided search ════════");
        verbose = false;
        CustomHashMap<NoCompare, String> nc = new CustomHashMap<>(64);
        for (int i = 0; i < 20; i++) nc.put(new NoCompare(i), "v" + i);
        System.out.print(nc.dump());
        System.out.println("get(new NoCompare(13)) = " + nc.get(new NoCompare(13)) + "   (equal but different instance — still found)");

        System.out.println("\n════════ 5. Java 8/9/19 API ════════");
        CustomHashMap<String, Integer> api = CustomHashMap.newHashMap(100);
        api.put("a", 1);
        System.out.println("newHashMap(100) → capacity " + api.capacity() + " (ceil(100/0.75)=134 → next power of two)");
        api.merge("a", 10, Integer::sum);
        api.computeIfAbsent("b", k -> 2);
        api.compute("c", (k, v) -> v == null ? 3 : v + 1);
        api.computeIfPresent("b", (k, v) -> v * 100);
        System.out.println("merge/computeIfAbsent/compute/computeIfPresent → " + new TreeMap<>(api.toJdkMap()));
        try { api.computeIfAbsent("x", k -> { api.put("y", 0); return 1; }); }
        catch (ConcurrentModificationException e) { System.out.println("computeIfAbsent modifying the map → ConcurrentModificationException (Java 9+ behaviour) ✔"); }
        try { for (Map.Entry<String, Integer> e : api) api.put("zzz" + e.getKey(), 0); }
        catch (ConcurrentModificationException e) { System.out.println("put during iteration → fail-fast ConcurrentModificationException ✔"); }

        System.out.println("\n════════ 6. Differential test vs java.util.HashMap (with forced collisions) ════════");
        verbose = false;
        randomTest(7, 200_000);
    }

    static void randomTest(long seed, int ops) {
        Random r = new Random(seed);
        CustomHashMap<Object, Integer> a = new CustomHashMap<>();
        Map<Object, Integer> b = new HashMap<>();
        for (int op = 0; op < ops; op++) {
            Object k = switch (r.nextInt(6)) {
                case 0 -> new Colliding(r.nextInt(60));       // one giant collision chain (comparable)
                case 1 -> new NoCompare(r.nextInt(30));       // collision chain (not comparable)
                case 2 -> new Hashed(r.nextInt(80), r.nextInt(4) * 128 + 3);   // few hash values, split on resize
                case 3 -> r.nextInt(20) == 0 ? null : (Object) r.nextInt(3000);
                case 4 -> "s" + r.nextInt(500);
                default -> r.nextBoolean() ? "Aa" : "BB";     // real String collision
            };
            int v = r.nextInt(100);
            switch (r.nextInt(12)) {
                case 0, 1, 2 -> check(Objects.equals(a.put(k, v), b.put(k, v)));
                case 3 -> check(Objects.equals(a.get(k), b.get(k)));
                case 4, 5 -> check(Objects.equals(a.remove(k), b.remove(k)));
                case 6 -> check(Objects.equals(a.putIfAbsent(k, v), b.putIfAbsent(k, v)));
                case 7 -> check(Objects.equals(a.merge(k, v, Integer::sum), b.merge(k, v, Integer::sum)));
                case 8 -> check(Objects.equals(a.computeIfAbsent(k, x -> v), b.computeIfAbsent(k, x -> v)));
                case 9 -> check(Objects.equals(a.compute(k, (x, o) -> o == null ? Integer.valueOf(v) : (o % 3 == 0 ? null : Integer.valueOf(o + 1))),
                                               b.compute(k, (x, o) -> o == null ? Integer.valueOf(v) : (o % 3 == 0 ? null : Integer.valueOf(o + 1)))));
                case 10 -> check(a.remove(k, v) == b.remove(k, v));
                case 11 -> check(a.containsKey(k) == b.containsKey(k));
            }
            check(a.size() == b.size());
            if (op % 20_000 == 0) {                                 // occasional iterator.remove sweep
                Iterator<Map.Entry<Object, Integer>> it = a.iterator();
                while (it.hasNext()) { Map.Entry<Object, Integer> e = it.next(); if (e.getValue() % 7 == 0) { it.remove(); b.remove(e.getKey()); } }
                check(a.checkInvariants());
            }
        }
        check(a.toJdkMap().equals(b));
        check(a.checkInvariants());
        System.out.printf("%,d random ops match java.util.HashMap ✔  (size=%d, capacity=%d)%n", ops, a.size(), a.capacity());
        System.out.printf("   treeifications=%d, untreeifications=%d, resizes=%d, resize-instead-of-treeify=%d, all tree bins RB-valid ✔%n",
                a.treeifications, a.untreeifications, a.resizes, a.resizeInsteadOfTreeify);
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
