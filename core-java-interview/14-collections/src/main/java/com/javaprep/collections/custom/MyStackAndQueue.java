package com.javaprep.collections.custom;

import java.util.*;

/**
 * Small but very frequently asked custom structures:
 *   1) ArrayStack            — array-backed stack with growth
 *   2) QueueUsingTwoStacks   — amortised O(1) queue (inbox / outbox)
 *   3) StackUsingOneQueue    — push O(n), pop O(1) by rotating
 *   4) CircularQueue         — fixed-size ring buffer (LeetCode 622)
 *   5) MyLinkedHashMapLRU    — HashMap + doubly linked list is in solutions/LRUCache.java
 *
 * Run: java MyStackAndQueue.java
 */
public class MyStackAndQueue {

    static final class ArrayStack<E> {
        private Object[] data = new Object[4];
        private int top;                                   // number of elements
        void push(E e) { if (top == data.length) data = Arrays.copyOf(data, top * 2); data[top++] = e; }
        @SuppressWarnings("unchecked") E pop() {
            if (top == 0) throw new EmptyStackException();
            E e = (E) data[--top]; data[top] = null; return e;
        }
        @SuppressWarnings("unchecked") E peek() { if (top == 0) throw new EmptyStackException(); return (E) data[top - 1]; }
        boolean isEmpty() { return top == 0; }
        int size() { return top; }
    }

    /** Each element is moved inbox→outbox at most once → amortised O(1). */
    static final class QueueUsingTwoStacks<E> {
        private final Deque<E> in = new ArrayDeque<>(), out = new ArrayDeque<>();
        void offer(E e) { in.push(e); }
        E poll() { shift(); return out.poll(); }
        E peek() { shift(); return out.peek(); }
        private void shift() { if (out.isEmpty()) while (!in.isEmpty()) out.push(in.pop()); }
        int size() { return in.size() + out.size(); }
    }

    static final class StackUsingOneQueue<E> {
        private final Queue<E> q = new ArrayDeque<>();
        void push(E e) { q.offer(e); for (int i = 0; i < q.size() - 1; i++) q.offer(q.poll()); }
        E pop() { return q.poll(); }
        E top() { return q.peek(); }
    }

    static final class CircularQueue {
        private final int[] a; private int head, count;
        CircularQueue(int k) { a = new int[k]; }
        boolean enQueue(int v) { if (count == a.length) return false; a[(head + count++) % a.length] = v; return true; }
        boolean deQueue() { if (count == 0) return false; head = (head + 1) % a.length; count--; return true; }
        int front() { return count == 0 ? -1 : a[head]; }
        int rear() { return count == 0 ? -1 : a[(head + count - 1) % a.length]; }
        boolean isFull() { return count == a.length; }
    }

    public static void main(String[] args) {
        ArrayStack<Integer> s = new ArrayStack<>();
        for (int i = 1; i <= 10; i++) s.push(i);
        StringBuilder sb = new StringBuilder();
        while (!s.isEmpty()) sb.append(s.pop()).append(' ');
        System.out.println("ArrayStack pop order:        " + sb);

        QueueUsingTwoStacks<Integer> q = new QueueUsingTwoStacks<>();
        q.offer(1); q.offer(2); q.offer(3);
        sb.setLength(0); sb.append(q.poll()).append(' ');
        q.offer(4);
        while (q.size() > 0) sb.append(q.poll()).append(' ');
        System.out.println("QueueUsingTwoStacks (FIFO):  " + sb);

        StackUsingOneQueue<String> st = new StackUsingOneQueue<>();
        st.push("a"); st.push("b"); st.push("c");
        System.out.println("StackUsingOneQueue pop:      " + st.pop() + " " + st.pop() + " " + st.pop());

        CircularQueue cq = new CircularQueue(3);
        System.out.println("CircularQueue enQueue x4:    " + cq.enQueue(1) + " " + cq.enQueue(2) + " " + cq.enQueue(3) + " " + cq.enQueue(4));
        System.out.println("rear=" + cq.rear() + " isFull=" + cq.isFull() + " deQueue=" + cq.deQueue() + " enQueue(4)=" + cq.enQueue(4) + " front=" + cq.front() + " rear=" + cq.rear());
    }
}
