package com.javaprep.collections.custom;

import java.util.*;

/**
 * MyHashSet — exactly the JDK trick: a HashSet is a HashMap whose keys are the elements
 * and whose values are one shared dummy object (PRESENT).
 *
 *   add(e)      → map.put(e, PRESENT) == null     (null means the key was new)
 *   remove(e)   → map.remove(e) == PRESENT
 *   contains(e) → map.containsKey(e)
 *
 * Uses CustomHashMap.java from this folder.  Compile together:
 *   javac CustomHashMap.java MyHashSet.java && java MyHashSet
 */
public class MyHashSet<E> implements Iterable<E> {
    private static final Object PRESENT = new Object();
    private final CustomHashMap<E, Object> map = new CustomHashMap<>();

    public boolean add(E e)            { return map.put(e, PRESENT) == null; }
    public boolean remove(Object o)    { return map.remove(o) == PRESENT; }
    public boolean contains(Object o)  { return map.containsKey(o); }
    public int size()                  { return map.size(); }
    public boolean isEmpty()           { return map.size() == 0; }
    @Override public Iterator<E> iterator() { return map.keys().iterator(); }   // snapshot iterator
    @Override public String toString() { return map.keys().toString(); }

    public static void main(String[] args) {
        CustomHashMap.verbose = false;
        MyHashSet<String> s = new MyHashSet<>();
        System.out.println("add(apple)        " + s.add("apple"));
        System.out.println("add(apple) again  " + s.add("apple") + "   ← duplicate rejected by put() returning old value");
        s.add(null); s.add("Aa"); s.add("BB");   // null element + colliding hash codes
        System.out.println("set               " + s);
        System.out.println("contains(BB)      " + s.contains("BB"));
        System.out.println("remove(null)      " + s.remove(null));

        MyHashSet<Integer> a = new MyHashSet<>();
        Set<Integer> b = new HashSet<>();
        Random r = new Random(3);
        for (int i = 0; i < 50_000; i++) {
            int v = r.nextInt(5_000);
            if (r.nextBoolean()) check(a.add(v) == b.add(v)); else check(a.remove(v) == b.remove(v));
            check(a.contains(v) == b.contains(v) && a.size() == b.size());
        }
        Set<Integer> fromMine = new HashSet<>();
        for (int x : a) fromMine.add(x);
        check(fromMine.equals(b));
        System.out.println("50,000 random ops match java.util.HashSet ✔ (size=" + a.size() + ")");
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
