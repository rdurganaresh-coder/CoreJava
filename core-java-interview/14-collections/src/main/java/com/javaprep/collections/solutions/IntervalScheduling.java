package com.javaprep.collections.solutions;

import java.util.*;

/**
 * Calendar booking — book(start, end) succeeds only if it doesn't overlap existing bookings.
 * Idea: TreeMap<start, end>. Check the neighbour just before (floorEntry) and just after (ceilingEntry).
 * O(log n) per booking. Shows TreeMap navigation methods in a real problem.
 */
public class IntervalScheduling {
    private final TreeMap<Integer, Integer> bookings = new TreeMap<>();

    boolean book(int start, int end) {
        Map.Entry<Integer, Integer> before = bookings.floorEntry(start);
        Map.Entry<Integer, Integer> after = bookings.ceilingEntry(start);
        if (before != null && before.getValue() > start) return false;   // previous ends after we start
        if (after != null && after.getKey() < end) return false;         // next starts before we end
        bookings.put(start, end);
        return true;
    }

    public static void main(String[] args) {
        IntervalScheduling cal = new IntervalScheduling();
        int[][] reqs = {{10, 20}, {15, 25}, {20, 30}, {5, 10}, {8, 12}};
        for (int[] r : reqs) System.out.printf("book(%d, %d) -> %b%n", r[0], r[1], cal.book(r[0], r[1]));
        System.out.println("bookings: " + cal.bookings);
        // true, false, true, true, false
    }
}
