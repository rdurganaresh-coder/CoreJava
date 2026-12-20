package com.javaprep.collections.demos;

import java.util.*;

/**
 * Queue, Deque, ArrayDeque, PriorityQueue (min/max heap, custom comparator).
 * Run: java QueueDequeDemo.java
 */
public class QueueDequeDemo {
    static void p(String label, Object value) { System.out.printf("%-36s %s%n", label, value); }

    record Task(String name, int priority) {}

    public static void main(String[] args) {
        System.out.println("===== Queue (ArrayDeque) - FIFO =====");
        Queue<String> q = new ArrayDeque<>();
        q.offer("A"); q.offer("B"); q.add("C");
        p("offer A,B / add C", q);
        p("peek()", q.peek());
        p("element()", q.element());
        p("poll()", q.poll() + " -> " + q);
        p("remove()", q.remove() + " -> " + q);
        q.clear();
        p("poll() on empty", q.poll());
        p("peek() on empty", q.peek());
        try { q.element(); } catch (NoSuchElementException e) { p("element() on empty", "NoSuchElementException"); }

        System.out.println("\n===== Deque (ArrayDeque) - both ends =====");
        Deque<Integer> dq = new ArrayDeque<>();
        dq.offerLast(2); dq.offerLast(3); dq.offerFirst(1); dq.addFirst(0); dq.addLast(4);
        p("after offers/adds", dq);
        p("peekFirst / peekLast", dq.peekFirst() + " / " + dq.peekLast());
        p("getFirst / getLast", dq.getFirst() + " / " + dq.getLast());
        p("pollFirst()", dq.pollFirst() + " -> " + dq);
        p("pollLast()", dq.pollLast() + " -> " + dq);
        p("removeFirst()", dq.removeFirst() + " -> " + dq);
        p("removeLast()", dq.removeLast() + " -> " + dq);
        dq.addAll(List.of(5, 2, 6, 2));
        dq.removeFirstOccurrence(2);    p("removeFirstOccurrence(2)", dq);
        dq.removeLastOccurrence(2);     p("removeLastOccurrence(2)", dq);
        StringBuilder sb = new StringBuilder();
        dq.descendingIterator().forEachRemaining(x -> sb.append(x).append(' '));
        p("descendingIterator()", sb);
        try { dq.add(null); } catch (NullPointerException e) { p("add(null)", "NullPointerException (no nulls)"); }

        System.out.println("\n===== Deque as Stack =====");
        Deque<String> stack = new ArrayDeque<>();
        stack.push("x"); stack.push("y"); stack.push("z");
        p("push x,y,z", stack);
        p("peek()", stack.peek());
        p("pop()", stack.pop() + " -> " + stack);

        System.out.println("\n===== PriorityQueue - min-heap =====");
        PriorityQueue<Integer> min = new PriorityQueue<>();
        for (int x : new int[]{40, 10, 30, 5, 20}) min.offer(x);
        p("toString (heap array!)", min);
        p("peek() = minimum", min.peek());
        p("contains(30)", min.contains(30));
        p("remove(30) (O(n))", min.remove(30) + " -> " + min);
        StringBuilder order = new StringBuilder();
        while (!min.isEmpty()) order.append(min.poll()).append(' ');
        p("poll() repeatedly (sorted)", order);

        System.out.println("\n===== PriorityQueue - max-heap =====");
        PriorityQueue<Integer> max = new PriorityQueue<>(Comparator.reverseOrder());
        max.addAll(List.of(40, 10, 30, 5, 20));
        p("peek() = maximum", max.peek());
        p("poll()", max.poll() + " -> next " + max.peek());

        System.out.println("\n===== PriorityQueue - custom objects =====");
        PriorityQueue<Task> tasks = new PriorityQueue<>(
                Comparator.comparingInt(Task::priority).thenComparing(Task::name));
        tasks.add(new Task("email", 3));
        tasks.add(new Task("bugfix", 1));
        tasks.add(new Task("deploy", 1));
        tasks.add(new Task("lunch", 5));
        while (!tasks.isEmpty()) p("poll()", tasks.poll());

        System.out.println("\n===== Heapify from collection: O(n) =====");
        PriorityQueue<Integer> fromList = new PriorityQueue<>(List.of(9, 4, 7, 1));
        p("new PriorityQueue<>(list).peek()", fromList.peek());
        p("comparator()", fromList.comparator());

        System.out.println("\n===== BFS on grid with ArrayDeque =====");
        int[][] grid = {{0, 0, 1}, {1, 0, 1}, {1, 0, 0}};
        p("shortest path (0,0)->(2,2)", bfs(grid) + " steps");
    }

    static int bfs(int[][] g) {
        int n = g.length, m = g[0].length;
        boolean[][] seen = new boolean[n][m];
        Queue<int[]> q = new ArrayDeque<>();
        q.offer(new int[]{0, 0, 0});
        seen[0][0] = true;
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        while (!q.isEmpty()) {
            int[] cur = q.poll();
            if (cur[0] == n - 1 && cur[1] == m - 1) return cur[2];
            for (int[] d : dirs) {
                int r = cur[0] + d[0], c = cur[1] + d[1];
                if (r >= 0 && c >= 0 && r < n && c < m && g[r][c] == 0 && !seen[r][c]) {
                    seen[r][c] = true;
                    q.offer(new int[]{r, c, cur[2] + 1});
                }
            }
        }
        return -1;
    }
}
