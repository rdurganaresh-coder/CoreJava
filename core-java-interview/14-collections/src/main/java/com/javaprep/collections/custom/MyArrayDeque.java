package com.javaprep.collections.custom;

import java.util.*;

/**
 * MyArrayDeque — circular buffer with power-of-two capacity (the classic ArrayDeque design).
 *
 *   head  = index of first element
 *   tail  = index where the NEXT addLast goes
 *   empty : head == tail
 *   wrap  : (i + 1) & (cap - 1)   /   (i - 1) & (cap - 1)
 *   grow  : when head == tail after an add → double and copy so elements are contiguous again
 *
 * No nulls allowed (null is how empty slots are recognised and what poll returns when empty).
 *
 * Run: java MyArrayDeque.java
 */
public class MyArrayDeque<E> implements Iterable<E> {
    private Object[] elements = new Object[8];
    private int head, tail;

    private int mask() { return elements.length - 1; }

    public void addFirst(E e) {
        Objects.requireNonNull(e);
        head = (head - 1) & mask();
        elements[head] = e;
        if (head == tail) doubleCapacity();
    }
    public void addLast(E e) {
        Objects.requireNonNull(e);
        elements[tail] = e;
        tail = (tail + 1) & mask();
        if (tail == head) doubleCapacity();
    }

    @SuppressWarnings("unchecked")
    public E pollFirst() {
        E e = (E) elements[head];
        if (e == null) return null;            // empty
        elements[head] = null;
        head = (head + 1) & mask();
        return e;
    }
    @SuppressWarnings("unchecked")
    public E pollLast() {
        int t = (tail - 1) & mask();
        E e = (E) elements[t];
        if (e == null) return null;
        elements[t] = null;
        tail = t;
        return e;
    }
    @SuppressWarnings("unchecked") public E peekFirst() { return (E) elements[head]; }
    @SuppressWarnings("unchecked") public E peekLast()  { return (E) elements[(tail - 1) & mask()]; }

    // stack & queue aliases
    public void push(E e) { addFirst(e); }
    public E pop() { E e = pollFirst(); if (e == null) throw new NoSuchElementException(); return e; }
    public boolean offer(E e) { addLast(e); return true; }
    public E poll() { return pollFirst(); }

    public int size() { return (tail - head) & mask(); }
    public boolean isEmpty() { return head == tail; }

    /** Copy [head..end] then [0..tail) into a new array twice as big; reset head=0. */
    private void doubleCapacity() {
        int n = elements.length, r = n - head;
        Object[] a = new Object[n << 1];
        System.arraycopy(elements, head, a, 0, r);
        System.arraycopy(elements, 0, a, r, head);
        elements = a;
        head = 0;
        tail = n;
    }

    int capacity() { return elements.length; }

    @Override public Iterator<E> iterator() {
        return new Iterator<>() {
            int i = head;
            public boolean hasNext() { return i != tail; }
            @SuppressWarnings("unchecked")
            public E next() { if (i == tail) throw new NoSuchElementException(); E e = (E) elements[i]; i = (i + 1) & mask(); return e; }
        };
    }

    /** Shows the raw buffer so you can SEE the wrap-around. */
    String rawLayout() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < elements.length; i++) {
            sb.append(elements[i] == null ? "_" : elements[i]);
            if (i == head) sb.append("(H)");
            if (i == tail) sb.append("(T)");
            sb.append(' ');
        }
        return sb.toString();
    }

    @Override public String toString() {
        StringJoiner sj = new StringJoiner(", ", "[", "]");
        for (E e : this) sj.add(e.toString());
        return sj.toString();
    }

    public static void main(String[] args) {
        MyArrayDeque<String> d = new MyArrayDeque<>();
        d.addLast("C"); d.addLast("D"); d.addFirst("B"); d.addFirst("A");
        System.out.println("logical: " + d + "   raw: " + d.rawLayout());
        for (String s : new String[]{"E", "F", "G"}) d.addLast(s);
        System.out.println("logical: " + d + "   raw: " + d.rawLayout());
        d.addLast("H");                       // fills buffer → doubles
        System.out.println("after grow cap=" + d.capacity() + "  raw: " + d.rawLayout());

        MyArrayDeque<Integer> a = new MyArrayDeque<>();
        ArrayDeque<Integer> b = new ArrayDeque<>();
        Random r = new Random(5);
        for (int i = 0; i < 100_000; i++) {
            int v = r.nextInt(1000);
            switch (r.nextInt(4)) {
                case 0 -> { a.addFirst(v); b.addFirst(v); }
                case 1 -> { a.addLast(v); b.addLast(v); }
                case 2 -> check(Objects.equals(a.pollFirst(), b.pollFirst()));
                case 3 -> check(Objects.equals(a.pollLast(), b.pollLast()));
            }
            check(a.size() == b.size() && Objects.equals(a.peekFirst(), b.peekFirst()) && Objects.equals(a.peekLast(), b.peekLast()));
        }
        System.out.println("100,000 random ops match java.util.ArrayDeque ✔ (size=" + a.size() + ", cap=" + a.capacity() + ")");
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
