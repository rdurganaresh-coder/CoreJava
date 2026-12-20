package com.javaprep.strings;

import com.javaprep.common.Check;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The string pool, immutability, every String method group, StringBuilder, text blocks, Unicode and regex. */
public class StringsDemo {

    public static void main(String[] args) {
        Check.section("1. The string pool and ==");
        String s1 = "java";
        String s2 = "java";
        String s3 = new String("java");
        String s4 = s3.intern();
        Check.eq("s1 == s2 (both literals)", s1 == s2, true);
        Check.eq("s1 == s3 (new String)", s1 == s3, false);
        Check.eq("s1 == s3.intern()", s1 == s4, true);
        Check.eq("s1.equals(s3)", s1.equals(s3), true);
        Check.eq("\"ja\" + \"va\" == \"java\" (folded at compile time)", ("ja" + "va") == s1, true);
        final String fin = "ja";
        Check.eq("final String fin=\"ja\"; fin + \"va\" == \"java\"", (fin + "va") == s1, true);
        String nonFinal = "ja";
        Check.eq("non-final + \"va\" == \"java\" (built at run time)", (nonFinal + "va") == s1, false);
        Check.eq("(nonFinal + \"va\").intern() == \"java\"", (nonFinal + "va").intern() == s1, true);

        Check.section("2. Immutability: methods return NEW strings");
        String original = "hello";
        original.toUpperCase();
        Check.eq("toUpperCase() result discarded", original, "hello");
        Check.eq("original.concat(\"!\")", original.concat("!"), "hello!");
        Check.eq("toString() returns this", original.toString() == original, true);

        Check.section("3. Inspection");
        Check.eq("\"\".isEmpty()", "".isEmpty(), true);
        Check.eq("\"  \".isEmpty() / isBlank()", "  ".isEmpty() + "/" + "  ".isBlank(), "false/true");
        Check.eq("\"abc\".charAt(1)", "abc".charAt(1), 'b');
        Check.throwsEx("\"abc\".charAt(5)", StringIndexOutOfBoundsException.class, () -> "abc".charAt(5));
        Check.eq("\"abc\".chars().sum()", "abc".chars().sum(), 294);

        Check.section("4. Comparison");
        Check.eq("\"Java\".equalsIgnoreCase(\"JAVA\")", "Java".equalsIgnoreCase("JAVA"), true);
        Check.eq("\"apple\".compareTo(\"banana\") = 'a' - 'b'", "apple".compareTo("banana"), -1);
        Check.eq("\"ab\".compareTo(\"abcd\") = length difference", "ab".compareTo("abcd"), -2);
        Check.eq("\"Z\".compareTo(\"a\") (uppercase sorts first)", "Z".compareTo("a"), -7);
        Check.eq("compareToIgnoreCase", "Z".compareToIgnoreCase("a"), 25);
        Check.eq("contentEquals(StringBuilder)", "ab".contentEquals(new StringBuilder("ab")), true);
        Check.eq("regionMatches(true, 0, \"HELLO world\", 0, 5)", "hello".regionMatches(true, 0, "HELLO world", 0, 5), true);
        Check.eq("startsWith(\"ll\", 2)", "hello".startsWith("ll", 2), true);
        Check.eq("matches(\"\\\\d{3}\")", "123".matches("\\d{3}"), true);

        Check.section("5. Searching");
        String text = "banana";
        Check.eq("indexOf('a')", text.indexOf('a'), 1);
        Check.eq("indexOf('a', 2)", text.indexOf('a', 2), 3);
        Check.eq("lastIndexOf(\"an\")", text.lastIndexOf("an"), 3);
        Check.eq("indexOf(\"x\")", text.indexOf("x"), -1);
        Check.eq("contains(\"nan\")", text.contains("nan"), true);

        Check.section("6. Extraction and split");
        Check.eq("\"hello\".substring(1, 3) (end exclusive)", "hello".substring(1, 3), "el");
        Check.eq("\"hello\".substring(5)", "hello".substring(5), "");
        Check.eq("\"a,b,,\".split(\",\") drops trailing empties", Arrays.toString("a,b,,".split(",")), "[a, b]");
        Check.eq("\"a,b,,\".split(\",\", -1) keeps them", Arrays.toString("a,b,,".split(",", -1)), "[a, b, , ]");
        Check.eq("\",a\".split(\",\") keeps a LEADING empty", Arrays.toString(",a".split(",")), "[, a]");
        Check.eq("\"a.b.c\".split(\".\") (regex dot!)", "a.b.c".split(".").length, 0);
        Check.eq("\"a.b.c\".split(\"\\\\.\")", Arrays.toString("a.b.c".split("\\.")), "[a, b, c]");
        Check.eq("\"a1b22c\".split(\"\\\\d+\", 2)", Arrays.toString("a1b22c".split("\\d+", 2)), "[a, b22c]");
        Check.eq("\"l1\\nl2\\r\\nl3\".lines().count()", "l1\nl2\r\nl3".lines().count(), 3L);
        Check.eq("getBytes(UTF_8) length of \"é\"", "é".getBytes(StandardCharsets.UTF_8).length, 2);

        Check.section("7. Transformation");
        Check.eq("\"  hi  \".trim()", "  hi  ".trim(), "hi");
        Check.eq("strip() removes Unicode whitespace; trim() doesn't", "\u2003hi\u2003".strip() + "|" + "\u2003hi\u2003".trim().length(), "hi|4");
        Check.eq("stripLeading / stripTrailing", "[" + "  x  ".stripLeading() + "][" + "  x  ".stripTrailing() + "]", "[x  ][  x]");
        Check.eq("replace('a', 'o')", "banana".replace('a', 'o'), "bonono");
        Check.eq("replace(\"an\", \"AN\") (literal, all)", "banana".replace("an", "AN"), "bANANa");
        Check.eq("replaceAll(\"[aeiou]\", \"*\")", "banana".replaceAll("[aeiou]", "*"), "b*n*n*");
        Check.eq("replaceFirst(\"a\", \"A\")", "banana".replaceFirst("a", "A"), "bAnana");
        Check.eq("replace(\".\", \"!\") is literal", "a.b".replace(".", "!"), "a!b");
        Check.eq("replaceAll(\".\", \"!\") is regex", "a.b".replaceAll(".", "!"), "!!!");
        Check.eq("\"ab\".repeat(3)", "ab".repeat(3), "ababab");
        Check.eq("String.join(\"-\", \"a\", \"b\", \"c\")", String.join("-", "a", "b", "c"), "a-b-c");
        Check.eq("\"%s is %d\".formatted(\"x\", 5)", "%s is %d".formatted("x", 5), "x is 5");
        Check.eq("\"abc\".transform(s -> s + s.length())", "abc".transform(s -> s + s.length()), "abc3");
        Check.eq("\"a\\nb\".indent(2)", "a\nb".indent(2), "  a\n  b\n");
        Check.eq("\"tab\\\\there\".translateEscapes()", "tab\\there".translateEscapes(), "tab\there");
        Check.eq("Turkish-locale \"TITLE\".toLowerCase()", "TITLE".toLowerCase(Locale.forLanguageTag("tr")), "tıtle");
        Check.eq("Locale.ROOT for machine strings", "TITLE".toLowerCase(Locale.ROOT), "title");

        Check.section("8. valueOf and null");
        Check.eq("String.valueOf((Object) null)", String.valueOf((Object) null), "null");
        Check.throwsEx("String.valueOf((char[]) null)", NullPointerException.class, () -> String.valueOf((char[]) null));
        String n = null;
        Check.eq("null + \"a\"", n + "a", "nulla");
        Check.eq("String.valueOf(3.0)", String.valueOf(3.0), "3.0");

        Check.section("9. hashCode");
        Check.eq("\"Aa\".hashCode() == \"BB\".hashCode()", "Aa".hashCode() == "BB".hashCode(), true);
        Check.eq("\"abc\".hashCode() = 97*31² + 98*31 + 99", "abc".hashCode(), 97 * 31 * 31 + 98 * 31 + 99);
        Check.eq("\"\".hashCode()", "".hashCode(), 0);

        Check.section("10. StringBuilder");
        StringBuilder sb = new StringBuilder();
        Check.eq("default capacity", sb.capacity(), 16);
        sb.append("abcdefghijklmnopq");                    // 17 chars → grows
        Check.eq("capacity after 17 chars = 16*2+2", sb.capacity(), 34);
        Check.eq("new StringBuilder(\"hi\").capacity() = 2+16", new StringBuilder("hi").capacity(), 18);
        StringBuilder ops = new StringBuilder("Hello");
        ops.append(' ').append(42).append(true).insert(0, ">> ").reverse().reverse();
        Check.eq("append/insert/reverse chain", ops.toString(), ">> Hello 42true");
        ops.delete(0, 3).deleteCharAt(ops.length() - 1).replace(0, 5, "Hi").setCharAt(0, 'h');
        Check.eq("delete/deleteCharAt/replace/setCharAt", ops.toString(), "hi 42tru");
        ops.setLength(2);
        Check.eq("setLength(2) truncates", ops.toString(), "hi");
        Check.eq("StringBuilder.equals is identity", new StringBuilder("x").equals(new StringBuilder("x")), false);
        Check.eq("compare content with compareTo (JDK 11)", new StringBuilder("x").compareTo(new StringBuilder("x")), 0);
        Check.eq("append((String) null)", new StringBuilder().append((String) null).toString(), "null");
        Check.eq("reverse keeps surrogate pairs", new StringBuilder("a😀b").reverse().toString(), "b😀a");
        Check.eq("repeat (JDK 21)", new StringBuilder().repeat("ab", 2).repeat('-', 3).toString(), "abab---");

        Check.section("11. Text blocks");
        String json = """
            {
              "name": "Ravi",
              "age": 30
            }
            """;
        Check.eq("incidental indentation removed", json, "{\n  \"name\": \"Ravi\",\n  \"age\": 30\n}\n");
        String oneLine = """
            one \
            line""";
        Check.eq("backslash joins lines", oneLine, "one line");
        String spaces = """
            a\s
            b""";
        Check.eq("\\s keeps a trailing space", spaces, "a \nb");

        Check.section("12. Unicode");
        String emoji = "a😀b";
        Check.eq("length() counts UTF-16 units", emoji.length(), 4);
        Check.eq("codePointCount", emoji.codePointCount(0, emoji.length()), 3);
        Check.eq("Character.charCount(😀)", Character.charCount(emoji.codePointAt(1)), 2);
        Check.eq("codePoints as strings", emoji.codePoints().mapToObj(Character::toString).toList(), List.of("a", "😀", "b"));

        Check.section("13. Formatting");
        Check.eq("%05d", String.format("%05d", 42), "00042");
        Check.eq("%-5s|", String.format("%-5s|", "ab"), "ab   |");
        Check.eq("%,d (Locale.US)", String.format(Locale.US, "%,d", 1234567), "1,234,567");
        Check.eq("%.2f", String.format(Locale.ROOT, "%.2f", 3.14159), "3.14");
        Check.eq("%x %o %b %c", String.format("%x %o %b %c", 255, 8, null, 'z'), "ff 10 false z");
        Check.eq("%2$s %1$s (argument index)", String.format("%2$s %1$s", "world", "hello"), "hello world");

        Check.section("14. Regex");
        Pattern email = Pattern.compile("(?<user>\\w+)@(?<host>[\\w.]+)");
        Matcher m = email.matcher("mail ravi@x.com and anu@y.org");
        StringBuilder found = new StringBuilder();
        while (m.find()) found.append(m.group("user")).append(" at ").append(m.group("host")).append("; ");
        Check.eq("named groups with find()", found.toString(), "ravi at x.com; anu at y.org; ");
        Check.eq("replaceAll with group reference", "2024-12-20".replaceAll("(\\d+)-(\\d+)-(\\d+)", "$3/$2/$1"), "20/12/2024");
        Check.eq("word frequency with regex split + groupingBy",
                Arrays.stream("the cat and the hat".split("\\s+")).collect(Collectors.groupingBy(w -> w, java.util.TreeMap::new, Collectors.counting())).toString(),
                "{and=1, cat=1, hat=1, the=2}");
        Check.summary();
    }
}
