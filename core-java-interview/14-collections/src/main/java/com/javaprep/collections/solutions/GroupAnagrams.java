package com.javaprep.collections.solutions;

import java.util.*;

/**
 * Group Anagrams — ["eat","tea","tan","ate","nat","bat"] → [[eat,tea,ate],[tan,nat],[bat]]
 * Idea: anagrams share the same sorted-letters key. HashMap<key, List<String>> with computeIfAbsent.
 * Time O(n · k log k) where k = word length.
 */
public class GroupAnagrams {
    static Collection<List<String>> group(String[] words) {
        Map<String, List<String>> groups = new LinkedHashMap<>();   // keeps first-seen order
        for (String w : words) {
            char[] c = w.toCharArray();
            Arrays.sort(c);
            groups.computeIfAbsent(new String(c), k -> new ArrayList<>()).add(w);
        }
        return groups.values();
    }

    /** Alternative O(n·k) key: letter counts, e.g. "#1#0#0...". */
    static String countKey(String w) {
        int[] cnt = new int[26];
        for (char ch : w.toCharArray()) cnt[ch - 'a']++;
        StringBuilder sb = new StringBuilder();
        for (int x : cnt) sb.append('#').append(x);
        return sb.toString();
    }

    public static void main(String[] args) {
        System.out.println(group(new String[]{"eat", "tea", "tan", "ate", "nat", "bat"}));
        System.out.println("count key of 'abca' = " + countKey("abca").substring(0, 12) + "...");
    }
}
