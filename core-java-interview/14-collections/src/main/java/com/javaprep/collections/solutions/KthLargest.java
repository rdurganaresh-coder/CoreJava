package com.javaprep.collections.solutions;

import java.util.*;

/**
 * Kth Largest Element in a Stream.
 * Keep a MIN-heap of size k: its top is the kth largest. add() is O(log k).
 */
public class KthLargest {
    private final PriorityQueue<Integer> heap = new PriorityQueue<>();
    private final int k;

    KthLargest(int k, int[] nums) { this.k = k; for (int n : nums) add(n); }

    int add(int val) {
        heap.offer(val);
        if (heap.size() > k) heap.poll();
        return heap.peek();
    }

    public static void main(String[] args) {
        KthLargest kl = new KthLargest(3, new int[]{4, 5, 8, 2});
        for (int v : new int[]{3, 5, 10, 9, 4}) System.out.println("add(" + v + ") -> " + kl.add(v));
        // 4, 5, 5, 8, 8
    }
}
