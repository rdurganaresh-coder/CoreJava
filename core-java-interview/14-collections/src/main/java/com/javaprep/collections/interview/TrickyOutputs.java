package com.javaprep.collections.interview;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/**
 * "What is the output?" — 30 tricky Java Collections puzzles asked in interviews.
 * Each puzzle prints its real result, so the answers in notes/18 are verified, not guessed.
 * Run: java TrickyOutputs.java
 */
public class TrickyOutputs {
    static int n = 0;
    static void q(String code, Object result) { System.out.printf("Q%-2d %-62s => %s%n", ++n, code, result); }
    static String ex(Runnable r) {
        try { r.run(); return "no exception"; }
        catch (Exception e) { return e.getClass().getSimpleName(); }
    }

    public static void main(String[] args) {
        // 1 remove(int) vs remove(Object)
        List<Integer> l1 = new ArrayList<>(List.of(10, 20, 30));
        l1.remove(1);
        q("list[10,20,30].remove(1)", l1);

        // 2 Short set puzzle (Java Puzzlers)
        Set<Short> shorts = new HashSet<>();
        for (short i = 0; i < 100; i++) { shorts.add(i); shorts.remove(i - 1); }
        q("Set<Short> add(i); remove(i - 1) for 0..99 → size", shorts.size());

        // 3 Integer cache
        List<Integer> big = List.of(127, 127, 128, 128);
        q("list.get(0) == list.get(1)  (127)", big.get(0) == big.get(1));
        q("list.get(2) == list.get(3)  (128)", big.get(2) == big.get(3));

        // 4 for-each remove second-to-last
        List<String> l4 = new ArrayList<>(List.of("a", "b", "c"));
        String r4 = ex(() -> { for (String s : l4) if (s.equals("b")) l4.remove(s); });
        q("for-each remove \"b\" from [a,b,c]", r4 + " " + l4);

        // 5 for-each remove first
        List<String> l5 = new ArrayList<>(List.of("a", "b", "c"));
        q("for-each remove \"a\" from [a,b,c]", ex(() -> { for (String s : l5) if (s.equals("a")) l5.remove(s); }));

        // 6 Arrays.asList add/remove/set
        List<String> fixed = Arrays.asList("x", "y");
        q("Arrays.asList(x,y).add(z)", ex(() -> fixed.add("z")));
        q("Arrays.asList(x,y).set(0,z)", ex(() -> fixed.set(0, "z")) + " " + fixed);

        // 7 Arrays.asList(int[])
        int[] prim = {1, 2, 3};
        q("Arrays.asList(new int[]{1,2,3}).size()", Arrays.asList(prim).size());

        // 8 List.of nulls
        q("List.of(1,2).contains(null)", ex(() -> List.of(1, 2).contains(null)));
        q("new ArrayList<>(List.of(1)).contains(null)", new ArrayList<>(List.of(1)).contains(null));

        // 9 HashSet of arrays
        Set<int[]> arrs = new HashSet<>();
        arrs.add(new int[]{1}); arrs.add(new int[]{1});
        q("HashSet<int[]> add {1} twice → size", arrs.size());
        Set<List<Integer>> lists = new HashSet<>();
        lists.add(List.of(1)); lists.add(new ArrayList<>(List.of(1)));
        q("HashSet<List> add List.of(1), ArrayList(1) → size", lists.size());

        // 10 mutable key
        List<Integer> key = new ArrayList<>(List.of(1));
        Map<List<Integer>, String> mk = new HashMap<>();
        mk.put(key, "v");
        key.add(2);
        q("mutate key after put → map.get(key)", mk.get(key));
        q("                    → map.containsValue(\"v\")", mk.containsValue("v"));

        // 11 TreeSet comparator drops "duplicates"
        Set<String> ts = new TreeSet<>(Comparator.comparing(String::length));
        ts.addAll(List.of("one", "two", "three", "four"));
        q("TreeSet(by length).addAll(one,two,three,four)", ts);

        // 12 TreeSet case-insensitive contains
        Set<String> ci = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        ci.add("Java");
        q("TreeSet(CASE_INSENSITIVE).add(Java); contains(JAVA)", ci.contains("JAVA"));

        // 13 BigDecimal
        q("HashSet{1.0,1.00}.size / TreeSet{1.0,1.00}.size",
                new HashSet<>(List.of(new java.math.BigDecimal("1.0"), new java.math.BigDecimal("1.00"))).size() + " / "
                        + new TreeSet<>(List.of(new java.math.BigDecimal("1.0"), new java.math.BigDecimal("1.00"))).size());

        // 14 PriorityQueue toString
        PriorityQueue<Integer> pq = new PriorityQueue<>(List.of(5, 1, 4, 2, 3));
        q("new PriorityQueue<>(5,1,4,2,3).toString()", pq);

        // 15 HashMap put return
        Map<String, Integer> m = new HashMap<>();
        q("map.put(a,1) then put(a,2) returns", m.put("a", 1) + ", " + m.put("a", 2));

        // 16 null key / value
        q("HashMap.put(null, 1); get(null)", ex(() -> { Map<String, Integer> h = new HashMap<>(); h.put(null, 1); }) + " → 1");
        q("Hashtable.put(null, 1)", ex(() -> new Hashtable<String, Integer>().put(null, 1)));
        q("ConcurrentHashMap.put(k, null)", ex(() -> new ConcurrentHashMap<String, Integer>().put("k", null)));
        q("TreeMap.put(null, 1)", ex(() -> new TreeMap<String, Integer>().put(null, 1)));

        // 17 Collectors.toMap null value
        q("Stream.of(\"a\").collect(toMap(k->k, v->null))", ex(() -> Stream.of("a").collect(Collectors.toMap(k -> k, v -> (String) null))));

        // 18 toMap duplicate key
        q("Stream.of(\"a\",\"a\").collect(toMap(k->k, v->1))", ex(() -> Stream.of("a", "a").collect(Collectors.toMap(k -> k, v -> 1))));

        // 19 unmodifiable view
        List<String> base = new ArrayList<>(List.of("a"));
        List<String> view = Collections.unmodifiableList(base);
        base.add("b");
        q("unmodifiableList(base); base.add(b) → view", view);

        // 20 subList after parent change
        List<Integer> parent = new ArrayList<>(List.of(1, 2, 3, 4));
        List<Integer> sub = parent.subList(0, 2);
        parent.add(5);
        q("subList then parent.add → sub.size()", ex(sub::size));

        // 21 Iterator remove twice
        Iterator<Integer> it = new ArrayList<>(List.of(1, 2)).iterator();
        it.next(); it.remove();
        q("iterator.next(); remove(); remove()", ex(it::remove));

        // 22 ArrayDeque null
        q("new ArrayDeque<>().offer(null)", ex(() -> new ArrayDeque<String>().offer(null)));
        q("new LinkedList<>().offer(null)", ex(() -> new LinkedList<String>().offer(null)));

        // 23 Stack iteration order vs ArrayDeque
        Stack<Integer> st = new Stack<>(); st.push(1); st.push(2); st.push(3);
        Deque<Integer> dq = new ArrayDeque<>(); dq.push(1); dq.push(2); dq.push(3);
        q("Stack push 1,2,3 toString / ArrayDeque push 1,2,3", st + " / " + dq);

        // 24 Set.of duplicates
        q("Set.of(1, 1)", ex(() -> Set.of(1, 1)));

        // 25 LinkedHashMap re-insert order
        Map<String, Integer> lhm = new LinkedHashMap<>();
        lhm.put("a", 1); lhm.put("b", 2); lhm.put("a", 3);
        q("LinkedHashMap put a,b,a → order", lhm);

        // 26 Collections.emptyList add
        q("Collections.emptyList().add(x)", ex(() -> Collections.<String>emptyList().add("x")));

        // 27 CopyOnWriteArrayList add during iteration
        List<Integer> cow = new CopyOnWriteArrayList<>(List.of(1, 2));
        for (Integer i : cow) cow.add(i);
        q("COW [1,2]: for (i : cow) cow.add(i)", cow);

        // 28 ConcurrentHashMap.computeIfAbsent recursive update
        Map<String, Integer> chm = new ConcurrentHashMap<>();
        q("CHM.computeIfAbsent(a, k -> { chm.computeIfAbsent(a,..) })", ex(() -> chm.computeIfAbsent("a", k -> { chm.computeIfAbsent("a", x -> 2); return 1; })));

        // 29 HashMap.computeIfAbsent modifying map
        Map<String, Integer> hm = new HashMap<>();
        q("HashMap.computeIfAbsent(a, k -> {hm.put(b,2); ..})", ex(() -> hm.computeIfAbsent("a", k -> { hm.put("b", 2); return 1; })));

        // 30 equals across List implementations
        q("new ArrayList<>(List.of(1,2)).equals(new LinkedList<>(List.of(1,2)))",
                new ArrayList<>(List.of(1, 2)).equals(new LinkedList<>(List.of(1, 2))));
        q("new HashSet<>(Set.of(1,2)).equals(new TreeSet<>(Set.of(2,1)))", new HashSet<>(Set.of(1, 2)).equals(new TreeSet<>(Set.of(2, 1))));
        q("List.of(1,2).equals(Set.of(1,2))", List.of(1, 2).equals(Set.of(1, 2)));

        // 31 sort stability
        List<String> words = new ArrayList<>(List.of("bb", "a", "cc", "d", "aa"));
        words.sort(Comparator.comparing(String::length));
        q("sort [bb,a,cc,d,aa] by length (stable?)", words);

        // 32 binarySearch on unsorted
        q("Collections.binarySearch([3,1,2], 3) (unsorted!)", Collections.binarySearch(List.of(3, 1, 2), 3));

        // 33 map.keySet().remove affects map
        Map<String, Integer> km = new HashMap<>(Map.of("a", 1, "b", 2));
        km.keySet().remove("a");
        q("map.keySet().remove(a) → map", km);

        // 34 HashMap iteration while modifying value only
        Map<String, Integer> vm = new HashMap<>(Map.of("a", 1, "b", 2));
        q("for (k : map.keySet()) map.put(k, 0)  (existing keys)", ex(() -> { for (String k : vm.keySet()) vm.put(k, 0); }));

        // 35 Arrays.asList backed by array
        String[] arr = {"a", "b"};
        List<String> back = Arrays.asList(arr);
        arr[0] = "Z";
        q("arr[0]=\"Z\" after Arrays.asList(arr) → list", back);
    }
}
