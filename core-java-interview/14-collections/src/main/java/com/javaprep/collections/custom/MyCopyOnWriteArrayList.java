package com.javaprep.collections.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

/**
 * MyCopyOnWriteArrayList — readers never lock; every write copies the array.
 *
 *   private volatile Object[] array;     ← volatile publish = happens-before for readers
 *   write: lock → copy → modify copy → array = copy → unlock
 *   read : just read `array` (one volatile read)
 *   iterator: holds the array reference it started with → SNAPSHOT, never throws CME
 *
 * Run: java MyCopyOnWriteArrayList.java
 */
public class MyCopyOnWriteArrayList<E> implements Iterable<E> {
    private final ReentrantLock lock = new ReentrantLock();
    private volatile Object[] array = new Object[0];

    @SuppressWarnings("unchecked")
    public E get(int i) { return (E) array[i]; }
    public int size() { return array.length; }

    public boolean add(E e) {
        lock.lock();
        try {
            Object[] old = array;
            Object[] copy = Arrays.copyOf(old, old.length + 1);
            copy[old.length] = e;
            array = copy;                      // publish
            return true;
        } finally { lock.unlock(); }
    }

    public boolean addIfAbsent(E e) {
        lock.lock();
        try {
            for (Object o : array) if (Objects.equals(o, e)) return false;
            return add(e);                     // ReentrantLock → re-entry is fine
        } finally { lock.unlock(); }
    }

    public E set(int index, E e) {
        lock.lock();
        try {
            Object[] copy = array.clone();
            @SuppressWarnings("unchecked") E old = (E) copy[index];
            copy[index] = e;
            array = copy;
            return old;
        } finally { lock.unlock(); }
    }

    public E remove(int index) {
        lock.lock();
        try {
            Object[] old = array;
            @SuppressWarnings("unchecked") E removed = (E) old[index];
            Object[] copy = new Object[old.length - 1];
            System.arraycopy(old, 0, copy, 0, index);
            System.arraycopy(old, index + 1, copy, index, old.length - index - 1);
            array = copy;
            return removed;
        } finally { lock.unlock(); }
    }

    @Override public Iterator<E> iterator() {
        final Object[] snapshot = array;
        return new Iterator<>() {
            int i;
            public boolean hasNext() { return i < snapshot.length; }
            @SuppressWarnings("unchecked") public E next() {
                if (i >= snapshot.length) throw new NoSuchElementException();
                return (E) snapshot[i++];
            }
            // remove() not supported — matches the JDK
        };
    }

    @Override public String toString() { return Arrays.toString(array); }

    public static void main(String[] args) throws Exception {
        MyCopyOnWriteArrayList<String> list = new MyCopyOnWriteArrayList<>();
        list.add("L1"); list.add("L2");
        for (String s : list) list.add(s + "-new");          // modify during iteration
        System.out.println("add during iteration (snapshot, no CME): " + list);
        System.out.println("addIfAbsent(L1) " + list.addIfAbsent("L1") + ", addIfAbsent(L9) " + list.addIfAbsent("L9"));
        try { list.iterator().remove(); } catch (UnsupportedOperationException e) { System.out.println("iterator.remove() → UnsupportedOperationException ✔"); }

        // concurrent readers + writers
        MyCopyOnWriteArrayList<Integer> nums = new MyCopyOnWriteArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<?>> fs = new ArrayList<>();
        for (int w = 0; w < 2; w++) fs.add(pool.submit(() -> { for (int i = 0; i < 2_000; i++) nums.add(i); return null; }));
        for (int rd = 0; rd < 4; rd++) fs.add(pool.submit(() -> {
            long iterations = 0;
            for (int k = 0; k < 200; k++) for (Integer ignored : nums) iterations++;   // never throws
            return iterations;
        }));
        for (Future<?> f : fs) f.get();
        pool.shutdown();
        System.out.println("2 writers x 2000 adds with 4 concurrent readers → size " + nums.size() + (nums.size() == 4000 ? " ✔" : " ✘"));
    }
}
