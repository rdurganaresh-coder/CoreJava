package com.javaprep.collections.custom;

import java.util.*;

/**
 * MyLinkedList — doubly linked list with head/tail pointers (like java.util.LinkedList).
 *   addFirst/addLast/removeFirst/removeLast/peek  O(1)
 *   get/set/add(i)/remove(i)                       O(n) — node(i) walks from the nearer end
 *   reverse()                                      O(n) in place (classic interview question)
 *
 * Run: java MyLinkedList.java
 */
public class MyLinkedList<E> implements Iterable<E> {
    private static final class Node<E> {
        E item; Node<E> prev, next;
        Node(Node<E> prev, E item, Node<E> next) { this.prev = prev; this.item = item; this.next = next; }
    }

    private Node<E> first, last;
    private int size;
    private int modCount;

    // -------- link / unlink primitives (exactly how the JDK does it) --------
    private void linkFirst(E e) {
        Node<E> f = first, n = new Node<>(null, e, f);
        first = n;
        if (f == null) last = n; else f.prev = n;
        size++; modCount++;
    }
    private void linkLast(E e) {
        Node<E> l = last, n = new Node<>(l, e, null);
        last = n;
        if (l == null) first = n; else l.next = n;
        size++; modCount++;
    }
    private void linkBefore(E e, Node<E> succ) {
        Node<E> pred = succ.prev, n = new Node<>(pred, e, succ);
        succ.prev = n;
        if (pred == null) first = n; else pred.next = n;
        size++; modCount++;
    }
    private E unlink(Node<E> x) {
        E item = x.item;
        Node<E> prev = x.prev, next = x.next;
        if (prev == null) first = next; else { prev.next = next; x.prev = null; }
        if (next == null) last = prev;  else { next.prev = prev; x.next = null; }
        x.item = null;                   // help GC
        size--; modCount++;
        return item;
    }

    /** Walks from whichever end is closer: at most size/2 hops. */
    private Node<E> node(int index) {
        Objects.checkIndex(index, size);
        Node<E> x;
        if (index < (size >> 1)) { x = first; for (int i = 0; i < index; i++) x = x.next; }
        else { x = last; for (int i = size - 1; i > index; i--) x = x.prev; }
        return x;
    }

    // -------- public API --------
    public void addFirst(E e) { linkFirst(e); }
    public void addLast(E e)  { linkLast(e); }
    public boolean add(E e)   { linkLast(e); return true; }
    public void add(int index, E e) {
        if (index < 0 || index > size) throw new IndexOutOfBoundsException(index);
        if (index == size) linkLast(e); else linkBefore(e, node(index));
    }
    public E get(int index) { return node(index).item; }
    public E set(int index, E e) { Node<E> x = node(index); E old = x.item; x.item = e; return old; }
    public E remove(int index) { return unlink(node(index)); }
    public boolean remove(Object o) {
        for (Node<E> x = first; x != null; x = x.next) if (Objects.equals(o, x.item)) { unlink(x); return true; }
        return false;
    }
    public E removeFirst() { if (first == null) throw new NoSuchElementException(); return unlink(first); }
    public E removeLast()  { if (last == null) throw new NoSuchElementException(); return unlink(last); }
    public E pollFirst()   { return first == null ? null : unlink(first); }
    public E pollLast()    { return last == null ? null : unlink(last); }
    public E peekFirst()   { return first == null ? null : first.item; }
    public E peekLast()    { return last == null ? null : last.item; }
    public void push(E e)  { addFirst(e); }
    public E pop()         { return removeFirst(); }
    public int indexOf(Object o) {
        int i = 0;
        for (Node<E> x = first; x != null; x = x.next, i++) if (Objects.equals(o, x.item)) return i;
        return -1;
    }
    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    /** Reverse in place by swapping prev/next of every node, then swapping first/last. */
    public void reverse() {
        Node<E> cur = first;
        while (cur != null) {
            Node<E> tmp = cur.next;
            cur.next = cur.prev;
            cur.prev = tmp;
            cur = tmp;
        }
        Node<E> t = first; first = last; last = t;
        modCount++;
    }

    /** Middle element with slow/fast pointers (interview classic). */
    public E middle() {
        Node<E> slow = first, fast = first;
        while (fast != null && fast.next != null) { slow = slow.next; fast = fast.next.next; }
        return slow == null ? null : slow.item;
    }

    @Override public Iterator<E> iterator() {
        return new Iterator<>() {
            Node<E> next = first, lastReturned;
            int expected = modCount;
            public boolean hasNext() { return next != null; }
            public E next() {
                if (modCount != expected) throw new ConcurrentModificationException();
                if (next == null) throw new NoSuchElementException();
                lastReturned = next; next = next.next;
                return lastReturned.item;
            }
            public void remove() {
                if (lastReturned == null) throw new IllegalStateException();
                if (modCount != expected) throw new ConcurrentModificationException();
                unlink(lastReturned); lastReturned = null; expected = modCount;
            }
        };
    }

    public Iterator<E> descendingIterator() {
        return new Iterator<>() {
            Node<E> cur = last;
            public boolean hasNext() { return cur != null; }
            public E next() { if (cur == null) throw new NoSuchElementException(); E e = cur.item; cur = cur.prev; return e; }
        };
    }

    @Override public String toString() {
        StringJoiner sj = new StringJoiner(" <-> ", "[", "]");
        for (E e : this) sj.add(String.valueOf(e));
        return sj.toString();
    }

    public static void main(String[] args) {
        MyLinkedList<Integer> my = new MyLinkedList<>();
        for (int i = 1; i <= 5; i++) my.add(i);
        System.out.println("list:            " + my);
        my.addFirst(0); my.add(3, 99);
        System.out.println("addFirst/add(3): " + my);
        System.out.println("middle():        " + my.middle());
        my.reverse();
        System.out.println("reverse():       " + my);
        StringBuilder sb = new StringBuilder();
        my.descendingIterator().forEachRemaining(x -> sb.append(x).append(' '));
        System.out.println("descending:      " + sb);

        // randomized comparison with java.util.LinkedList
        MyLinkedList<Integer> a = new MyLinkedList<>();
        LinkedList<Integer> b = new LinkedList<>();
        Random r = new Random(1);
        for (int op = 0; op < 20_000; op++) {
            int v = r.nextInt(50);
            switch (r.nextInt(8)) {
                case 0 -> { a.addFirst(v); b.addFirst(v); }
                case 1 -> { a.addLast(v); b.addLast(v); }
                case 2 -> check(Objects.equals(a.pollFirst(), b.pollFirst()));
                case 3 -> check(Objects.equals(a.pollLast(), b.pollLast()));
                case 4 -> { int i = r.nextInt(b.size() + 1); a.add(i, v); b.add(i, v); }
                case 5 -> { if (!b.isEmpty()) { int i = r.nextInt(b.size()); check(a.remove(i).equals(b.remove(i))); } }
                case 6 -> check(a.remove((Object) v) == b.remove((Object) v));
                case 7 -> { if (!b.isEmpty()) { int i = r.nextInt(b.size()); check(a.get(i).equals(b.get(i))); } }
            }
            check(a.size() == b.size());
        }
        Iterator<Integer> ia = a.iterator(), ib = b.iterator();
        while (ib.hasNext()) check(ia.next().equals(ib.next()));
        System.out.println("20,000 random ops match java.util.LinkedList ✔ (size=" + a.size() + ")");
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
