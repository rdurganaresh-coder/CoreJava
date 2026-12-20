package com.javaprep.collections.custom;

import java.util.*;

/**
 * MyArrayDequeModern — java.util.ArrayDeque as REWRITTEN in Java 9 (compare with MyArrayDeque.java = Java 6–8 design).
 *
 *  Java 6–8                                   │  Java 9+
 *  ───────────────────────────────────────────┼──────────────────────────────────────────────────────
 *  capacity always a power of two             │  any capacity
 *  wrap with  (i ± 1) & (length - 1)          │  wrap with inc(i, len) / dec(i, len) (compare + subtract)
 *  full when head == tail after an add        │  ONE slot always kept empty → full when size == length - 1
 *  grow: double                               │  grow: +2 then double while small (< 64), +50% when large
 *  addAll may grow repeatedly                 │  addAll grows ONCE up front (size + c.size() + 1), then adds
 *
 *  null still forbidden (null marks an empty slot).
 *
 * Run: java MyArrayDequeModern.java
 */
public class MyArrayDequeModern<E> implements Iterable<E> {
    Object[] es;
    int head;        // index of first element
    int tail;        // index where the next addLast goes (always an empty slot)
    static final int MAX_ARRAY_SIZE = Integer.MAX_VALUE - 8;

    public MyArrayDequeModern() { es = new Object[16 + 1]; }
    public MyArrayDequeModern(int numElements) {
        es = new Object[(numElements < 1) ? 1 : (numElements == Integer.MAX_VALUE) ? Integer.MAX_VALUE : numElements + 1];
    }

    // ---------------------------------------------------------------- circular index helpers (Java 9+)
    static int inc(int i, int modulus) { if (++i >= modulus) i = 0; return i; }
    static int dec(int i, int modulus) { if (--i < 0) i = modulus - 1; return i; }
    static int sub(int i, int j, int modulus) { if ((i -= j) < 0) i += modulus; return i; }

    // ---------------------------------------------------------------- growth
    private void grow(int needed) {
        final int oldCapacity = es.length;
        int jump = (oldCapacity < 64) ? (oldCapacity + 2) : (oldCapacity >> 1);   // double-ish when small, +50% when big
        int newCapacity = (jump < needed || (newCapacity = oldCapacity + jump) - MAX_ARRAY_SIZE > 0)
                ? newCapacity(needed, jump) : newCapacity;
        final Object[] newEs = es = Arrays.copyOf(es, newCapacity);
        // if the data wrapped around (tail < head) or the deque was full, move the "head segment" to the new end
        if (tail < head || (tail == head && newEs[head] != null)) {
            int newSpace = newCapacity - oldCapacity;
            System.arraycopy(newEs, head, newEs, head + newSpace, oldCapacity - head);
            for (int i = head, to = (head += newSpace); i < to; i++) newEs[i] = null;
        }
    }
    private int newCapacity(int needed, int jump) {
        final int oldCapacity = es.length, minCapacity;
        if ((minCapacity = oldCapacity + needed) - MAX_ARRAY_SIZE > 0) {
            if (minCapacity < 0) throw new IllegalStateException("Sorry, deque too big");
            return Integer.MAX_VALUE;
        }
        if (needed > jump) return minCapacity;
        return (oldCapacity + jump - MAX_ARRAY_SIZE < 0) ? oldCapacity + jump : MAX_ARRAY_SIZE;
    }

    // ---------------------------------------------------------------- deque ops
    public void addFirst(E e) {
        Objects.requireNonNull(e);
        final Object[] es = this.es;
        es[head = dec(head, es.length)] = e;
        if (head == tail) grow(1);            // we just used the one spare slot → grow
    }
    public void addLast(E e) {
        Objects.requireNonNull(e);
        final Object[] es = this.es;
        es[tail] = e;
        if (head == (tail = inc(tail, es.length))) grow(1);
    }
    @SuppressWarnings("unchecked")
    public E pollFirst() {
        final Object[] es = this.es;
        final int h = head;
        E e = (E) es[h];
        if (e != null) { es[h] = null; head = inc(h, es.length); }
        return e;
    }
    @SuppressWarnings("unchecked")
    public E pollLast() {
        final Object[] es = this.es;
        final int t = dec(tail, es.length);
        E e = (E) es[t];
        if (e != null) { es[tail = t] = null; }
        return e;
    }
    @SuppressWarnings("unchecked") public E peekFirst() { return (E) es[head]; }
    @SuppressWarnings("unchecked") public E peekLast()  { return (E) es[dec(tail, es.length)]; }
    public void push(E e) { addFirst(e); }
    public E pop() { E e = pollFirst(); if (e == null) throw new NoSuchElementException(); return e; }
    public boolean offer(E e) { addLast(e); return true; }
    public E poll() { return pollFirst(); }

    public int size() { return sub(tail, head, es.length); }
    public boolean isEmpty() { return head == tail; }
    int capacity() { return es.length; }

    /** Java 9+: grow ONCE for the whole batch. (The JDK then calls addLast per element; this version goes one step
     *  further and copies with at most two System.arraycopy calls around the wrap point.) */
    public boolean addAll(Collection<? extends E> c) {
        final int s, needed;
        if ((needed = (s = size()) + c.size() + 1 - es.length) > 0) grow(needed);
        Object[] a = c.toArray();
        for (Object o : a) Objects.requireNonNull(o);
        int firstChunk = Math.min(a.length, es.length - tail);
        System.arraycopy(a, 0, es, tail, firstChunk);
        System.arraycopy(a, firstChunk, es, 0, a.length - firstChunk);
        tail = (tail + a.length) % es.length;
        return a.length > 0;
    }

    @Override public Iterator<E> iterator() {
        return new Iterator<>() {
            int cursor = head, remaining = size();
            public boolean hasNext() { return remaining > 0; }
            @SuppressWarnings("unchecked") public E next() {
                if (remaining <= 0) throw new NoSuchElementException();
                E e = (E) es[cursor];
                if (e == null) throw new ConcurrentModificationException();
                cursor = inc(cursor, es.length); remaining--;
                return e;
            }
        };
    }

    String raw() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < es.length; i++) sb.append(es[i] == null ? "_" : es[i]).append(i == head ? "(H)" : "").append(i == tail ? "(T)" : "").append(' ');
        return sb.toString();
    }

    public static void main(String[] args) {
        MyArrayDequeModern<String> d = new MyArrayDequeModern<>(4);        // capacity 5 = 4 + one spare slot
        d.addLast("C"); d.addLast("D"); d.addFirst("B"); d.addFirst("A");
        System.out.println("capacity " + d.capacity() + " (NOT a power of two)  raw: " + d.raw());
        d.addLast("E");                                                     // spare slot used → grow
        System.out.println("after grow capacity " + d.capacity() + "            raw: " + d.raw());

        StringBuilder g = new StringBuilder();
        MyArrayDequeModern<Integer> big = new MyArrayDequeModern<>();
        int last = big.capacity(); g.append(last).append(' ');
        for (int i = 0; i < 2_000; i++) { big.addLast(i); if (big.capacity() != last) g.append(last = big.capacity()).append(' '); }
        System.out.println("capacity growth from default (17): " + g + " ← +2/double below 64, then +50%");

        MyArrayDequeModern<Integer> a = new MyArrayDequeModern<>(3);
        ArrayDeque<Integer> b = new ArrayDeque<>(3);
        Random r = new Random(17);
        for (int op = 0; op < 200_000; op++) {
            int v = r.nextInt(1000);
            switch (r.nextInt(5)) {
                case 0 -> { a.addFirst(v); b.addFirst(v); }
                case 1 -> { a.addLast(v); b.addLast(v); }
                case 2 -> check(Objects.equals(a.pollFirst(), b.pollFirst()));
                case 3 -> check(Objects.equals(a.pollLast(), b.pollLast()));
                case 4 -> { if (r.nextInt(50) == 0) { List<Integer> chunk = List.of(v, v + 1, v + 2); a.addAll(chunk); b.addAll(chunk); } }
            }
            check(a.size() == b.size() && Objects.equals(a.peekFirst(), b.peekFirst()) && Objects.equals(a.peekLast(), b.peekLast()));
        }
        Iterator<Integer> ia = a.iterator(), ib = b.iterator();
        while (ib.hasNext()) check(ia.next().equals(ib.next()));
        System.out.println("200,000 random ops (incl. addAll across the wrap point) match java.util.ArrayDeque ✔ (size=" + a.size() + ", capacity=" + a.capacity() + ")");
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
