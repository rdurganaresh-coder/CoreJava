package com.javaprep.collections.demos;

import java.util.*;

/**
 * HashMap — every Map method including Java 8 compute/merge family, views, iteration, sorting.
 * Run: java HashMapDemo.java
 */
public class HashMapDemo {
    static void p(String label, Object value) { System.out.printf("%-40s %s%n", label, value); }

    public static void main(String[] args) {
        System.out.println("===== Basic operations =====");
        Map<String, Integer> m = new HashMap<>();
        p("put(Ravi,30) returns", m.put("Ravi", 30));
        p("put(Ravi,31) returns old", m.put("Ravi", 31));
        m.put("Anu", 25); m.put("Kiran", 28); m.put(null, 0);
        p("map", m);
        p("get(Anu)", m.get("Anu"));
        p("get(missing)", m.get("missing"));
        p("get(null) (null key allowed)", m.get(null));
        p("containsKey(Kiran)", m.containsKey("Kiran"));
        p("containsValue(25) (O(n))", m.containsValue(25));
        p("remove(null)", m.remove(null));
        p("size() / isEmpty()", m.size() + " / " + m.isEmpty());
        Map<String, Integer> other = Map.of("Zed", 40, "Yash", 22);
        m.putAll(other);
        p("putAll(other)", m);

        System.out.println("\n===== Java 8 default methods =====");
        p("getOrDefault(Bob, -1)", m.getOrDefault("Bob", -1));
        p("putIfAbsent(Anu, 99) returns", m.putIfAbsent("Anu", 99) + "  -> Anu=" + m.get("Anu"));
        p("putIfAbsent(Bob, 20) returns", m.putIfAbsent("Bob", 20) + "  -> Bob=" + m.get("Bob"));
        p("replace(Bob, 21) returns", m.replace("Bob", 21));
        p("replace(Bob, 99, 22) (wrong old)", m.replace("Bob", 99, 22));
        p("replace(Bob, 21, 22) (right old)", m.replace("Bob", 21, 22));
        p("remove(Bob, 0) (wrong value)", m.remove("Bob", 0));
        p("remove(Bob, 22)", m.remove("Bob", 22));
        p("computeIfAbsent(Tom, k->k.length())", m.computeIfAbsent("Tom", String::length));
        p("computeIfPresent(Tom, v+100)", m.computeIfPresent("Tom", (k, v) -> v + 100));
        p("computeIfPresent(Tom, ->null) removes", m.computeIfPresent("Tom", (k, v) -> null) + " contains=" + m.containsKey("Tom"));
        p("compute(Anu, v==null?1:v+1)", m.compute("Anu", (k, v) -> v == null ? 1 : v + 1));
        p("merge(Anu, 10, sum)", m.merge("Anu", 10, Integer::sum));
        p("merge(New, 10, sum) (absent)", m.merge("New", 10, Integer::sum));
        m.replaceAll((k, v) -> v * 2);
        p("replaceAll(v*2)", m);

        System.out.println("\n===== Views (keySet, values, entrySet) =====");
        p("keySet()", m.keySet());
        p("values()", m.values());
        p("entrySet()", m.entrySet());
        m.keySet().remove("New");
        p("keySet().remove(New) -> map", m);
        m.values().removeIf(v -> v > 70);
        p("values().removeIf(v>70) -> map", m);
        for (Map.Entry<String, Integer> e : m.entrySet()) if (e.getKey().equals("Anu")) e.setValue(1);
        p("entry.setValue writes through", m);

        System.out.println("\n===== Iteration styles =====");
        m.forEach((k, v) -> System.out.print(k + "=" + v + "  "));
        System.out.println(" <- forEach(BiConsumer)");
        Iterator<Map.Entry<String, Integer>> it = m.entrySet().iterator();
        while (it.hasNext()) if (it.next().getValue() == 1) it.remove();
        p("iterator.remove() value==1", m);

        System.out.println("\n===== Common patterns =====");
        String text = "the quick brown fox jumps over the lazy dog the end";
        Map<String, Integer> freq = new HashMap<>();
        for (String w : text.split(" ")) freq.merge(w, 1, Integer::sum);
        p("word count via merge", freq);

        Map<Integer, List<String>> byLen = new HashMap<>();
        for (String w : text.split(" ")) byLen.computeIfAbsent(w.length(), k -> new ArrayList<>()).add(w);
        p("group by length (computeIfAbsent)", byLen);

        System.out.println("\n===== Sorting a map =====");
        p("by key (TreeMap copy)", new TreeMap<>(freq));
        List<Map.Entry<String, Integer>> entries = new ArrayList<>(freq.entrySet());
        entries.sort(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()));
        p("by value desc, key asc", entries);

        System.out.println("\n===== Collisions: \"Aa\" vs \"BB\" =====");
        p("\"Aa\".hashCode() / \"BB\".hashCode()", "Aa".hashCode() + " / " + "BB".hashCode());
        Map<String, String> col = new HashMap<>();
        col.put("Aa", "first"); col.put("BB", "second");
        p("both stored (chained in 1 bucket)", col);

        System.out.println("\n===== Bad key (no equals/hashCode) =====");
        class Emp { final String id; Emp(String id) { this.id = id; } }
        record EmpR(String id) {}
        Map<Object, String> keys = new HashMap<>();
        keys.put(new Emp("1"), "class");
        keys.put(new EmpR("1"), "record");
        p("get(new Emp(\"1\"))", keys.get(new Emp("1")) + "  <- lost!");
        p("get(new EmpR(\"1\"))", keys.get(new EmpR("1")));

        System.out.println("\n===== Immutable factories =====");
        Map<String, Integer> im = Map.ofEntries(Map.entry("a", 1), Map.entry("b", 2));
        p("Map.ofEntries", im);
        try { im.put("c", 3); } catch (UnsupportedOperationException e) { p("put on Map.of", "UnsupportedOperationException"); }
        p("HashMap.newHashMap(100) (Java 19)", HashMap.newHashMap(100).size());
    }
}
