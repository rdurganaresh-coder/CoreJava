package com.javaprep.collections.solutions;

import java.util.*;

/**
 * Valid Parentheses — "()[]{}" true, "(]" false, "([)]" false, "{[]}" true.
 * Idea: ArrayDeque as a stack; Map closing → opening. O(n).
 */
public class ValidParentheses {
    private static final Map<Character, Character> PAIRS = Map.of(')', '(', ']', '[', '}', '{');

    static boolean isValid(String s) {
        Deque<Character> stack = new ArrayDeque<>();
        for (char c : s.toCharArray()) {
            if (PAIRS.containsValue(c)) stack.push(c);                       // opening
            else if (stack.isEmpty() || stack.pop() != PAIRS.get(c)) return false;
        }
        return stack.isEmpty();
    }

    public static void main(String[] args) {
        for (String s : List.of("()[]{}", "(]", "([)]", "{[]}", "((", ""))
            System.out.printf("%-8s -> %b%n", "\"" + s + "\"", isValid(s));
    }
}
