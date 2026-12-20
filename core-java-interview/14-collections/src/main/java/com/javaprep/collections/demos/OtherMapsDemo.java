package com.javaprep.collections.demos;

import java.util.*;

/**
 * LinkedHashMap (insertion/access order, LRU), TreeMap (NavigableMap API), Hashtable,
 * EnumMap, WeakHashMap, IdentityHashMap, Properties.
 * Run: java OtherMapsDemo.java
 */
public class OtherMapsDemo {
    static void p(String label, Object value) { System.out.printf("%-38s %s%n", label, value); }

    enum Day { MON, TUE, WED, THU, FRI }

    public static void main(String[] args) throws Exception {
        System.out.println("===== HashMap vs LinkedHashMap vs TreeMap order =====");
        String[] keys = {"banana", "apple", "cherry", "date"};
        Map<String, Integer> hm = new HashMap<>(), lhm = new LinkedHashMap<>(), tm = new TreeMap<>();
        for (int i = 0; i < keys.length; i++) { hm.put(keys[i], i); lhm.put(keys[i], i); tm.put(keys[i], i); }
        p("HashMap (no order)", hm);
        p("LinkedHashMap (insertion)", lhm);
        p("TreeMap (sorted)", tm);

        System.out.println("\n===== LinkedHashMap access order =====");
        LinkedHashMap<String, Integer> access = new LinkedHashMap<>(16, 0.75f, true);
        access.put("A", 1); access.put("B", 2); access.put("C", 3);
        access.get("A");
        p("after get(A)", access + "  (A moved to end)");

        System.out.println("\n===== LRU cache via removeEldestEntry =====");
        Map<Integer, String> lru = new LinkedHashMap<>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<Integer, String> e) { return size() > 3; }
        };
        lru.put(1, "one"); lru.put(2, "two"); lru.put(3, "three");
        lru.get(1);
        lru.put(4, "four");
        p("cap 3: put1,2,3 get1 put4", lru + "  (2 evicted)");

        System.out.println("\n===== SequencedMap (Java 21) on LinkedHashMap =====");
        LinkedHashMap<String, Integer> seq = new LinkedHashMap<>(Map.of("m", 2));
        seq.putFirst("f", 1); seq.putLast("l", 3);
        p("putFirst / putLast", seq);
        p("firstEntry / lastEntry", seq.firstEntry() + " / " + seq.lastEntry());
        p("pollFirstEntry", seq.pollFirstEntry() + " -> " + seq);
        p("reversed()", seq.reversed());

        System.out.println("\n===== TreeMap NavigableMap API =====");
        TreeMap<Integer, String> grade = new TreeMap<>(Map.of(90, "A", 80, "B", 70, "C", 60, "D", 0, "F"));
        p("map", grade);
        p("firstKey / lastKey", grade.firstKey() + " / " + grade.lastKey());
        p("floorEntry(85) -> grade", grade.floorEntry(85));
        p("floorKey(59)", grade.floorKey(59));
        p("ceilingKey(75)", grade.ceilingKey(75));
        p("lowerKey(80) / higherKey(80)", grade.lowerKey(80) + " / " + grade.higherKey(80));
        p("headMap(70)", grade.headMap(70));
        p("headMap(70, true)", grade.headMap(70, true));
        p("tailMap(80)", grade.tailMap(80));
        p("subMap(60, 90)", grade.subMap(60, 90));
        p("descendingMap()", grade.descendingMap());
        p("descendingKeySet()", grade.descendingKeySet());
        p("navigableKeySet()", grade.navigableKeySet());
        p("pollFirstEntry()", grade.pollFirstEntry());
        p("pollLastEntry()", grade.pollLastEntry() + " -> " + grade);

        TreeMap<String, Integer> rev = new TreeMap<>(Comparator.reverseOrder());
        rev.putAll(Map.of("a", 1, "b", 2, "c", 3));
        p("TreeMap(reverseOrder)", rev);
        try { new TreeMap<String, Integer>().put(null, 1); } catch (NullPointerException e) { p("TreeMap put(null key)", "NullPointerException"); }

        System.out.println("\n===== Hashtable (legacy, synchronized) =====");
        Hashtable<String, Integer> ht = new Hashtable<>();
        ht.put("x", 1); ht.put("y", 2);
        p("contains(1) (value!)", ht.contains(1));
        Enumeration<String> ek = ht.keys();
        StringBuilder sb = new StringBuilder();
        while (ek.hasMoreElements()) sb.append(ek.nextElement()).append(' ');
        p("keys() Enumeration", sb);
        try { ht.put(null, 1); } catch (NullPointerException e) { p("put(null, 1)", "NullPointerException"); }
        try { ht.put("z", null); } catch (NullPointerException e) { p("put(z, null)", "NullPointerException"); }

        System.out.println("\n===== Properties =====");
        Properties props = new Properties();
        props.load(new java.io.StringReader("db.url=jdbc:mysql://localhost\ndb.user=root"));
        p("getProperty(db.user)", props.getProperty("db.user"));
        p("getProperty(db.pass, default)", props.getProperty("db.pass", "<none>"));

        System.out.println("\n===== EnumMap =====");
        EnumMap<Day, String> plan = new EnumMap<>(Day.class);
        plan.put(Day.FRI, "Movie"); plan.put(Day.MON, "Gym"); plan.put(Day.WED, "Swim");
        p("enum declaration order", plan);

        System.out.println("\n===== IdentityHashMap =====");
        String k1 = new String("key"), k2 = new String("key");
        Map<String, Integer> idm = new IdentityHashMap<>();
        idm.put(k1, 1); idm.put(k2, 2);
        Map<String, Integer> norm = new HashMap<>();
        norm.put(k1, 1); norm.put(k2, 2);
        p("IdentityHashMap size (== keys)", idm.size());
        p("HashMap size (equals keys)", norm.size());

        System.out.println("\n===== WeakHashMap =====");
        WeakHashMap<Object, String> weak = new WeakHashMap<>();
        Object strong = new Object();
        weak.put(strong, "kept");
        weak.put(new Object(), "temp");     // no strong reference
        for (int i = 0; i < 5 && weak.size() > 1; i++) { System.gc(); Thread.sleep(50); }
        p("after GC (likely 1)", weak.size() + "  " + weak.values());
    }
}
