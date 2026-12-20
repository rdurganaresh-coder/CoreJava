package com.javaprep.concurrency.custom;

import java.lang.ref.WeakReference;
import java.util.*;
import java.util.function.Supplier;

/**
 * MyThreadLocal — the real ThreadLocal design:
 *   • the MAP lives in the Thread (here: MyThread.locals), the ThreadLocal object is only a KEY
 *   • ThreadLocalMap = OPEN ADDRESSING with LINEAR PROBING (no chaining), power-of-two table
 *   • each ThreadLocal's hash = previous + 0x61c88647 (golden ratio) → consecutive keys spread perfectly
 *   • Entry extends WeakReference<MyThreadLocal>: KEY is weak, VALUE is strong
 *   • expungeStaleEntry(): when a key was GC'd, null the value and re-hash the following run of entries
 *   • resize at 2/3 load (after cleaning stale entries first)
 * Run: java MyThreadLocal.java
 */
public class MyThreadLocal<T> {
    private static int nextHashCode = 0;
    private static final int HASH_INCREMENT = 0x61c88647;
    private static synchronized int nextHash() { int h = nextHashCode; nextHashCode += HASH_INCREMENT; return h; }

    final int threadLocalHashCode = nextHash();
    private final Supplier<? extends T> initial;

    MyThreadLocal(Supplier<? extends T> initial) { this.initial = initial; }
    static <S> MyThreadLocal<S> withInitial(Supplier<? extends S> s) { return new MyThreadLocal<>(s); }

    /** Threads that carry their own map (java.lang.Thread has the field `threadLocals`). */
    static class MyThread extends Thread {
        Map locals;
        MyThread(Runnable r, String name) { super(r, name); }
    }
    private static MyThread current() {
        if (Thread.currentThread() instanceof MyThread t) return t;
        throw new IllegalStateException("demo: run inside a MyThread");
    }

    @SuppressWarnings("unchecked")
    public T get() {
        MyThread t = current();
        if (t.locals != null) { Map.Entry e = t.locals.getEntry(this); if (e != null) return (T) e.value; }
        T v = initial == null ? null : initial.get();
        set(v);
        return v;
    }
    public void set(T value) { MyThread t = current(); if (t.locals == null) t.locals = new Map(); t.locals.set(this, value); }
    public void remove() { MyThread t = current(); if (t.locals != null) t.locals.remove(this); }

    // ================================================================ the ThreadLocalMap
    static final class Map {
        static final class Entry extends WeakReference<MyThreadLocal<?>> {
            Object value;
            Entry(MyThreadLocal<?> k, Object v) { super(k); value = v; }
        }
        Entry[] table = new Entry[16];
        int size, threshold = 16 * 2 / 3;
        int expunged;                                                     // statistics for the demo

        private static int nextIndex(int i, int len) { return (i + 1 < len) ? i + 1 : 0; }

        Entry getEntry(MyThreadLocal<?> key) {
            int i = key.threadLocalHashCode & (table.length - 1);
            Entry e = table[i];
            while (e != null) {                                           // linear probe until an empty slot
                MyThreadLocal<?> k = e.get();
                if (k == key) return e;
                if (k == null) expungeStaleEntry(i); else i = nextIndex(i, table.length);
                e = table[i];
            }
            return null;
        }

        void set(MyThreadLocal<?> key, Object value) {
            Entry[] tab = table;
            int len = tab.length, i = key.threadLocalHashCode & (len - 1);
            for (Entry e = tab[i]; e != null; e = tab[i = nextIndex(i, len)]) {
                MyThreadLocal<?> k = e.get();
                if (k == key) { e.value = value; return; }
                if (k == null) { e.clear(); e.value = null; tab[i] = new Entry(key, value); return; }   // reuse a stale slot (JDK: replaceStaleEntry)
            }
            tab[i] = new Entry(key, value);
            int sz = ++size;
            if (!cleanSomeSlots(i, sz) && sz >= threshold) rehash();
        }

        /** JDK heuristic: scan log2(n) slots after i; each stale entry found resets the budget to the table length. */
        boolean cleanSomeSlots(int i, int n) {
            boolean removed = false;
            int len = table.length;
            do {
                i = nextIndex(i, len);
                Entry e = table[i];
                if (e != null && e.get() == null) { n = len; removed = true; i = expungeStaleEntry(i); }
            } while ((n >>>= 1) != 0);
            return removed;
        }

        void remove(MyThreadLocal<?> key) {
            int i = key.threadLocalHashCode & (table.length - 1);
            for (Entry e = table[i]; e != null; e = table[i = nextIndex(i, table.length)]) {
                if (e.get() == key) { e.clear(); expungeStaleEntry(i); return; }
            }
        }

        /** Remove the stale entry at staleSlot, then re-insert every following entry until an empty slot (keeps probing valid). */
        int expungeStaleEntry(int staleSlot) {
            Entry[] tab = table;
            int len = tab.length;
            tab[staleSlot].value = null;                                  // ← releases the strongly-held VALUE
            tab[staleSlot] = null;
            size--; expunged++;
            int i;
            Entry e;
            for (i = nextIndex(staleSlot, len); (e = tab[i]) != null; i = nextIndex(i, len)) {
                MyThreadLocal<?> k = e.get();
                if (k == null) { e.value = null; tab[i] = null; size--; expunged++; }
                else {
                    int h = k.threadLocalHashCode & (len - 1);
                    if (h != i) { tab[i] = null; while (tab[h] != null) h = nextIndex(h, len); tab[h] = e; }   // move closer to home
                }
            }
            return i;
        }
        private void rehash() {
            for (int j = 0; j < table.length; j++) { Entry e = table[j]; if (e != null && e.get() == null) expungeStaleEntry(j); }
            if (size >= threshold - threshold / 4) resize();
        }
        private void resize() {
            Entry[] old = table, nt = new Entry[old.length * 2];
            int count = 0;
            for (Entry e : old) {
                if (e == null) continue;
                MyThreadLocal<?> k = e.get();
                if (k == null) { e.value = null; continue; }
                int h = k.threadLocalHashCode & (nt.length - 1);
                while (nt[h] != null) h = nextIndex(h, nt.length);
                nt[h] = e; count++;
            }
            table = nt; size = count; threshold = nt.length * 2 / 3;
        }
        int staleEntries() { int n = 0; for (Entry e : table) if (e != null && e.get() == null) n++; return n; }
        String layout() { StringBuilder sb = new StringBuilder(); for (Entry e : table) sb.append(e == null ? "." : e.get() == null ? "x" : "E"); return sb.toString(); }
    }

    // ================================================================ demo
    public static void main(String[] args) throws Exception {
        MyThreadLocal<String> user = new MyThreadLocal<>(null);
        MyThreadLocal<Integer> counter = withInitial(() -> 0);
        List<String> out = Collections.synchronizedList(new ArrayList<>());
        Thread[] ts = new Thread[3];
        for (int i = 0; i < 3; i++) {
            final int n = i + 1;
            ts[i] = new MyThread(() -> {
                user.set("user-" + n);
                for (int k = 0; k < n * 5; k++) counter.set(counter.get() + 1);
                out.add(Thread.currentThread().getName() + ": user=" + user.get() + " counter=" + counter.get());
            }, "T" + n);
            ts[i].start();
        }
        for (Thread t : ts) t.join();
        Collections.sort(out);
        out.forEach(s -> System.out.println("  " + s));

        Thread demo = new MyThread(() -> {
            System.out.println("── Open addressing + golden-ratio hashing ──");
            List<MyThreadLocal<Integer>> many = new ArrayList<>();
            for (int i = 0; i < 10; i++) { MyThreadLocal<Integer> tl = new MyThreadLocal<>(null); tl.set(i); many.add(tl); }
            Map m = ((MyThread) Thread.currentThread()).locals;
            System.out.println("  table (" + m.table.length + " slots, E=entry): " + m.layout() + "   values all correct: " + ok(many.stream().allMatch(tl -> tl.get() == many.indexOf(tl))));

            System.out.println("── Weak keys: drop references to 5 ThreadLocals and GC ──");
            for (int i = 0; i < 5; i++) many.set(i, null);
            for (int k = 0; k < 10 && m.staleEntries() < 5; k++) { System.gc(); try { Thread.sleep(50); } catch (InterruptedException ignored) { } }
            System.out.println("  after GC: " + m.layout() + "  (x = stale: key collected, VALUE STILL HELD → the leak)");
            for (int i = 5; i < 10; i++) many.get(i).get();                // lookups expunge stale entries on the way
            MyThreadLocal<String> fresh = new MyThreadLocal<>(null); fresh.set("new");
            System.out.println("  after set() (cleanSomeSlots runs): " + m.layout() + "  expunged=" + m.expunged + " " + ok(m.expunged > 0));
            System.out.println("  → only the scanned slots are cleaned; stale values linger until probed: ALWAYS call remove()");

            System.out.println("── Growth: 100 ThreadLocals in one thread ──");
            List<MyThreadLocal<Integer>> lots = new ArrayList<>();
            for (int i = 0; i < 100; i++) { MyThreadLocal<Integer> tl = new MyThreadLocal<>(null); tl.set(i * i); lots.add(tl); }
            boolean all = true;
            for (int i = 0; i < 100; i++) all &= lots.get(i).get() == i * i;
            System.out.println("  table grew to " + m.table.length + " slots (resize at 2/3), all 100 values correct " + ok(all));
            lots.get(7).remove();
            System.out.println("  remove() → get() returns " + lots.get(7).get() + " " + ok(lots.get(7).get() == null));
        }, "demo");
        demo.start(); demo.join();
        if (failures > 0) throw new AssertionError();
    }
    static int failures;
    static String ok(boolean b) { if (!b) failures++; return b ? "✔" : "✘"; }
}
