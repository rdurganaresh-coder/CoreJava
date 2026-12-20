package com.javaprep.collections.custom;

import java.util.*;

/**
 * MyPriorityQueue — binary heap stored in an array (complete binary tree).
 *
 *   parent(i) = (i - 1) >>> 1     left(i) = 2i + 1     right(i) = 2i + 2
 *   offer : put at end, siftUp     O(log n)
 *   poll  : take root, move last to root, siftDown   O(log n)
 *   heapify (build from collection): siftDown from n/2-1 down to 0   O(n)  ← not O(n log n)!
 *   remove(Object): O(n) find + O(log n) fix (may need siftUp OR siftDown)
 *
 * Run: java MyPriorityQueue.java
 */
public class MyPriorityQueue<E> {
    private Object[] queue;
    private int size;
    private final Comparator<? super E> cmp;

    public MyPriorityQueue() { this(null); }
    @SuppressWarnings("unchecked")
    public MyPriorityQueue(Comparator<? super E> c) {
        queue = new Object[11];
        cmp = c != null ? c : (a, b) -> ((Comparable<? super E>) a).compareTo(b);
    }
    public MyPriorityQueue(Collection<? extends E> c, Comparator<? super E> comparator) {
        this(comparator);
        queue = c.toArray(new Object[Math.max(11, c.size())]);
        size = c.size();
        heapify();
    }

    @SuppressWarnings("unchecked") private E at(int i) { return (E) queue[i]; }

    public boolean offer(E e) {
        Objects.requireNonNull(e);
        if (size == queue.length) queue = Arrays.copyOf(queue, size < 64 ? size * 2 + 2 : size + (size >> 1));
        siftUp(size++, e);
        return true;
    }

    public E peek() { return size == 0 ? null : at(0); }

    public E poll() {
        if (size == 0) return null;
        E result = at(0);
        E last = at(--size);
        queue[size] = null;
        if (size > 0) siftDown(0, last);
        return result;
    }

    public boolean remove(Object o) {
        for (int i = 0; i < size; i++) {
            if (o.equals(queue[i])) { removeAt(i); return true; }
        }
        return false;
    }

    private void removeAt(int i) {
        int s = --size;
        if (s == i) { queue[i] = null; return; }
        E moved = at(s);
        queue[s] = null;
        siftDown(i, moved);
        if (queue[i] == moved) siftUp(i, moved);   // moved element may be smaller than i's parent
    }

    /** Bubble x up from index k while it's smaller than its parent. */
    private void siftUp(int k, E x) {
        while (k > 0) {
            int parent = (k - 1) >>> 1;
            E p = at(parent);
            if (cmp.compare(x, p) >= 0) break;
            queue[k] = p;                 // move parent down (hole moves up)
            k = parent;
        }
        queue[k] = x;
    }

    /** Push x down from index k, always swapping with the SMALLER child. */
    private void siftDown(int k, E x) {
        int half = size >>> 1;            // nodes at index >= half are leaves
        while (k < half) {
            int child = 2 * k + 1;
            int right = child + 1;
            if (right < size && cmp.compare(at(right), at(child)) < 0) child = right;
            if (cmp.compare(x, at(child)) <= 0) break;
            queue[k] = queue[child];
            k = child;
        }
        queue[k] = x;
    }

    private void heapify() { for (int i = (size >>> 1) - 1; i >= 0; i--) siftDown(i, at(i)); }

    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    /** Draw the heap level by level. */
    String tree() {
        StringBuilder sb = new StringBuilder();
        for (int level = 0, start = 0; start < size; level++, start = 2 * start + 1) {
            int end = Math.min(size, 2 * start + 1);
            sb.append("   level ").append(level).append(": ");
            for (int i = start; i < end; i++) sb.append(queue[i]).append(' ');
            sb.append('\n');
        }
        return sb.toString();
    }

    @Override public String toString() { return Arrays.toString(Arrays.copyOf(queue, size)); }

    public static void main(String[] args) {
        MyPriorityQueue<Integer> pq = new MyPriorityQueue<>();
        for (int x : new int[]{40, 10, 30, 5, 20, 1, 50}) pq.offer(x);
        System.out.println("heap array: " + pq);
        System.out.print(pq.tree());
        StringBuilder out = new StringBuilder();
        while (!pq.isEmpty()) out.append(pq.poll()).append(' ');
        System.out.println("poll order: " + out);

        MyPriorityQueue<Integer> max = new MyPriorityQueue<>(List.of(3, 9, 1, 7, 5), Comparator.reverseOrder());
        System.out.println("max-heap via heapify, peek = " + max.peek());

        MyPriorityQueue<Integer> a = new MyPriorityQueue<>();
        PriorityQueue<Integer> b = new PriorityQueue<>();
        Random r = new Random(11);
        for (int i = 0; i < 100_000; i++) {
            int v = r.nextInt(10_000);
            switch (r.nextInt(3)) {
                case 0 -> { a.offer(v); b.offer(v); }
                case 1 -> check(Objects.equals(a.poll(), b.poll()));
                case 2 -> check(a.remove(v) == b.remove(v));
            }
            check(a.size() == b.size() && Objects.equals(a.peek(), b.peek()));
        }
        System.out.println("100,000 random ops match java.util.PriorityQueue ✔ (size=" + a.size() + ")");
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
