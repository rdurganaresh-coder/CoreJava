package com.javaprep.interviewprep;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * "What's the output?" — 50 core-Java puzzles. Each puzzle has the snippet an interviewer would show,
 * and the SAME code executed to produce the answer, so the answers in notes/27-Tricky-Outputs.md are real output.
 * Run with: mvn -pl 17-interview-prep exec:java -Dexec.mainClass=com.javaprep.interviewprep.TrickyOutputs
 */
public class TrickyOutputs {

    record Puzzle(int n, String topic, String code, Callable<Object> run) { }
    static final List<Puzzle> PUZZLES = new ArrayList<>();
    static void p(String topic, String code, Callable<Object> run) { PUZZLES.add(new Puzzle(PUZZLES.size() + 1, topic, code.strip(), run)); }

    // ---- helpers used by puzzles ----
    static String overload(Object o) { return "Object"; }
    static String overload(String s) { return "String"; }
    static String widen(long x) { return "long"; }
    static String widen(Integer x) { return "Integer"; }
    static String varargs(int... x) { return "int..."; }
    static String varargs(Object x) { return "Object"; }
    @SuppressWarnings("finally") static int finallyReturn() { try { return 1; } finally { return 2; } }
    static int finallyAssign() { int x = 10; try { return x; } finally { x = 20; } }
    static class Parent { String name = "P"; static String s() { return "static P"; } String m() { return "P.m"; } Parent() { init(); } void init() { } }
    static class Child extends Parent { String name = "C"; int v = 5; static String s() { return "static C"; } @Override String m() { return "C.m"; } @Override void init() { seenV = v; } static int seenV = -1; }
    static class Counter { static int count; Counter() { count++; } }
    interface Greeter { default String hi() { return "Greeter"; } }
    static class Base { public String hi() { return "Base"; } }
    static class Impl extends Base implements Greeter { }
    enum Color { RED, GREEN; Color() { LOG.add("ctor " + name()); } }
    static final List<String> LOG = new ArrayList<>();

    static {
        p("String pool", """
                String a = "java";
                String b = "ja" + "va";
                String c = new String("java");
                System.out.println((a == b) + " " + (a == c) + " " + (a == c.intern()));""",
                () -> { String a = "java", b = "ja" + "va", c = new String("java"); return (a == b) + " " + (a == c) + " " + (a == c.intern()); });
        p("String concat at run time", """
                String s1 = "ja"; String s2 = s1 + "va";
                System.out.println(s2 == "java");""",
                () -> { String s1 = "ja"; String s2 = s1 + "va"; return s2 == "java"; });
        p("String immutability", """
                String s = "hello"; s.concat(" world"); s.toUpperCase();
                System.out.println(s);""",
                () -> { String s = "hello"; s.concat(" world"); s.toUpperCase(); return s; });
        p("char arithmetic", """
                System.out.println('a' + 'b' + "c");
                System.out.println("c" + 'a' + 'b');""",
                () -> ('a' + 'b' + "c") + " | " + ("c" + 'a' + 'b'));
        p("Mixed + evaluation", """
                System.out.println(1 + 2 + "3" + 4 + 5);""", () -> 1 + 2 + "3" + 4 + 5);
        p("Integer cache", """
                Integer a = 127, b = 127, c = 128, d = 128;
                System.out.println((a == b) + " " + (c == d));""",
                () -> { Integer a = 127, b = 127, c = 128, d = 128; return (a == b) + " " + (c == d); });
        p("Long.equals with an int", """
                Long l = 10L;
                System.out.println(l.equals(10) + " " + l.equals(10L) + " " + (l == 10));""",
                () -> { Long l = 10L; return l.equals(10) + " " + l.equals(10L) + " " + (l == 10); });
        p("Ternary unboxing", """
                Integer x = null;
                Integer y = true ? x : 0;   // ?""",
                () -> { try { Integer x = null; Integer y = true ? x : 0; return y; } catch (NullPointerException e) { return "NullPointerException"; } });
        p("Overloading with null", """
                static String overload(Object o) / overload(String s)
                System.out.println(overload(null));""", () -> overload(null));
        p("Widening beats boxing", """
                static String widen(long x) / widen(Integer x)
                System.out.println(widen(5));""", () -> widen(5));
        p("Boxing beats varargs", """
                static String varargs(int... x) / varargs(Object x)
                System.out.println(varargs(5));""", () -> varargs(5));
        p("Overload uses the static type", """
                Object o = "text";
                System.out.println(overload(o));""", () -> { Object o = "text"; return overload(o); });
        p("finally overrides return", """
                static int f() { try { return 1; } finally { return 2; } }""", TrickyOutputs::finallyReturn);
        p("finally can't change a returned primitive", """
                static int f() { int x = 10; try { return x; } finally { x = 20; } }""", TrickyOutputs::finallyAssign);
        p("Exception flow", """
                try { System.out.print("A"); int z = 1 / 0; System.out.print("B"); }
                catch (ArithmeticException e) { System.out.print("C"); }
                finally { System.out.print("D"); }
                System.out.print("E");""",
                () -> { StringBuilder sb = new StringBuilder(); try { sb.append("A"); int zero = 0; int z = 1 / zero; sb.append("B"); } catch (ArithmeticException e) { sb.append("C"); } finally { sb.append("D"); } return sb.append("E"); });
        p("Field hiding vs overriding", """
                Parent p = new Child();
                System.out.println(p.name + " " + p.m() + " " + ((Parent) p).s());""",
                () -> { Parent p = new Child(); return p.name + " " + p.m() + " " + p.s(); });
        p("Overridable call in constructor", """
                class Parent { Parent() { init(); } void init() {} }
                class Child extends Parent { int v = 5; void init() { seenV = v; } }
                new Child(); System.out.println(Child.seenV);""", () -> { new Child(); return Child.seenV; });
        p("Class wins over interface default", """
                interface Greeter { default String hi() { return "Greeter"; } }
                class Base { public String hi() { return "Base"; } }
                class Impl extends Base implements Greeter {}
                System.out.println(new Impl().hi());""", () -> new Impl().hi());
        p("Static counter", """
                new Counter(); new Counter(); new Counter();
                System.out.println(Counter.count);""", () -> { Counter.count = 0; new Counter(); new Counter(); new Counter(); return Counter.count; });
        p("Post-increment assignment", """
                int i = 5; i = i++;
                System.out.println(i);""", () -> { int i = 5; i = i++; return i; });
        p("Pre and post increment", """
                int i = 1; int r = i++ + ++i + i--;
                System.out.println(r + " " + i);""", () -> { int i = 1; int r = i++ + ++i + i--; return r + " " + i; });
        p("Compound assignment cast", """
                byte b = 10; b += 120; System.out.println(b);""", () -> { byte b = 10; b += 120; return b; });
        p("Integer overflow", """
                System.out.println(Integer.MAX_VALUE + 1);
                System.out.println(Math.abs(Integer.MIN_VALUE));""", () -> (Integer.MAX_VALUE + 1) + " | " + Math.abs(Integer.MIN_VALUE));
        p("Floating point", """
                System.out.println(0.1 + 0.2 == 0.3);
                System.out.println(0.1f + 0.2f == 0.3f);""", () -> (0.1 + 0.2 == 0.3) + " | " + (0.1f + 0.2f == 0.3f));
        p("Division by zero", """
                System.out.println(1.0 / 0 + " " + -1.0 / 0 + " " + 0.0 / 0);""", () -> 1.0 / 0 + " " + -1.0 / 0 + " " + 0.0 / 0);
        p("Math.round", """
                System.out.println(Math.round(2.5) + " " + Math.round(-2.5) + " " + Math.round(-2.6));""", () -> Math.round(2.5) + " " + Math.round(-2.5) + " " + Math.round(-2.6));
        p("Shift masking", """
                System.out.println(1 << 32);
                System.out.println(1L << 32);""", () -> (1 << 32) + " | " + (1L << 32));
        p("Switch fall-through", """
                int x = 2; String s = "";
                switch (x) { case 1: s += "1"; case 2: s += "2"; case 3: s += "3"; default: s += "D"; }""",
                () -> { int x = 2; String s = ""; switch (x) { case 1: s += "1"; case 2: s += "2"; case 3: s += "3"; default: s += "D"; } return s; });
        p("List.remove overloads", """
                List<Integer> l = new ArrayList<>(List.of(1, 2, 3));
                l.remove(1); l.remove(Integer.valueOf(1));
                System.out.println(l);""", () -> { List<Integer> l = new ArrayList<>(List.of(1, 2, 3)); l.remove(1); l.remove(Integer.valueOf(1)); return l; });
        p("Arrays.asList is fixed-size", """
                List<String> l = Arrays.asList("a", "b");
                l.set(0, "z"); l.add("c");""",
                () -> { List<String> l = Arrays.asList("a", "b"); l.set(0, "z"); try { l.add("c"); return l; } catch (UnsupportedOperationException e) { return l + " then UnsupportedOperationException"; } });
        p("Arrays.asList with int[]", """
                int[] arr = {1, 2, 3};
                System.out.println(Arrays.asList(arr).size());""", () -> { int[] arr = {1, 2, 3}; return Arrays.asList(arr).size(); });
        p("HashSet with a mutable key", """
                List<Integer> key = new ArrayList<>(List.of(1));
                Set<List<Integer>> set = new HashSet<>(); set.add(key);
                key.add(2);
                System.out.println(set.contains(key) + " " + set.size());""",
                () -> { List<Integer> key = new ArrayList<>(List.of(1)); Set<List<Integer>> set = new HashSet<>(); set.add(key); key.add(2); return set.contains(key) + " " + set.size(); });
        p("HashMap null key", """
                Map<String, Integer> m = new HashMap<>();
                m.put(null, 1); m.put(null, 2);
                System.out.println(m.get(null) + " " + m.size());""", () -> { Map<String, Integer> m = new HashMap<>(); m.put(null, 1); m.put(null, 2); return m.get(null) + " " + m.size(); });
        p("TreeSet uses compareTo, not equals", """
                Set<String> s = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
                s.add("Java"); s.add("JAVA"); s.add("java");
                System.out.println(s);""", () -> { Set<String> s = new TreeSet<>(String.CASE_INSENSITIVE_ORDER); s.add("Java"); s.add("JAVA"); s.add("java"); return s; });
        p("ConcurrentModificationException", """
                List<Integer> l = new ArrayList<>(List.of(1, 2, 3));
                for (Integer i : l) if (i == 1) l.remove(i);""",
                () -> { List<Integer> l = new ArrayList<>(List.of(1, 2, 3)); try { for (Integer i : l) if (i == 1) l.remove(i); return l; } catch (java.util.ConcurrentModificationException e) { return "ConcurrentModificationException"; } });
        p("The removal that does NOT throw", """
                List<Integer> l = new ArrayList<>(List.of(1, 2, 3));
                for (Integer i : l) if (i == 2) l.remove(i);   // removing the SECOND-TO-LAST element
                System.out.println(l);""",
                () -> { List<Integer> l = new ArrayList<>(List.of(1, 2, 3)); for (Integer i : l) if (i == 2) l.remove(i); return l; });
        p("Stream laziness", """
                Stream.of(1, 2, 3).peek(System.out::print).map(x -> x * 2);
                System.out.println("done");""", () -> { StringBuilder sb = new StringBuilder(); Stream.of(1, 2, 3).peek(sb::append).map(x -> x * 2); return sb + "done"; });
        p("Stream short-circuit order", """
                Stream.of("a", "bb", "ccc").filter(s -> { print("f" + s); return s.length() > 1; })
                      .map(s -> { print("m" + s); return s; }).findFirst();""",
                () -> { StringBuilder sb = new StringBuilder(); Stream.of("a", "bb", "ccc").filter(s -> { sb.append("f").append(s).append(' '); return s.length() > 1; }).map(s -> { sb.append("m").append(s).append(' '); return s; }).findFirst(); return sb.toString().trim(); });
        p("Collectors.toMap duplicate keys", """
                Stream.of("ab", "ac").collect(Collectors.toMap(s -> s.charAt(0), s -> s));""",
                () -> { try { return Stream.of("ab", "ac").collect(Collectors.toMap(s -> s.charAt(0), s -> s)); } catch (IllegalStateException e) { return "IllegalStateException: " + e.getMessage(); } });
        p("Enum constructor timing", """
                enum Color { RED, GREEN; Color() { log("ctor " + name()); } }
                Color.GREEN.ordinal();  // what was logged?""", () -> { Color.GREEN.ordinal(); return LOG; });
        p("Enum switch / values", """
                System.out.println(Color.valueOf("GREEN").compareTo(Color.RED) + " " + Color.values().length);""", () -> Color.valueOf("GREEN").compareTo(Color.RED) + " " + Color.values().length);
        p("equals without hashCode", """
                class K { int v; K(int v) { this.v = v; } public boolean equals(Object o) { return o instanceof K k && k.v == v; } }
                Set<K> s = new HashSet<>(); s.add(new K(1)); s.add(new K(1));
                System.out.println(s.size());""",
                () -> { class K { final int v; K(int v) { this.v = v; } @Override public boolean equals(Object o) { return o instanceof K k && k.v == v; } } Set<K> s = new HashSet<>(); s.add(new K(1)); s.add(new K(1)); return s.size(); });
        p("Record equality", """
                record P(int x, int[] arr) {}
                System.out.println(new P(1, new int[]{1}).equals(new P(1, new int[]{1})));""",
                () -> { record P(int x, int[] arr) { } return new P(1, new int[]{1}).equals(new P(1, new int[]{1})); });
        p("Static method via null reference", """
                Parent p = null;
                System.out.println(p.s());""", () -> { Parent p = null; return p.s(); });
        p("String switch and hashCode collision", """
                System.out.println("Aa".hashCode() == "BB".hashCode());
                System.out.println("Aa".equals("BB"));""", () -> ("Aa".hashCode() == "BB".hashCode()) + " | " + "Aa".equals("BB"));
        p("StringBuilder equals", """
                System.out.println(new StringBuilder("a").equals(new StringBuilder("a")));
                System.out.println("a".contentEquals(new StringBuilder("a")));""", () -> new StringBuilder("a").equals(new StringBuilder("a")) + " | " + "a".contentEquals(new StringBuilder("a")));
        p("split surprises", """
                System.out.println("a,b,,".split(",").length + " " + ",a".split(",").length + " " + "a.b".split(".").length);""",
                () -> "a,b,,".split(",").length + " " + ",a".split(",").length + " " + "a.b".split(".").length);
        p("substring and charAt", """
                String s = "interview";
                System.out.println(s.substring(2, 5) + s.charAt(s.length() - 1) + s.indexOf("view"));""", () -> { String s = "interview"; return s.substring(2, 5) + s.charAt(s.length() - 1) + s.indexOf("view"); });
        p("Lambda captures a value, not a variable", """
                List<Supplier<Integer>> list = new ArrayList<>();
                for (int i = 0; i < 3; i++) { int j = i; list.add(() -> j * 10); }
                list.forEach(s -> System.out.print(s.get() + " "));""",
                () -> { List<java.util.function.Supplier<Integer>> list = new ArrayList<>(); for (int i = 0; i < 3; i++) { int j = i; list.add(() -> j * 10); } return list.stream().map(s -> String.valueOf(s.get())).collect(Collectors.joining(" ")); });
        p("Optional.orElse is eager", """
                String v = Optional.of("x").orElse(compute());   // compute() prints "computed"
                System.out.println(v);""",
                () -> { StringBuilder sb = new StringBuilder(); String v = java.util.Optional.of("x").orElse(((java.util.function.Supplier<String>) () -> { sb.append("computed "); return "y"; }).get()); return sb + v; });
    }

    public static void main(String[] args) throws Exception {
        for (Puzzle pz : PUZZLES) {
            Object result;
            try { result = pz.run().call(); } catch (Exception e) { result = e.getClass().getSimpleName(); }
            System.out.printf("Q%-2d %-42s → %s%n", pz.n(), pz.topic(), result);
        }
        System.out.println("\n" + PUZZLES.size() + " puzzles evaluated");
    }

    /** Used by the test and by the notes generator. */
    public static Map<Integer, String> answers() throws Exception {
        Map<Integer, String> m = new java.util.LinkedHashMap<>();
        for (Puzzle pz : PUZZLES) { Object r; try { r = pz.run().call(); } catch (Exception e) { r = e.getClass().getSimpleName(); } m.put(pz.n(), String.valueOf(r)); }
        return m;
    }
}
