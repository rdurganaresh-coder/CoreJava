package com.javaprep.collections.demos;

import java.util.*;

/**
 * ArrayList — every important method demonstrated.
 * Run: java ArrayListDemo.java
 */
public class ArrayListDemo {
    static void p(String label, Object value) { System.out.printf("%-38s %s%n", label, value); }

    public static void main(String[] args) {
        System.out.println("===== Constructors =====");
        List<String> a = new ArrayList<>();                    // capacity 10 on first add
        ArrayList<String> b = new ArrayList<>(100);            // pre-sized
        List<String> c = new ArrayList<>(List.of("x", "y"));   // copy
        p("new ArrayList<>(List.of(x,y))", c);

        System.out.println("\n===== Adding =====");
        a.add("Java");
        a.add("Python");
        a.add("C");
        p("add(e) x3", a);
        a.add(1, "Go");
        p("add(1, \"Go\")", a);
        a.addAll(List.of("Rust", "Kotlin"));
        p("addAll(collection)", a);
        a.addAll(0, List.of("JS"));
        p("addAll(0, collection)", a);
        a.addFirst("Zig");                                     // Java 21
        a.addLast("Swift");
        p("addFirst / addLast (Java 21)", a);

        System.out.println("\n===== Accessing =====");
        p("get(2)", a.get(2));
        p("getFirst() / getLast()", a.getFirst() + " / " + a.getLast());
        p("size()", a.size());
        p("isEmpty()", a.isEmpty());
        p("contains(\"C\")", a.contains("C"));
        p("indexOf(\"Go\")", a.indexOf("Go"));
        a.add("Go");
        p("lastIndexOf(\"Go\")", a.lastIndexOf("Go"));
        p("indexOf(\"Perl\") (absent)", a.indexOf("Perl"));
        p("containsAll(List.of(Java,C))", a.containsAll(List.of("Java", "C")));

        System.out.println("\n===== Updating =====");
        String old = a.set(0, "Zig2");
        p("set(0, Zig2) returned", old + " -> " + a);
        a.replaceAll(String::toUpperCase);
        p("replaceAll(toUpperCase)", a);
        a.sort(null);                                          // natural order
        p("sort(null)", a);
        a.sort(Comparator.comparing(String::length).thenComparing(Comparator.reverseOrder()));
        p("sort(by length, then reverse)", a);

        System.out.println("\n===== Removing =====");
        p("remove(0) returned", a.remove(0));
        p("remove(\"GO\") returned", a.remove("GO"));
        p("after removes", a);
        p("removeFirst()", a.removeFirst());
        p("removeLast()", a.removeLast());
        a.removeIf(s -> s.length() > 5);
        p("removeIf(len > 5)", a);
        List<String> copy = new ArrayList<>(a);
        copy.removeAll(List.of("JAVA", "RUST"));
        p("removeAll([JAVA,RUST])", copy);
        copy = new ArrayList<>(a);
        copy.retainAll(List.of("JAVA", "RUST", "NOPE"));
        p("retainAll([JAVA,RUST,NOPE])", copy);

        System.out.println("\n===== remove(int) vs remove(Object) trap =====");
        List<Integer> nums = new ArrayList<>(List.of(10, 20, 30, 1));
        nums.remove(1);                       // index!
        p("nums.remove(1) -> index 1", nums);
        nums.remove(Integer.valueOf(1));      // value!
        p("nums.remove(Integer.valueOf(1))", nums);

        System.out.println("\n===== subList (a VIEW) =====");
        List<Integer> base = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6));
        List<Integer> view = base.subList(1, 4);
        p("subList(1,4)", view);
        view.set(0, 99);
        p("view.set(0,99) -> base", base);
        view.clear();
        p("view.clear() -> base", base);

        System.out.println("\n===== reversed() view (Java 21) =====");
        List<Integer> r = new ArrayList<>(List.of(1, 2, 3));
        p("reversed()", r.reversed());

        System.out.println("\n===== Capacity =====");
        b.ensureCapacity(500);
        b.add("one");
        b.trimToSize();
        p("ensureCapacity / trimToSize", b + " (capacity is internal)");

        System.out.println("\n===== Iteration (6 ways) =====");
        List<String> it = new ArrayList<>(List.of("a", "bb", "ccc"));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < it.size(); i++) sb.append(it.get(i));
        p("1. index loop", sb);
        sb.setLength(0);
        for (String s : it) sb.append(s);
        p("2. for-each", sb);
        Iterator<String> iter = it.iterator();
        while (iter.hasNext()) if (iter.next().length() == 2) iter.remove();
        p("3. iterator.remove() len==2", it);
        ListIterator<String> li = it.listIterator(it.size());
        sb.setLength(0);
        while (li.hasPrevious()) sb.append(li.previous());
        p("4. listIterator backwards", sb);
        sb.setLength(0);
        it.forEach(sb::append);
        p("5. forEach", sb);
        p("6. stream filter len>1", it.stream().filter(s -> s.length() > 1).toList());

        System.out.println("\n===== Conversion & misc =====");
        String[] arr = it.toArray(String[]::new);
        p("toArray(String[]::new)", Arrays.toString(arr));
        p("toArray()", Arrays.toString(it.toArray()));
        @SuppressWarnings("unchecked")
        ArrayList<String> cl = (ArrayList<String>) new ArrayList<>(it).clone();
        p("clone() (shallow)", cl);
        p("equals(List.of(a, ccc))", it.equals(List.of("a", "ccc")));
        p("hashCode()", it.hashCode());
        it.clear();
        p("clear() -> isEmpty()", it.isEmpty());

        System.out.println("\n===== ConcurrentModificationException demo =====");
        List<Integer> cme = new ArrayList<>(List.of(1, 2, 3, 4));
        try {
            for (Integer n : cme) if (n == 1) cme.remove(n);
        } catch (ConcurrentModificationException e) {
            p("for-each + list.remove()", "-> ConcurrentModificationException");
        }
    }
}
