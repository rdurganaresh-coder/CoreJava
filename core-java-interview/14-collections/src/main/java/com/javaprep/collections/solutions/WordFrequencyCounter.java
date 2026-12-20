package com.javaprep.collections.solutions;

import java.util.*;
import java.util.stream.*;

/**
 * Word frequency: count, then print sorted by frequency desc, ties alphabetically.
 * Shows HashMap.merge, entry sorting, TreeMap<Integer, TreeSet<String>> inverted index, and the stream version.
 */
public class WordFrequencyCounter {
    public static void main(String[] args) {
        String text = """
                Java collections make Java code clean. Collections like List Set and Map
                are the heart of Java. Learn collections well!""";

        // 1) imperative
        Map<String, Integer> freq = new HashMap<>();
        for (String w : text.toLowerCase().split("[^a-z]+"))
            if (!w.isEmpty()) freq.merge(w, 1, Integer::sum);

        List<Map.Entry<String, Integer>> sorted = new ArrayList<>(freq.entrySet());
        sorted.sort(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()));
        System.out.println("Top 5: " + sorted.subList(0, 5));

        // 2) inverted: frequency -> words (sorted both ways)
        TreeMap<Integer, TreeSet<String>> byCount = new TreeMap<>(Comparator.reverseOrder());
        freq.forEach((w, c) -> byCount.computeIfAbsent(c, k -> new TreeSet<>()).add(w));
        System.out.println("By count: " + byCount);

        // 3) streams
        Map<String, Long> streamFreq = Arrays.stream(text.toLowerCase().split("[^a-z]+"))
                .filter(w -> !w.isEmpty())
                .collect(Collectors.groupingBy(w -> w, TreeMap::new, Collectors.counting()));
        System.out.println("Alphabetical: " + streamFreq);
    }
}
