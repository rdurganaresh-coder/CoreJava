package com.javaprep.collections.demos;

import java.util.*;

/**
 * LinkedList — List, Queue, Deque and Stack methods.
 * Run: java LinkedListDemo.java
 */
public class LinkedListDemo {
    static void p(String label, Object value) { System.out.printf("%-34s %s%n", label, value); }

    public static void main(String[] args) {
        LinkedList<String> ll = new LinkedList<>(List.of("B", "C", "D"));
        p("initial", ll);

        System.out.println("\n===== List methods =====");
        ll.add("E");                    p("add(E)", ll);
        ll.add(2, "X");                 p("add(2, X)", ll);
        p("get(2)", ll.get(2));
        p("set(2, Y) returned", ll.set(2, "Y") + " -> " + ll);
        p("indexOf(D)", ll.indexOf("D"));
        p("contains(Y)", ll.contains("Y"));
        p("remove(2) returned", ll.remove(2) + " -> " + ll);
        p("remove(\"E\")", ll.remove("E") + " -> " + ll);

        System.out.println("\n===== Deque: head (first) =====");
        ll.addFirst("A");               p("addFirst(A)", ll);
        ll.offerFirst("0");             p("offerFirst(0)", ll);
        p("getFirst()", ll.getFirst());
        p("peekFirst()", ll.peekFirst());
        p("removeFirst()", ll.removeFirst() + " -> " + ll);
        p("pollFirst()", ll.pollFirst() + " -> " + ll);

        System.out.println("\n===== Deque: tail (last) =====");
        ll.addLast("Z");                p("addLast(Z)", ll);
        ll.offerLast("Z2");             p("offerLast(Z2)", ll);
        p("getLast()", ll.getLast());
        p("peekLast()", ll.peekLast());
        p("removeLast()", ll.removeLast() + " -> " + ll);
        p("pollLast()", ll.pollLast() + " -> " + ll);

        System.out.println("\n===== Queue (FIFO) =====");
        Queue<Integer> q = new LinkedList<>();
        q.offer(1); q.offer(2); q.add(3);
        p("offer 1,2 add 3", q);
        p("peek()", q.peek());
        p("element()", q.element());
        p("poll()", q.poll() + " -> " + q);
        p("remove()", q.remove() + " -> " + q);

        System.out.println("\n===== Stack (LIFO) =====");
        LinkedList<Integer> st = new LinkedList<>();
        st.push(1); st.push(2); st.push(3);
        p("push 1,2,3", st);
        p("peek()", st.peek());
        p("pop()", st.pop() + " -> " + st);

        System.out.println("\n===== Empty-list behaviour =====");
        LinkedList<String> empty = new LinkedList<>();
        p("poll() on empty", empty.poll());
        p("peekLast() on empty", empty.peekLast());
        try { empty.removeFirst(); } catch (NoSuchElementException e) { p("removeFirst() on empty", "NoSuchElementException"); }

        System.out.println("\n===== Occurrence removal & iterators =====");
        LinkedList<String> occ = new LinkedList<>(List.of("a", "b", "a", "c", "a"));
        occ.removeFirstOccurrence("a"); p("removeFirstOccurrence(a)", occ);
        occ.removeLastOccurrence("a");  p("removeLastOccurrence(a)", occ);
        StringBuilder sb = new StringBuilder();
        occ.descendingIterator().forEachRemaining(sb::append);
        p("descendingIterator()", sb);
        p("reversed() (Java 21)", occ.reversed());

        System.out.println("\n===== O(1) insert via ListIterator =====");
        ListIterator<String> it = occ.listIterator();
        while (it.hasNext()) if (it.next().equals("b")) it.add("b+");
        p("insert after b", occ);

        System.out.println("\n===== Timing: get(i) loop vs iterator (n=20_000) =====");
        LinkedList<Integer> big = new LinkedList<>();
        for (int i = 0; i < 20_000; i++) big.add(i);
        long t = System.nanoTime(); long s = 0;
        for (int i = 0; i < big.size(); i++) s += big.get(i);
        long idx = System.nanoTime() - t;
        t = System.nanoTime(); s = 0;
        for (int v : big) s += v;
        long itr = System.nanoTime() - t;
        p("index loop (O(n^2))", idx / 1_000_000 + " ms");
        p("for-each   (O(n))", itr / 1_000_000 + " ms");
    }
}
