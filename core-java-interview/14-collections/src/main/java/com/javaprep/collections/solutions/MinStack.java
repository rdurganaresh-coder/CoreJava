package com.javaprep.collections.solutions;

import java.util.*;

/**
 * Min Stack — push, pop, top, getMin all O(1).
 * Idea: a second stack tracks the minimum at each level.
 */
public class MinStack {
    private final Deque<Integer> stack = new ArrayDeque<>();
    private final Deque<Integer> mins = new ArrayDeque<>();

    void push(int x) {
        stack.push(x);
        mins.push(mins.isEmpty() ? x : Math.min(x, mins.peek()));
    }
    int pop()    { mins.pop(); return stack.pop(); }
    int top()    { return stack.peek(); }
    int getMin() { return mins.peek(); }

    public static void main(String[] args) {
        MinStack s = new MinStack();
        s.push(5); s.push(2); s.push(7); s.push(1);
        System.out.println("min=" + s.getMin());            // 1
        s.pop();
        System.out.println("after pop min=" + s.getMin());  // 2
        System.out.println("top=" + s.top());               // 7
        s.pop(); s.pop();
        System.out.println("min=" + s.getMin());            // 5
    }
}
