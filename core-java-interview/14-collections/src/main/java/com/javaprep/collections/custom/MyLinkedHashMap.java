package com.javaprep.collections.custom;

import java.util.*;

/**
 * MyLinkedHashMap — built exactly the way java.util.LinkedHashMap is built: it EXTENDS the hash map and
 * overrides four hooks the hash map calls at the right moments.
 *
 *   newNode(...)             create an Entry that also has before/after links, and link it at the tail
 *   afterNodeAccess(e)       accessOrder == true → move e to the tail (most-recently-used); modCount++
 *   afterNodeInsertion(ev)   if removeEldestEntry(head) → remove head (least-recently-used)  ← LRU eviction
 *   afterNodeRemoval(e)      unlink e from the doubly linked list
 *
 * Java 21 SequencedMap methods: firstEntry, lastEntry, pollFirstEntry, pollLastEntry, putFirst, putLast,
 * sequencedKeySet / reversed views (here: keysInOrder / reversedKeys).
 *
 * Because CustomHashMap's treeify/untreeify re-use the same Node objects, the before/after order survives
 * treeification (the JDK achieves the same via replacementTreeNode()/transferLinks()).
 *
 * Compile together:  javac CustomHashMap.java MyLinkedHashMap.java && java MyLinkedHashMap
 */
public class MyLinkedHashMap<K, V> extends CustomHashMap<K, V> {

    static final class Entry<K, V> extends Node<K, V> {
        Entry<K, V> before, after;
        Entry(int hash, K key, V value, long seq) { super(hash, key, value, null, seq); }
    }

    Entry<K, V> head;                 // eldest (LRU in access order)
    Entry<K, V> tail;                 // youngest (MRU in access order)
    final boolean accessOrder;
    private long seq;

    public MyLinkedHashMap() { this(16, 0.75f, false); }
    public MyLinkedHashMap(int initialCapacity, float loadFactor, boolean accessOrder) {
        super(initialCapacity, loadFactor);
        this.accessOrder = accessOrder;
    }

    /** Override to implement a bounded cache (LRU when accessOrder = true). */
    protected boolean removeEldestEntry(Map.Entry<K, V> eldest) { return false; }

    // ------------------------------------------------------------- linked-list helpers
    private void linkLast(Entry<K, V> p) {
        Entry<K, V> last = tail; tail = p;
        if (last == null) head = p; else { p.before = last; last.after = p; }
    }
    private void linkFirst(Entry<K, V> p) {
        Entry<K, V> first = head; head = p;
        if (first == null) tail = p; else { p.after = first; first.before = p; }
    }
    private void unlink(Entry<K, V> p) {
        Entry<K, V> b = p.before, a = p.after;
        p.before = p.after = null;
        if (b == null) head = a; else b.after = a;
        if (a == null) tail = b; else a.before = b;
    }

    // ------------------------------------------------------------- the four hooks
    @Override Node<K, V> newNode(int hash, K key, V value) {
        Entry<K, V> p = new Entry<>(hash, key, value, seq++);
        if (putFirstMode) linkFirst(p); else linkLast(p);
        return p;
    }

    @Override void afterNodeAccess(Node<K, V> e) {
        Entry<K, V> p = (Entry<K, V>) e;
        if (putFirstMode) { if (head != p) { unlink(p); linkFirst(p); ++modCount; } return; }
        if (accessOrder && tail != p) {
            unlink(p);
            linkLast(p);
            ++modCount;                    // ← why get() is a STRUCTURAL modification in access-order mode
        }
    }

    @Override void afterNodeInsertion(boolean evict) {
        Entry<K, V> first = head;
        if (evict && first != null && removeEldestEntry(first)) removeNode(first.hash, first.key, null, false);
    }

    @Override void afterNodeRemoval(Node<K, V> e) { unlink((Entry<K, V>) e); }

    // ------------------------------------------------------------- reads that count as "access"
    @Override public V get(Object key) {
        Node<K, V> e = getNode(key);
        if (e == null) return null;
        if (accessOrder) afterNodeAccess(e);
        return e.value;
    }
    @Override public V getOrDefault(Object key, V def) {
        Node<K, V> e = getNode(key);
        if (e == null) return def;
        if (accessOrder) afterNodeAccess(e);
        return e.value;
    }

    @Override public void clear() { super.clear(); head = tail = null; }

    // ------------------------------------------------------------- Java 21 SequencedMap
    public Map.Entry<K, V> firstEntry() { return head == null ? null : new AbstractMap.SimpleImmutableEntry<>(head.key, head.value); }
    public Map.Entry<K, V> lastEntry()  { return tail == null ? null : new AbstractMap.SimpleImmutableEntry<>(tail.key, tail.value); }

    public Map.Entry<K, V> pollFirstEntry() {
        Entry<K, V> e = head;
        if (e == null) return null;
        removeNode(e.hash, e.key, null, false);
        return new AbstractMap.SimpleImmutableEntry<>(e.key, e.value);
    }
    public Map.Entry<K, V> pollLastEntry() {
        Entry<K, V> e = tail;
        if (e == null) return null;
        removeNode(e.hash, e.key, null, false);
        return new AbstractMap.SimpleImmutableEntry<>(e.key, e.value);
    }

    /** Insert (or move) the mapping to the FRONT. */
    public V putFirst(K key, V value) {
        putFirstMode = true;
        try { return put(key, value); } finally { putFirstMode = false; }
    }

    /** Insert (or move) the mapping to the END — even in insertion-order mode. */
    public V putLast(K key, V value) {
        Node<K, V> e = getNode(key);
        if (e != null) { Entry<K, V> p = (Entry<K, V>) e; if (tail != p) { unlink(p); linkLast(p); ++modCount; } }
        return put(key, value);
    }

    public List<K> keysInOrder()  { List<K> l = new ArrayList<>(size); for (Entry<K, V> e = head; e != null; e = e.after) l.add(e.key); return l; }
    public List<K> reversedKeys() { List<K> l = new ArrayList<>(size); for (Entry<K, V> e = tail; e != null; e = e.before) l.add(e.key); return l; }

    /** Iteration follows the linked list: O(size), not O(capacity). Fail-fast. */
    @Override public Iterator<Map.Entry<K, V>> iterator() {
        return new Iterator<>() {
            Entry<K, V> next = head, last;
            int expected = modCount;
            public boolean hasNext() { return next != null; }
            public Map.Entry<K, V> next() {
                if (modCount != expected) throw new ConcurrentModificationException();
                if (next == null) throw new NoSuchElementException();
                last = next; next = next.after;
                return last;
            }
            public void remove() {
                if (last == null) throw new IllegalStateException();
                if (modCount != expected) throw new ConcurrentModificationException();
                removeNode(last.hash, last.key, null, false);
                last = null; expected = modCount;
            }
        };
    }

    // ------------------------------------------------------------- demo + differential tests
    public static void main(String[] args) {
        CustomHashMap.verbose = false;

        System.out.println("── insertion order ──");
        MyLinkedHashMap<String, Integer> ins = new MyLinkedHashMap<>();
        ins.put("b", 2); ins.put("a", 1); ins.put("c", 3); ins.put("a", 10);
        System.out.println("put b,a,c,a(again) → " + ins.keysInOrder() + "   (re-put keeps position)");

        System.out.println("── Java 21 SequencedMap ──");
        ins.putFirst("z", 0); ins.putLast("b", 22);
        System.out.println("putFirst(z), putLast(b) → " + ins.keysInOrder());
        System.out.println("firstEntry=" + ins.firstEntry() + " lastEntry=" + ins.lastEntry() + " reversed=" + ins.reversedKeys());
        System.out.println("pollFirstEntry=" + ins.pollFirstEntry() + " → " + ins.keysInOrder());

        System.out.println("── access order + LRU (capacity 3) ──");
        MyLinkedHashMap<Integer, String> lru = new MyLinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<Integer, String> e) { return size() > 3; }
        };
        lru.put(1, "one"); lru.put(2, "two"); lru.put(3, "three");
        lru.get(1);
        lru.put(4, "four");
        System.out.println("put 1,2,3 · get(1) · put 4 → " + lru.keysInOrder() + "   (2 was least-recently-used → evicted)");
        try { for (Map.Entry<Integer, String> e : lru) lru.get(e.getKey()); }
        catch (ConcurrentModificationException e) { System.out.println("get() while iterating an access-ordered map → ConcurrentModificationException ✔"); }

        System.out.println("── order survives treeification ──");
        MyLinkedHashMap<CustomHashMap.Colliding, Integer> col = new MyLinkedHashMap<>(64, 0.75f, false);
        for (int i = 20; i > 0; i--) col.put(new CustomHashMap.Colliding(i), i);   // 20 colliding keys → tree bin
        System.out.print(col.dump());
        System.out.println("iteration order (insertion) = " + col.keysInOrder());

        // differential tests vs java.util.LinkedHashMap (Java 21), with collisions → treeify/untreeify happen
        for (boolean accessOrder : new boolean[]{false, true}) {
            Random r = new Random(accessOrder ? 2 : 1);
            MyLinkedHashMap<Object, Integer> a = new MyLinkedHashMap<>(16, 0.75f, accessOrder) {
                @Override protected boolean removeEldestEntry(Map.Entry<Object, Integer> e) { return size() > 400; }
            };
            LinkedHashMap<Object, Integer> b = new LinkedHashMap<>(16, 0.75f, accessOrder) {
                @Override protected boolean removeEldestEntry(Map.Entry<Object, Integer> e) { return size() > 400; }
            };
            for (int op = 0; op < 150_000; op++) {
                Object k = r.nextInt(3) == 0 ? new CustomHashMap.Colliding(r.nextInt(40)) : (Object) r.nextInt(700);
                int v = r.nextInt(1000);
                switch (r.nextInt(9)) {
                    case 0, 1, 2 -> check(Objects.equals(a.put(k, v), b.put(k, v)));
                    case 3 -> check(Objects.equals(a.get(k), b.get(k)));
                    case 4 -> check(Objects.equals(a.remove(k), b.remove(k)));
                    case 5 -> check(Objects.equals(a.putFirst(k, v), b.putFirst(k, v)));
                    case 6 -> check(Objects.equals(a.putLast(k, v), b.putLast(k, v)));
                    case 7 -> check(Objects.equals(a.pollFirstEntry(), b.pollFirstEntry()));
                    case 8 -> check(Objects.equals(a.merge(k, v, Integer::sum), b.merge(k, v, Integer::sum)));
                }
                check(a.size() == b.size());
                if (op % 5_000 == 0) check(a.keysInOrder().equals(new ArrayList<>(b.keySet())) && a.checkInvariants());
            }
            check(a.keysInOrder().equals(new ArrayList<>(b.keySet())));
            check(a.reversedKeys().equals(new ArrayList<>(b.reversed().keySet())));
            System.out.printf("150,000 random ops (accessOrder=%b, LRU cap 400, putFirst/putLast/pollFirstEntry) match java.util.LinkedHashMap ✔ "
                    + "(treeify=%d, untreeify=%d)%n", accessOrder, a.treeifications, a.untreeifications);
        }
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
