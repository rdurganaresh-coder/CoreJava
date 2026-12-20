package com.javaprep.collections.solutions;

import java.util.*;

/**
 * Longest Consecutive Sequence — [100,4,200,1,3,2] → 4 (1,2,3,4)
 * Idea: put all into a HashSet; only start counting from numbers whose (n-1) is absent
 * (sequence starts). Each number is visited at most twice → O(n). Sorting would be O(n log n).
 */
public class LongestConsecutiveSequence {
    static int longest(int[] nums) {
        Set<Integer> set = new HashSet<>();
        for (int n : nums) set.add(n);
        int best = 0;
        for (int n : set) {
            if (set.contains(n - 1)) continue;   // not a start
            int len = 1;
            while (set.contains(n + len)) len++;
            best = Math.max(best, len);
        }
        return best;
    }

    public static void main(String[] args) {
        System.out.println(longest(new int[]{100, 4, 200, 1, 3, 2}));        // 4
        System.out.println(longest(new int[]{0, 3, 7, 2, 5, 8, 4, 6, 0, 1}));// 9
    }
}
