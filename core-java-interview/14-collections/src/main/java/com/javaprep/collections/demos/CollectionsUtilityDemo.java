package com.javaprep.collections.demos;

import java.util.*;

/**
 * java.util.Collections and java.util.Arrays static methods.
 * Run: java CollectionsUtilityDemo.java
 */
public class CollectionsUtilityDemo {
    static void p(String label, Object value) { System.out.printf("%-40s %s%n", label, value); }

    public static void main(String[] args) {
        System.out.println("===== Collections: sorting & ordering =====");
        List<Integer> n = new ArrayList<>(List.of(5, 3, 9, 1, 3, 7));
        Collections.sort(n);                          p("sort", n);
        Collections.sort(n, Collections.reverseOrder()); p("sort(reverseOrder())", n);
        Collections.reverse(n);                       p("reverse", n);
        Collections.swap(n, 0, n.size() - 1);         p("swap(0, last)", n);
        Collections.sort(n);
        Collections.rotate(n, 2);                     p("sort then rotate(2)", n);
        Collections.rotate(n, -2);                    p("rotate(-2)", n);
        Collections.shuffle(n, new Random(42));       p("shuffle(Random(42))", n);

        System.out.println("\n===== Collections: searching =====");
        Collections.sort(n);
        p("sorted list", n);
        p("binarySearch(7)", Collections.binarySearch(n, 7));
        p("binarySearch(4) -> -(ins)-1", Collections.binarySearch(n, 4));
        p("min / max", Collections.min(n) + " / " + Collections.max(n));
        p("max(by comparator: closest to 6)", Collections.max(n, Comparator.comparingInt(x -> -Math.abs(x - 6))));
        p("frequency(3)", Collections.frequency(n, 3));
        p("disjoint(n, [2,4])", Collections.disjoint(n, List.of(2, 4)));
        p("indexOfSubList([3,5])", Collections.indexOfSubList(n, List.of(3, 5)));
        p("lastIndexOfSubList([3])", Collections.lastIndexOfSubList(n, List.of(3)));

        System.out.println("\n===== Collections: modifying =====");
        List<String> s = new ArrayList<>();
        Collections.addAll(s, "a", "b", "a", "c");    p("addAll(list, a,b,a,c)", s);
        Collections.replaceAll(s, "a", "z");          p("replaceAll(a -> z)", s);
        List<String> dest = new ArrayList<>(Collections.nCopies(5, "-"));
        Collections.copy(dest, s);                    p("copy(dest(5), src)", dest);
        Collections.fill(dest, "x");                  p("fill(x)", dest);
        p("nCopies(3, \"hi\")", Collections.nCopies(3, "hi"));

        System.out.println("\n===== Collections: wrappers =====");
        List<String> base = new ArrayList<>(List.of("a"));
        List<String> ro = Collections.unmodifiableList(base);
        try { ro.add("b"); } catch (UnsupportedOperationException e) { p("unmodifiableList.add", "UnsupportedOperationException"); }
        base.add("b");
        p("base changed -> view shows", ro);
        List<Integer> sync = Collections.synchronizedList(new ArrayList<>(List.of(1, 2, 3)));
        int sum = 0;
        synchronized (sync) { for (int v : sync) sum += v; }
        p("synchronizedList iterate in sync block", sum);
        @SuppressWarnings({"rawtypes", "unchecked"})
        List raw = Collections.checkedList(new ArrayList<String>(), String.class);
        try { raw.add(42); } catch (ClassCastException e) { p("checkedList add(Integer)", "ClassCastException"); }

        System.out.println("\n===== Collections: empty / singleton =====");
        p("emptyList / emptyMap", Collections.emptyList() + " / " + Collections.emptyMap());
        p("singletonList(x)", Collections.singletonList("x"));
        p("singleton(1)", Collections.singleton(1));
        p("singletonMap(k,v)", Collections.singletonMap("k", "v"));

        System.out.println("\n===== Collections: misc =====");
        Enumeration<String> en = Collections.enumeration(List.of("p", "q"));
        p("list(enumeration)", Collections.list(en));
        Queue<Integer> lifo = Collections.asLifoQueue(new ArrayDeque<>());
        lifo.add(1); lifo.add(2);
        p("asLifoQueue poll()", lifo.poll());
        Set<String> fromMap = Collections.newSetFromMap(new LinkedHashMap<>());
        fromMap.add("x"); fromMap.add("x");
        p("newSetFromMap(LinkedHashMap)", fromMap);

        System.out.println("\n===== Arrays =====");
        int[] a = {5, 2, 8, 1, 9};
        Arrays.sort(a);                               p("sort(int[])", Arrays.toString(a));
        p("binarySearch(a, 8)", Arrays.binarySearch(a, 8));
        int[] b = Arrays.copyOf(a, 7);                p("copyOf(a, 7)", Arrays.toString(b));
        p("copyOfRange(a, 1, 3)", Arrays.toString(Arrays.copyOfRange(a, 1, 3)));
        Arrays.fill(b, 5, 7, -1);                     p("fill(b, 5, 7, -1)", Arrays.toString(b));
        int[] sq = new int[5];
        Arrays.setAll(sq, i -> i * i);                p("setAll(i -> i*i)", Arrays.toString(sq));
        int[] pre = {1, 2, 3, 4};
        Arrays.parallelPrefix(pre, Integer::sum);     p("parallelPrefix(sum)", Arrays.toString(pre));
        p("equals(a, a.clone())", Arrays.equals(a, a.clone()));
        p("compare([1,2],[1,3])", Arrays.compare(new int[]{1, 2}, new int[]{1, 3}));
        p("mismatch([1,2,3],[1,9,3])", Arrays.mismatch(new int[]{1, 2, 3}, new int[]{1, 9, 3}));
        p("hashCode(a)", Arrays.hashCode(a));
        int[][] grid = {{1, 2}, {3, 4}};
        p("deepToString(2D)", Arrays.deepToString(grid));
        p("deepEquals", Arrays.deepEquals(grid, new int[][]{{1, 2}, {3, 4}}));
        p("stream(a).sum()", Arrays.stream(a).sum());
        Integer[] boxed = {3, 1, 2};
        Arrays.sort(boxed, Collections.reverseOrder()); p("sort(Integer[], reverseOrder)", Arrays.toString(boxed));
        String[] words = {"pear", "fig", "banana"};
        Arrays.sort(words, Comparator.comparing(String::length)); p("sort(String[], by length)", Arrays.toString(words));
        int[] big = new Random(1).ints(10, 0, 100).toArray();
        Arrays.parallelSort(big);                     p("parallelSort", Arrays.toString(big));

        System.out.println("\n===== Arrays.asList gotchas =====");
        String[] arr = {"x", "y", "z"};
        List<String> view = Arrays.asList(arr);
        view.set(0, "CHANGED");
        p("asList.set writes to array", Arrays.toString(arr));
        try { view.add("w"); } catch (UnsupportedOperationException e) { p("asList.add", "UnsupportedOperationException"); }
        int[] prim = {1, 2, 3};
        p("Arrays.asList(int[]).size()", Arrays.asList(prim).size() + "  <- List<int[]>!");
        p("Arrays.stream(int[]).boxed().toList()", Arrays.stream(prim).boxed().toList());
    }
}
