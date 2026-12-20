package com.javaprep.collections.solutions;

import java.util.*;

/**
 * Merge K Sorted Lists — PriorityQueue holds the current head of each list.
 * poll smallest, append, push that list's next element. O(N log k).
 */
public class MergeKSortedLists {
    record Cursor(int value, int listIdx, int pos) {}

    static List<Integer> merge(List<List<Integer>> lists) {
        PriorityQueue<Cursor> pq = new PriorityQueue<>(Comparator.comparingInt(Cursor::value));
        for (int i = 0; i < lists.size(); i++)
            if (!lists.get(i).isEmpty()) pq.offer(new Cursor(lists.get(i).get(0), i, 0));
        List<Integer> out = new ArrayList<>();
        while (!pq.isEmpty()) {
            Cursor c = pq.poll();
            out.add(c.value());
            List<Integer> src = lists.get(c.listIdx());
            if (c.pos() + 1 < src.size()) pq.offer(new Cursor(src.get(c.pos() + 1), c.listIdx(), c.pos() + 1));
        }
        return out;
    }

    public static void main(String[] args) {
        System.out.println(merge(List.of(List.of(1, 4, 5), List.of(1, 3, 4), List.of(2, 6), List.of())));
        // [1, 1, 2, 3, 4, 4, 5, 6]
    }
}
