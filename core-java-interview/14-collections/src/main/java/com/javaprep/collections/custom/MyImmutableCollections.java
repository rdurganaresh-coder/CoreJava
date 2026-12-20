package com.javaprep.collections.custom;

import java.util.*;

/**
 * MyImmutableCollections — how java.util.ImmutableCollections (Java 9+) implements List.of / Set.of / Map.of.
 *
 *  List.of(a)    / List.of(a,b)  → List12   two fields e0, e1 (e1 = EMPTY sentinel for size 1) — no array at all
 *  List.of(...)  3+              → ListN    a trusted Object[] (no defensive copy needed: varargs array is fresh)
 *  Stream.toList() (Java 16)     → ListN with allowNulls = true  (List.of rejects nulls, toList allows them)
 *  List.copyOf(c) (Java 10)      → returns c ITSELF if c is already an immutable list (zero-copy)
 *
 *  Set.of(...)  3+  → SetN : open addressing, table length = 2 × size (EXPAND_FACTOR), LINEAR PROBING,
 *                    duplicates detected at construction → IllegalArgumentException
 *  Map.of(...)  2+  → MapN : keys and values INTERLEAVED in one array [k0, v0, k1, v1 …], probing on the key slots
 *
 *  SALT: a random value fixed once per JVM. It picks where Set/Map iteration STARTS and in which DIRECTION it walks,
 *        so iteration order changes from run to run — on purpose, so code never relies on it.
 *
 *  Everything: no nulls (NPE even for contains(null)), every mutator throws UnsupportedOperationException.
 *
 * Run: java MyImmutableCollections.java
 */
public final class MyImmutableCollections {

    // JDK: SALT32L derived from a per-JVM random seed; REVERSE derived from its low bit.
    static long SALT32L = new Random().nextLong() & 0xFFFF_FFFFL;
    static boolean REVERSE = (SALT32L & 1) == 0;
    static final int EXPAND_FACTOR = 2;
    static final Object EMPTY = new Object();

    static UnsupportedOperationException uoe() { return new UnsupportedOperationException(); }

    // ============================================================ base list: all mutators throw
    abstract static class AbstractImmutableList<E> extends AbstractList<E> implements RandomAccess {
        @Override public boolean add(E e) { throw uoe(); }
        @Override public E set(int i, E e) { throw uoe(); }
        @Override public E remove(int i) { throw uoe(); }
        @Override public boolean remove(Object o) { throw uoe(); }
        @Override public void clear() { throw uoe(); }
        @Override public boolean removeIf(java.util.function.Predicate<? super E> p) { throw uoe(); }
        @Override public int indexOf(Object o) {
            if (!allowNulls() && o == null) throw new NullPointerException();   // List.of(...).contains(null) → NPE
            for (int i = 0, s = size(); i < s; i++) if (Objects.equals(o, get(i))) return i;
            return -1;
        }
        @Override public boolean contains(Object o) { return indexOf(o) >= 0; }
        boolean allowNulls() { return false; }
    }

    static final class List12<E> extends AbstractImmutableList<E> {
        final E e0; final Object e1;
        List12(E e0) { this.e0 = Objects.requireNonNull(e0); this.e1 = EMPTY; }
        List12(E e0, E e1) { this.e0 = Objects.requireNonNull(e0); this.e1 = Objects.requireNonNull(e1); }
        @Override public int size() { return e1 != EMPTY ? 2 : 1; }
        @SuppressWarnings("unchecked")
        @Override public E get(int i) {
            if (i == 0) return e0;
            if (i == 1 && e1 != EMPTY) return (E) e1;
            throw new IndexOutOfBoundsException("Index: " + i + " Size: " + size());
        }
    }

    static final class ListN<E> extends AbstractImmutableList<E> {
        static final ListN<?> EMPTY_LIST = new ListN<>(new Object[0], false);
        final E[] elements; final boolean allowNulls;
        ListN(E[] elements, boolean allowNulls) { this.elements = elements; this.allowNulls = allowNulls; }
        @Override public int size() { return elements.length; }
        @Override public E get(int i) { return elements[i]; }
        @Override boolean allowNulls() { return allowNulls; }
    }

    @SafeVarargs @SuppressWarnings("unchecked")
    static <E> List<E> listOf(E... es) {
        return switch (es.length) {
            case 0 -> (List<E>) ListN.EMPTY_LIST;
            case 1 -> new List12<>(es[0]);
            case 2 -> new List12<>(es[0], es[1]);
            default -> { for (E e : es) Objects.requireNonNull(e); yield new ListN<>(es.clone(), false); }
        };
    }

    /** Java 10 copyOf: zero-copy if already one of ours. */
    @SuppressWarnings("unchecked")
    static <E> List<E> listCopyOf(Collection<? extends E> c) {
        if (c instanceof AbstractImmutableList<?> l && !l.allowNulls()) return (List<E>) l;
        return (List<E>) listOf(c.toArray());
    }

    /** Java 16 Stream.toList(): trusted array, nulls ALLOWED. */
    @SuppressWarnings("unchecked")
    static <E> List<E> listFromTrustedArrayNullsAllowed(Object[] a) { return new ListN<>((E[]) a, true); }

    // ============================================================ SetN: open addressing + linear probing
    static final class SetN<E> extends AbstractSet<E> {
        final Object[] elements;          // length = EXPAND_FACTOR * size, null = empty slot
        final int size;

        @SafeVarargs SetN(E... input) {
            size = input.length;
            elements = new Object[EXPAND_FACTOR * input.length];
            for (E e : input) {
                int idx = probe(Objects.requireNonNull(e));
                if (idx >= 0) throw new IllegalArgumentException("duplicate element: " + e);
                elements[-(idx + 1)] = e;
            }
        }
        /** Returns index if found, or -(insertionPoint + 1) if absent. */
        int probe(Object pe) {
            int idx = Math.floorMod(pe.hashCode(), elements.length);
            while (true) {
                Object ee = elements[idx];
                if (ee == null) return -idx - 1;
                if (pe.equals(ee)) return idx;
                if (++idx == elements.length) idx = 0;                  // linear probing with wrap-around
            }
        }
        @Override public boolean contains(Object o) { Objects.requireNonNull(o); return size > 0 && probe(o) >= 0; }
        @Override public int size() { return size; }
        @Override public boolean add(E e) { throw uoe(); }
        @Override public boolean remove(Object o) { throw uoe(); }

        /** Start index and direction come from SALT → iteration order differs per JVM run. */
        @Override public Iterator<E> iterator() {
            return new Iterator<>() {
                int remaining = size;
                int idx = (int) ((SALT32L * elements.length) >>> 32);
                @SuppressWarnings("unchecked")
                public E next() {
                    if (remaining <= 0) throw new NoSuchElementException();
                    Object e;
                    do {
                        if (REVERSE) { if (++idx >= elements.length) idx = 0; }
                        else { if (--idx < 0) idx = elements.length - 1; }
                    } while ((e = elements[idx]) == null);
                    remaining--;
                    return (E) e;
                }
                public boolean hasNext() { return remaining > 0; }
            };
        }
        String layout() { StringBuilder sb = new StringBuilder(); for (Object o : elements) sb.append(o == null ? "_" : o).append(' '); return sb.toString(); }
    }

    // ============================================================ MapN: keys/values interleaved
    static final class MapN<K, V> extends AbstractMap<K, V> {
        final Object[] table;             // [k0, v0, k1, v1, …], length = 2 * EXPAND_FACTOR * size
        final int size;

        MapN(Object... kvs) {
            size = kvs.length >> 1;
            table = new Object[EXPAND_FACTOR * kvs.length];
            for (int i = 0; i < kvs.length; i += 2) {
                Object k = Objects.requireNonNull(kvs[i]), v = Objects.requireNonNull(kvs[i + 1]);
                int idx = probe(k);
                if (idx >= 0) throw new IllegalArgumentException("duplicate key: " + k);
                int dest = -(idx + 1);
                table[dest] = k; table[dest + 1] = v;
            }
        }
        /** Probe only even (key) slots: start = floorMod(hash, pairs) << 1, step 2. */
        int probe(Object pk) {
            int idx = Math.floorMod(pk.hashCode(), table.length >> 1) << 1;
            while (true) {
                Object ek = table[idx];
                if (ek == null) return -idx - 1;
                if (pk.equals(ek)) return idx;
                if ((idx += 2) == table.length) idx = 0;
            }
        }
        @SuppressWarnings("unchecked")
        @Override public V get(Object o) { Objects.requireNonNull(o); int i = size == 0 ? -1 : probe(o); return i >= 0 ? (V) table[i + 1] : null; }
        @Override public boolean containsKey(Object o) { Objects.requireNonNull(o); return size > 0 && probe(o) >= 0; }
        @Override public V put(K k, V v) { throw uoe(); }
        @Override public V remove(Object k) { throw uoe(); }
        @Override public int size() { return size; }
        @Override public Set<Map.Entry<K, V>> entrySet() {
            return new AbstractSet<>() {
                @Override public int size() { return size; }
                @Override public Iterator<Map.Entry<K, V>> iterator() {
                    return new Iterator<>() {
                        int remaining = size;
                        int idx = (int) ((SALT32L * (table.length >> 1)) >>> 32) << 1;
                        public boolean hasNext() { return remaining > 0; }
                        @SuppressWarnings("unchecked")
                        public Map.Entry<K, V> next() {
                            if (remaining <= 0) throw new NoSuchElementException();
                            do {
                                if (REVERSE) { if ((idx += 2) >= table.length) idx = 0; }
                                else { if ((idx -= 2) < 0) idx = table.length - 2; }
                            } while (table[idx] == null);
                            remaining--;
                            return new AbstractMap.SimpleImmutableEntry<>((K) table[idx], (V) table[idx + 1]);
                        }
                    };
                }
            };
        }
    }

    // ============================================================ demo + tests
    static String ex(Runnable r) { try { r.run(); return "ok"; } catch (RuntimeException e) { return e.getClass().getSimpleName(); } }

    public static void main(String[] args) {
        List<String> one = listOf("a"), two = listOf("a", "b"), many = listOf("a", "b", "c", "d");
        System.out.println("listOf(\"a\")       → " + one.getClass().getSimpleName() + " " + one + "   (fields e0/e1, no array)");
        System.out.println("listOf(a,b,c,d)   → " + many.getClass().getSimpleName() + " " + many);
        System.out.println("listOf(1, null)   → " + ex(() -> listOf(1, null)));
        System.out.println("many.contains(null) → " + ex(() -> many.contains(null)) + "   many.add(x) → " + ex(() -> many.add("x")));
        System.out.println("listCopyOf(many) == many → " + (listCopyOf(many) == many) + "   (zero-copy)");
        List<String> withNull = listFromTrustedArrayNullsAllowed(new Object[]{"x", null});
        System.out.println("Stream.toList()-style list with null → " + withNull + ", contains(null)=" + withNull.contains(null));

        SetN<String> set = new SetN<>("apple", "banana", "cherry", "date");
        System.out.println("\nSetN table (length 2×4 = 8, linear probing): " + set.layout());
        System.out.println("SetN(a, a) → " + ex(() -> new SetN<>("a", "a")));
        System.out.println("iteration with SALT=" + SALT32L + " REVERSE=" + REVERSE + " → " + new ArrayList<>(set));
        long saved = SALT32L; boolean savedRev = REVERSE;
        SALT32L = 0x9E3779B9L; REVERSE = !savedRev;
        System.out.println("iteration with another JVM's SALT     → " + new ArrayList<>(set) + "   ← same set, different order");
        SALT32L = saved; REVERSE = savedRev;

        MapN<String, Integer> map = new MapN<>("one", 1, "two", 2, "three", 3);
        System.out.println("\nMapN get(two)=" + map.get("two") + "  containsKey(four)=" + map.containsKey("four") + "  entries=" + map.entrySet());
        System.out.println("MapN(k,1,k,2) → " + ex(() -> new MapN<>("k", 1, "k", 2)));

        // differential checks against the real JDK factories
        Random r = new Random(5);
        for (int t = 0; t < 2_000; t++) {
            int n = 3 + r.nextInt(40);
            Set<Integer> distinct = new LinkedHashSet<>();
            while (distinct.size() < n) distinct.add(r.nextInt(1_000) - 500);
            Integer[] arr = distinct.toArray(new Integer[0]);
            SetN<Integer> mine = new SetN<>(arr);
            Set<Integer> jdk = Set.of(arr);
            check(new HashSet<>(mine).equals(jdk) && mine.size() == jdk.size());
            for (int q = -510; q < 510; q += 7) check(mine.contains(q) == jdk.contains(q));
            Object[] kv = new Object[2 * n]; int i = 0;
            for (Integer k : arr) { kv[i++] = k; kv[i++] = k * 10; }
            MapN<Integer, Integer> mm = new MapN<>(kv);
            Map<Integer, Integer> jm = new HashMap<>(); for (Integer k : arr) jm.put(k, k * 10);
            check(new HashMap<>(mm).equals(jm));
            for (int q = -510; q < 510; q += 5) check(Objects.equals(mm.get(q), jm.get(q)));
        }
        System.out.println("\n2,000 random sets/maps: SetN/MapN membership, lookups and contents match Set.of / Map.of ✔");
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
