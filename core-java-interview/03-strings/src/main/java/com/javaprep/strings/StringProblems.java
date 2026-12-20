package com.javaprep.strings;

import com.javaprep.common.Check;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The string coding questions asked most often, each with the optimal approach and its complexity. */
public final class StringProblems {
    private StringProblems() { }

    /** O(n): two pointers. */
    public static String reverse(String s) {
        char[] c = s.toCharArray();
        for (int i = 0, j = c.length - 1; i < j; i++, j--) { char t = c[i]; c[i] = c[j]; c[j] = t; }
        return new String(c);
    }

    /** O(n): skip non-alphanumerics, compare case-insensitively ("A man, a plan, a canal: Panama"). */
    public static boolean isPalindrome(String s) {
        int i = 0, j = s.length() - 1;
        while (i < j) {
            if (!Character.isLetterOrDigit(s.charAt(i))) i++;
            else if (!Character.isLetterOrDigit(s.charAt(j))) j--;
            else if (Character.toLowerCase(s.charAt(i++)) != Character.toLowerCase(s.charAt(j--))) return false;
        }
        return true;
    }

    /** O(n): counting array for lowercase a–z. */
    public static boolean isAnagram(String a, String b) {
        if (a.length() != b.length()) return false;
        int[] count = new int[26];
        for (int i = 0; i < a.length(); i++) { count[a.charAt(i) - 'a']++; count[b.charAt(i) - 'a']--; }
        for (int c : count) if (c != 0) return false;
        return true;
    }

    /** O(n): LinkedHashMap keeps insertion order. Returns '_' if none. */
    public static char firstNonRepeating(String s) {
        Map<Character, Long> freq = s.chars().mapToObj(c -> (char) c)
                .collect(Collectors.groupingBy(Function.identity(), LinkedHashMap::new, Collectors.counting()));
        return freq.entrySet().stream().filter(e -> e.getValue() == 1).map(Map.Entry::getKey).findFirst().orElse('_');
    }

    /** "aaabbc" → "a3b2c1"; returns the original if not shorter. */
    public static String compress(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); ) {
            int j = i;
            while (j < s.length() && s.charAt(j) == s.charAt(i)) j++;
            sb.append(s.charAt(i)).append(j - i);
            i = j;
        }
        return sb.length() < s.length() ? sb.toString() : s;
    }

    /** Sliding window, O(n): longest substring without repeating characters. */
    public static int longestUniqueSubstring(String s) {
        Map<Character, Integer> last = new HashMap<>();
        int best = 0;
        for (int left = 0, right = 0; right < s.length(); right++) {
            Integer prev = last.put(s.charAt(right), right);
            if (prev != null && prev >= left) left = prev + 1;
            best = Math.max(best, right - left + 1);
        }
        return best;
    }

    /** Reverse the order of words, collapsing whitespace: "  the sky  is blue " → "blue is sky the". */
    public static String reverseWords(String s) {
        String[] words = s.strip().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = words.length - 1; i >= 0; i--) sb.append(words[i]).append(i > 0 ? " " : "");
        return sb.toString();
    }

    /** Count vowels and consonants with a stream. */
    public static Map<Boolean, Long> vowelsVsConsonants(String s) {
        return s.toLowerCase().chars().filter(Character::isLetter)
                .boxed().collect(Collectors.partitioningBy(c -> "aeiou".indexOf(c) >= 0, Collectors.counting()));
    }

    /** All permutations (n! results), via backtracking. */
    public static Set<String> permutations(String s) {
        Set<String> out = new HashSet<>();
        permute("", s, out);
        return out;
    }

    private static void permute(String prefix, String rest, Set<String> out) {
        if (rest.isEmpty()) { out.add(prefix); return; }
        for (int i = 0; i < rest.length(); i++)
            permute(prefix + rest.charAt(i), rest.substring(0, i) + rest.substring(i + 1), out);
    }

    /** Is b a rotation of a? "waterbottle" / "erbottlewat" → check b in a+a. */
    public static boolean isRotation(String a, String b) {
        return a.length() == b.length() && (a + a).contains(b);
    }

    /** Longest palindromic substring, expand around centre O(n²). */
    public static String longestPalindrome(String s) {
        int start = 0, len = 0;
        for (int c = 0; c < s.length(); c++) {
            for (int odd = 0; odd < 2; odd++) {
                int l = c, r = c + odd;
                while (l >= 0 && r < s.length() && s.charAt(l) == s.charAt(r)) { l--; r++; }
                if (r - l - 1 > len) { len = r - l - 1; start = l + 1; }
            }
        }
        return s.substring(start, start + len);
    }

    /** String to int without Integer.parseInt (atoi), with overflow clamping. */
    public static int atoi(String s) {
        int i = 0, sign = 1;
        long result = 0;
        s = s.strip();
        if (s.isEmpty()) return 0;
        if (s.charAt(0) == '-' || s.charAt(0) == '+') sign = s.charAt(i++) == '-' ? -1 : 1;
        while (i < s.length() && Character.isDigit(s.charAt(i))) {
            result = result * 10 + (s.charAt(i++) - '0');
            if (result * sign > Integer.MAX_VALUE) return Integer.MAX_VALUE;
            if (result * sign < Integer.MIN_VALUE) return Integer.MIN_VALUE;
        }
        return (int) (result * sign);
    }

    public static void main(String[] args) {
        Check.section("String coding problems");
        Check.eq("reverse(\"hello\")", reverse("hello"), "olleh");
        Check.eq("isPalindrome(\"A man, a plan, a canal: Panama\")", isPalindrome("A man, a plan, a canal: Panama"), true);
        Check.eq("isPalindrome(\"race a car\")", isPalindrome("race a car"), false);
        Check.eq("isAnagram(\"listen\", \"silent\")", isAnagram("listen", "silent"), true);
        Check.eq("firstNonRepeating(\"swiss\")", firstNonRepeating("swiss"), 'w');
        Check.eq("firstNonRepeating(\"aabb\")", firstNonRepeating("aabb"), '_');
        Check.eq("compress(\"aaabbbbcc\")", compress("aaabbbbcc"), "a3b4c2");
        Check.eq("compress(\"abc\") (not shorter)", compress("abc"), "abc");
        Check.eq("longestUniqueSubstring(\"abcabcbb\")", longestUniqueSubstring("abcabcbb"), 3);
        Check.eq("longestUniqueSubstring(\"pwwkew\")", longestUniqueSubstring("pwwkew"), 3);
        Check.eq("reverseWords", reverseWords("  the sky  is blue "), "blue is sky the");
        Check.eq("vowels vs consonants of \"Hello World\"", vowelsVsConsonants("Hello World"), Map.of(true, 3L, false, 7L));
        Check.eq("permutations(\"abc\") count", permutations("abc").size(), 6);
        Check.eq("isRotation(\"waterbottle\", \"erbottlewat\")", isRotation("waterbottle", "erbottlewat"), true);
        Check.eq("longestPalindrome(\"babad\")", longestPalindrome("babad"), "bab");
        Check.eq("longestPalindrome(\"cbbd\")", longestPalindrome("cbbd"), "bb");
        Check.eq("atoi(\"  -42abc\")", atoi("  -42abc"), -42);
        Check.eq("atoi(\"99999999999\") clamps", atoi("99999999999"), Integer.MAX_VALUE);
        char[] sorted = "dcba".toCharArray();
        Arrays.sort(sorted);
        Check.eq("sort characters", new String(sorted), "abcd");
        Check.summary();
    }
}
