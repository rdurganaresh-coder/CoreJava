package com.javaprep.collections.solutions;

import java.util.*;

/**
 * First non-repeating character — "swiss" → 'w'
 * Idea: LinkedHashMap keeps insertion order, so the first entry with count 1 is the answer. O(n).
 */
public class FirstNonRepeatingChar {
    static Character firstUnique(String s) {
        Map<Character, Integer> count = new LinkedHashMap<>();
        for (char c : s.toCharArray()) count.merge(c, 1, Integer::sum);
        for (Map.Entry<Character, Integer> e : count.entrySet())
            if (e.getValue() == 1) return e.getKey();
        return null;
    }

    public static void main(String[] args) {
        for (String s : List.of("swiss", "leetcode", "aabb", "programming"))
            System.out.printf("%-12s -> %s%n", s, firstUnique(s));
    }
}
