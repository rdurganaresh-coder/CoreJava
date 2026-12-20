package com.javaprep.collections.demos;

import java.util.*;

/**
 * Vector (legacy methods) and Stack, compared with ArrayDeque.
 * Run: java VectorStackDemo.java
 */
public class VectorStackDemo {
    static void p(String label, Object value) { System.out.printf("%-34s %s%n", label, value); }

    public static void main(String[] args) {
        System.out.println("===== Vector =====");
        Vector<String> v = new Vector<>(3, 2);          // capacity 3, grows by 2
        v.addElement("A"); v.addElement("B"); v.addElement("C");
        p("addElement x3, capacity()", v + " cap=" + v.capacity());
        v.add("D");
        p("add(D) -> capacity()", v + " cap=" + v.capacity());
        v.insertElementAt("X", 1);                      p("insertElementAt(X,1)", v);
        p("elementAt(1)", v.elementAt(1));
        v.setElementAt("Y", 1);                          p("setElementAt(Y,1)", v);
        p("firstElement / lastElement", v.firstElement() + " / " + v.lastElement());
        v.removeElement("Y");                            p("removeElement(Y)", v);
        v.removeElementAt(0);                            p("removeElementAt(0)", v);
        p("indexOf(D, 0)", v.indexOf("D", 0));

        Enumeration<String> en = v.elements();
        StringBuilder sb = new StringBuilder();
        while (en.hasMoreElements()) sb.append(en.nextElement());
        p("elements() Enumeration", sb);

        v.setSize(5);                                    p("setSize(5) pads nulls", v);
        String[] arr = new String[v.size()];
        v.copyInto(arr);                                 p("copyInto(array)", Arrays.toString(arr));
        v.removeAllElements();                           p("removeAllElements()", v);

        Vector<Integer> def = new Vector<>();
        for (int i = 0; i < 11; i++) def.add(i);
        p("default growth 10 -> ?", "cap=" + def.capacity() + " (doubles)");

        System.out.println("\n===== Stack =====");
        Stack<Integer> st = new Stack<>();
        p("push(10) returns", st.push(10));
        st.push(20); st.push(30);
        p("stack (bottom->top)", st);
        p("peek()", st.peek());
        p("search(10) 1-based from top", st.search(10));
        p("search(99)", st.search(99));
        p("pop()", st.pop() + " -> " + st);
        p("empty()", st.empty());
        st.pop(); st.pop();
        try { st.pop(); } catch (EmptyStackException e) { p("pop() on empty", "EmptyStackException"); }

        System.out.println("\n===== Preferred: ArrayDeque as stack =====");
        Deque<Integer> dq = new ArrayDeque<>();
        dq.push(10); dq.push(20); dq.push(30);
        p("push x3 (top first)", dq);
        p("pop()", dq.pop());
        p("peek()", dq.peek());
        p("pop on empty?", "use pollFirst() -> null instead of exception");
    }
}
