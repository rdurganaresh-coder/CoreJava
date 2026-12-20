package com.javaprep.modernjava;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SequencedCollection;
import java.util.SequencedMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** One check per notable API addition from Java 9 to 21 (what interviewers ask: "what's new in version X?"). */
public class ModernApisDemo {

    public static void main(String[] args) {
        Check.section("Java 9");
        Check.throwsEx("List.of is immutable", UnsupportedOperationException.class, () -> List.of(1).add(2));
        Check.throwsEx("List.of rejects null", NullPointerException.class, () -> List.of((Object) null));
        Check.throwsEx("Set.of rejects duplicates", IllegalArgumentException.class, () -> Set.of(1, 1));
        Check.eq("Map.ofEntries", Map.ofEntries(Map.entry("k", 1)).get("k"), 1);
        Check.eq("Stream.ofNullable(null).count()", Stream.ofNullable(null).count(), 0L);
        Check.eq("Optional.stream + flatMap drops empties", Stream.of(Optional.of(1), Optional.<Integer>empty(), Optional.of(3)).flatMap(Optional::stream).toList(), List.of(1, 3));
        Check.eq("ProcessHandle.current().pid() > 0", ProcessHandle.current().pid() > 0, true);
        Check.eq("StackWalker: caller frames", StackWalker.getInstance().walk(s -> s.map(StackWalker.StackFrame::getMethodName).findFirst()).orElse(""), "main");

        Check.section("Java 10–11");
        var copy = List.copyOf(new ArrayList<>(List.of(1, 2)));
        Check.throwsEx("List.copyOf is immutable", UnsupportedOperationException.class, () -> copy.add(3));
        Check.eq("Collectors.toUnmodifiableList", Stream.of(1).collect(Collectors.toUnmodifiableList()).getClass().getSimpleName().startsWith("List"), true);
        Check.eq("\" \".isBlank()", " ".isBlank(), true);
        Check.eq("\"ab\".repeat(2)", "ab".repeat(2), "abab");
        Check.eq("Predicate.not", Stream.of("a", "").filter(Predicate.not(String::isEmpty)).count(), 1L);
        Check.eq("toArray(String[]::new) on a collection", List.of("x").toArray(String[]::new).length, 1);

        Check.section("Java 12–16");
        Check.eq("Collectors.teeing (12)", Stream.of(1, 2, 3).collect(Collectors.teeing(Collectors.counting(), Collectors.summingInt(i -> i), (c, s) -> s / c)), 2L);
        Check.eq("String.indent / transform (12)", "x".indent(2).transform(String::strip), "x");
        Check.eq("switch expression (14)", switch (3) { case 1, 2 -> "low"; default -> "high"; }, "high");
        Check.eq("text block (15)", """
                a
                  b""", "a\n  b");
        Check.eq("Stream.toList (16)", Stream.of(1, 2).toList(), List.of(1, 2));
        record Pair(String k, int v) { }
        Check.eq("local record (16)", new Pair("a", 1).toString(), "Pair[k=a, v=1]");
        Object obj = 42;
        Check.eq("instanceof pattern (16)", obj instanceof Integer i ? i + 1 : -1, 43);

        Check.section("Java 17");
        RandomGenerator rng = RandomGenerator.of("L64X128MixRandom");
        Check.eq("RandomGenerator.of(\"L64X128MixRandom\")", rng.nextInt(10) < 10, true);
        Check.eq("HexFormat", HexFormat.of().formatHex(new byte[]{(byte) 0xCA, (byte) 0xFE}), "cafe");
        Check.eq("HexFormat parse", HexFormat.fromHexDigits("ff"), 255);

        Check.section("Java 21: sequenced collections");
        List<Integer> list = new ArrayList<>(List.of(1, 2, 3));
        Check.eq("getFirst / getLast", list.getFirst() + "/" + list.getLast(), "1/3");
        list.addFirst(0);
        Check.eq("addFirst", list, List.of(0, 1, 2, 3));
        Check.eq("reversed() is a view", list.reversed(), List.of(3, 2, 1, 0));
        SequencedCollection<String> set = new LinkedHashSet<>(List.of("a", "b", "c"));
        Check.eq("LinkedHashSet.reversed()", List.copyOf(set.reversed()), List.of("c", "b", "a"));
        SequencedMap<String, Integer> map = new LinkedHashMap<>();
        map.put("x", 1);
        map.put("y", 2);
        map.putFirst("w", 0);
        Check.eq("SequencedMap.putFirst / firstEntry / lastEntry", map.firstEntry().getKey() + map.lastEntry().getKey(), "wy");
        Check.eq("TreeMap is a SequencedMap: pollLastEntry", new TreeMap<>(Map.of(1, "a", 2, "b")).pollLastEntry().getKey(), 2);
        Check.eq("Math.clamp (21)", Math.clamp(15, 0, 10), 10);
        Check.eq("StringBuilder.repeat (21)", new StringBuilder().repeat("-", 3).toString(), "---");
        Check.eq("String.indexOf(ch, from, to) (21)", "banana".indexOf('a', 2, 4), 3);
        Check.eq("Character.isEmoji (21)", Character.isEmoji("😀".codePointAt(0)), true);
        Check.eq("splitWithDelimiters (21)", Arrays.toString("a1b2c".splitWithDelimiters("\\d", 0)), "[a, 1, b, 2, c]");
        System.out.println("    JDK 22+ features (_ patterns, gatherers, instance main, module imports, flexible constructors)");
        System.out.println("    are shown in the notes; this project compiles with --release 21.");
        Check.summary();
    }
}
