package com.javaprep.ionioserialization;

import com.javaprep.common.Check;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** File-handling coding questions: word count, top-K words in a big file, merge sorted files, tail -n, dedupe lines, CSV parsing. */
public final class FileProblems {
    private FileProblems() { }

    /** Top K most frequent words, streaming line by line (constant memory per line), min-heap of size K. */
    public static List<Map.Entry<String, Long>> topKWords(Path file, int k) throws IOException {
        Map<String, Long> counts;
        try (Stream<String> lines = Files.lines(file)) {
            counts = lines.flatMap(l -> Stream.of(l.toLowerCase().split("[^a-z']+"))).filter(w -> !w.isEmpty())
                    .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        }
        Comparator<Map.Entry<String, Long>> byCount = Map.Entry.<String, Long>comparingByValue().thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder()));
        PriorityQueue<Map.Entry<String, Long>> heap = new PriorityQueue<>(byCount);
        for (Map.Entry<String, Long> e : counts.entrySet()) {
            heap.offer(new AbstractMap.SimpleEntry<>(e));
            if (heap.size() > k) heap.poll();                       // drop the smallest: heap keeps the top K
        }
        List<Map.Entry<String, Long>> out = new ArrayList<>(heap);
        out.sort(byCount.reversed());
        return out;
    }

    /** Merge N sorted files into one sorted output: k-way merge with a heap (external sort's merge phase). */
    public static void mergeSorted(List<Path> inputs, Path output) throws IOException {
        record Head(String line, BufferedReader reader) { }
        PriorityQueue<Head> heap = new PriorityQueue<>(Comparator.comparing(Head::line));
        List<BufferedReader> readers = new ArrayList<>();
        try {
            for (Path p : inputs) {
                BufferedReader r = Files.newBufferedReader(p);
                readers.add(r);
                String first = r.readLine();
                if (first != null) heap.add(new Head(first, r));
            }
            try (var w = Files.newBufferedWriter(output)) {
                while (!heap.isEmpty()) {
                    Head h = heap.poll();
                    w.write(h.line());
                    w.newLine();
                    String next = h.reader().readLine();
                    if (next != null) heap.add(new Head(next, h.reader()));
                }
            }
        } finally {
            for (BufferedReader r : readers) r.close();
        }
    }

    /** Last n lines without loading the whole file: ring buffer. */
    public static List<String> tail(Path file, int n) throws IOException {
        String[] ring = new String[n];
        long count = 0;
        try (BufferedReader r = Files.newBufferedReader(file)) {
            for (String line; (line = r.readLine()) != null; ) ring[(int) (count++ % n)] = line;
        }
        List<String> out = new ArrayList<>();
        for (long i = Math.max(0, count - n); i < count; i++) out.add(ring[(int) (i % n)]);
        return out;
    }

    /** Minimal CSV parsing with quoted fields containing commas and escaped quotes. */
    public static List<String> parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                else if (c == '"') quoted = false;
                else cur.append(c);
            } else if (c == '"') quoted = true;
            else if (c == ',') { fields.add(cur.toString()); cur.setLength(0); }
            else cur.append(c);
        }
        fields.add(cur.toString());
        return fields;
    }

    public static void main(String[] args) throws IOException {
        Path dir = Files.createTempDirectory("file-problems");
        try {
            Check.section("File coding problems");
            Path text = dir.resolve("text.txt");
            Files.writeString(text, "the cat and the hat\nThe dog and the cat\nA cat's life", StandardCharsets.UTF_8);
            Check.eq("top 3 words (ties broken alphabetically)", topKWords(text, 3).toString(), "[the=4, and=2, cat=2]");

            Path f1 = dir.resolve("1.txt"), f2 = dir.resolve("2.txt"), f3 = dir.resolve("3.txt"), out = dir.resolve("merged.txt");
            Files.write(f1, List.of("apple", "mango", "zebra"));
            Files.write(f2, List.of("banana", "cherry"));
            Files.write(f3, List.of("kiwi"));
            mergeSorted(List.of(f1, f2, f3), out);
            Check.eq("k-way merge of sorted files", Files.readAllLines(out), List.of("apple", "banana", "cherry", "kiwi", "mango", "zebra"));

            Path log = dir.resolve("app.log");
            List<String> lines = new ArrayList<>();
            for (int i = 1; i <= 10_000; i++) lines.add("line " + i);
            Files.write(log, lines);
            Check.eq("tail -3 of a 10,000-line file", tail(log, 3), List.of("line 9998", "line 9999", "line 10000"));
            Check.eq("tail -5 of a 2-line file", tail(f2, 5), List.of("banana", "cherry"));

            Check.eq("CSV with quotes and commas", parseCsvLine("1,\"Doe, John\",\"say \"\"hi\"\"\",,end"), List.of("1", "Doe, John", "say \"hi\"", "", "end"));
            Map<String, Integer> lengths = new HashMap<>();
            try (Stream<String> s = Files.lines(f1)) { s.forEach(l -> lengths.put(l, l.length())); }
            Check.eq("line lengths", lengths.get("zebra"), 5);
        } finally {
            try (Stream<Path> s = Files.walk(dir)) { s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        }
        Check.summary();
    }
}
