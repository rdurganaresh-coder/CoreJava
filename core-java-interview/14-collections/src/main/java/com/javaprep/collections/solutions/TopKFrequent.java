package com.javaprep.collections.solutions;

import java.util.*;

/**
 * Top K Frequent Elements — nums=[1,1,1,2,2,3], k=2 → [1,2]
 * Step 1: count with HashMap.merge                      O(n)
 * Step 2: keep a MIN-heap of size k ordered by count     O(n log k)
 *         (smallest count at top gets evicted when size > k)
 * Bonus: bucket-sort variant in O(n).
 */
public class TopKFrequent {
    static List<Integer> topK(int[] nums, int k) {
        Map<Integer, Integer> freq = new HashMap<>();
        for (int n : nums) freq.merge(n, 1, Integer::sum);

        PriorityQueue<Map.Entry<Integer, Integer>> heap =
                new PriorityQueue<>(Map.Entry.comparingByValue());
        for (Map.Entry<Integer, Integer> e : freq.entrySet()) {
            heap.offer(e);
            if (heap.size() > k) heap.poll();
        }
        List<Integer> res = new ArrayList<>();
        while (!heap.isEmpty()) res.add(heap.poll().getKey());
        Collections.reverse(res);           // most frequent first
        return res;
    }

    static List<Integer> topKBucket(int[] nums, int k) {
        Map<Integer, Integer> freq = new HashMap<>();
        for (int n : nums) freq.merge(n, 1, Integer::sum);
        List<List<Integer>> buckets = new ArrayList<>();
        for (int i = 0; i <= nums.length; i++) buckets.add(new ArrayList<>());
        freq.forEach((num, c) -> buckets.get(c).add(num));
        List<Integer> res = new ArrayList<>();
        for (int c = nums.length; c > 0 && res.size() < k; c--) res.addAll(buckets.get(c));
        return res.subList(0, k);
    }

    public static void main(String[] args) {
        int[] nums = {1, 1, 1, 2, 2, 3, 4, 4, 4, 4};
        System.out.println("heap:   " + topK(nums, 2));        // [4, 1]
        System.out.println("bucket: " + topKBucket(nums, 2));  // [4, 1]
    }
}
