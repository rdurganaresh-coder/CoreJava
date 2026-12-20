package com.javaprep.collections.solutions;

import java.util.*;

/**
 * LRU Cache with O(1) get/put — two implementations.
 *
 *  1) LinkedHashMap(accessOrder = true) + removeEldestEntry   (what you'd use in real code)
 *  2) HashMap<key, Node> + hand-written doubly linked list      (what interviewers expect)
 *
 *     head <-> [MRU] <-> ... <-> [LRU] <-> tail     (head/tail are dummy sentinels)
 *     get: move node to front.   put: insert at front; if over capacity remove tail.prev
 */
public class LRUCache {

    // ---------- 1) LinkedHashMap ----------
    static class LRUWithLinkedHashMap<K, V> extends LinkedHashMap<K, V> {
        private final int capacity;
        LRUWithLinkedHashMap(int capacity) { super(capacity, 0.75f, true); this.capacity = capacity; }
        @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) { return size() > capacity; }
    }

    // ---------- 2) HashMap + doubly linked list ----------
    static class LRU {
        private static class Node { int key, val; Node prev, next; Node(int k, int v) { key = k; val = v; } }
        private final Map<Integer, Node> map = new HashMap<>();
        private final Node head = new Node(0, 0), tail = new Node(0, 0);
        private final int capacity;

        LRU(int capacity) { this.capacity = capacity; head.next = tail; tail.prev = head; }

        int get(int key) {
            Node n = map.get(key);
            if (n == null) return -1;
            unlink(n); addFront(n);
            return n.val;
        }

        void put(int key, int value) {
            Node n = map.get(key);
            if (n != null) { n.val = value; unlink(n); addFront(n); return; }
            if (map.size() == capacity) {
                Node lru = tail.prev;
                unlink(lru);
                map.remove(lru.key);
            }
            n = new Node(key, value);
            map.put(key, n);
            addFront(n);
        }

        private void unlink(Node n) { n.prev.next = n.next; n.next.prev = n.prev; }
        private void addFront(Node n) { n.next = head.next; n.prev = head; head.next.prev = n; head.next = n; }

        @Override public String toString() {
            StringBuilder sb = new StringBuilder("[MRU ");
            for (Node n = head.next; n != tail; n = n.next) sb.append(n.key).append('=').append(n.val).append(' ');
            return sb.append("LRU]").toString();
        }
    }

    public static void main(String[] args) {
        LRUWithLinkedHashMap<Integer, String> c1 = new LRUWithLinkedHashMap<>(2);
        c1.put(1, "one"); c1.put(2, "two"); c1.get(1); c1.put(3, "three");
        System.out.println("LinkedHashMap LRU: " + c1);   // {1=one, 3=three}

        LRU c2 = new LRU(2);
        c2.put(1, 1); c2.put(2, 2);
        System.out.println("get(1) = " + c2.get(1) + "  " + c2);  // 1
        c2.put(3, 3);                                              // evicts 2
        System.out.println("get(2) = " + c2.get(2) + "  " + c2);  // -1
        c2.put(4, 4);                                              // evicts 1
        System.out.println("get(1) = " + c2.get(1));              // -1
        System.out.println("get(3) = " + c2.get(3));              // 3
        System.out.println("get(4) = " + c2.get(4) + "  " + c2);  // 4
    }
}
