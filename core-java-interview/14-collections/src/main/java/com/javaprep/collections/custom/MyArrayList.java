package com.javaprep.collections.custom;

import java.util.*;
import java.util.function.*;

/**
 * MyArrayList — a from-scratch java.util.ArrayList with the modern (Java 8 → 21) internals:
 *
 *   Java 7/8  two different empty arrays:  new ArrayList<>()  → grows to 10 on first add
 *                                          new ArrayList<>(0) → grows 1, 2, 3, 4, 6, 9 …
 *   Java 11+  overflow-safe growth         ArraysSupport.newLength(old, minGrowth, old >> 1), soft max = MAX_VALUE - 8
 *   Java 8    removeIf in ONE pass         mark matching indexes in a long[] bitmap, then compact once — O(n)
 *   Java 8    replaceAll / sort / forEach  with ConcurrentModificationException checks; sort() bumps modCount
 *   Java 21   SequencedCollection          addFirst, addLast, getFirst, getLast, removeFirst, removeLast, reversed()
 *             reversed() is a VIEW: writes go through to this list
 *   Always    modCount + fail-fast Iterator, null-out removed slots (no memory leak)
 *
 * Run: java MyArrayList.java   (differential test against java.util.ArrayList)
 */
public class MyArrayList<E> implements Iterable<E> {
    private static final int DEFAULT_CAPACITY = 10;
    private static final Object[] EMPTY_ELEMENTDATA = {};                    // new MyArrayList<>(0)
    private static final Object[] DEFAULTCAPACITY_EMPTY_ELEMENTDATA = {};     // new MyArrayList<>()
    static final int SOFT_MAX_ARRAY_LENGTH = Integer.MAX_VALUE - 8;          // some VMs reserve header words

    Object[] elementData;
    private int size;
    int modCount;

    public MyArrayList() { elementData = DEFAULTCAPACITY_EMPTY_ELEMENTDATA; }
    public MyArrayList(int initialCapacity) {
        if (initialCapacity > 0) elementData = new Object[initialCapacity];
        else if (initialCapacity == 0) elementData = EMPTY_ELEMENTDATA;
        else throw new IllegalArgumentException("Illegal Capacity: " + initialCapacity);
    }

    // ================================================================ growth (Java 11+ ArraysSupport.newLength)
    static int newLength(int oldLength, int minGrowth, int prefGrowth) {
        int prefLength = oldLength + Math.max(minGrowth, prefGrowth);       // may overflow → negative
        if (0 < prefLength && prefLength <= SOFT_MAX_ARRAY_LENGTH) return prefLength;
        int minLength = oldLength + minGrowth;                               // "huge length" path
        if (minLength < 0) throw new OutOfMemoryError("Required array length " + oldLength + " + " + minGrowth + " is too large");
        return Math.max(minLength, SOFT_MAX_ARRAY_LENGTH);
    }

    private Object[] grow(int minCapacity) {
        int oldCapacity = elementData.length;
        if (oldCapacity > 0 || elementData != DEFAULTCAPACITY_EMPTY_ELEMENTDATA) {
            int newCapacity = newLength(oldCapacity, minCapacity - oldCapacity, oldCapacity >> 1);
            return elementData = Arrays.copyOf(elementData, newCapacity);
        }
        return elementData = new Object[Math.max(DEFAULT_CAPACITY, minCapacity)];
    }
    public void ensureCapacity(int minCapacity) {
        if (minCapacity > elementData.length && !(elementData == DEFAULTCAPACITY_EMPTY_ELEMENTDATA && minCapacity <= DEFAULT_CAPACITY)) {
            modCount++; grow(minCapacity);
        }
    }
    public void trimToSize() {
        modCount++;
        if (size < elementData.length) elementData = (size == 0) ? EMPTY_ELEMENTDATA : Arrays.copyOf(elementData, size);
    }
    int capacity() { return elementData.length; }

    // ================================================================ add
    public boolean add(E e) {
        modCount++;
        if (size == elementData.length) grow(size + 1);
        elementData[size++] = e;
        return true;
    }
    public void add(int index, E e) {
        if (index < 0 || index > size) throw new IndexOutOfBoundsException("Index: " + index + ", Size: " + size);
        modCount++;
        if (size == elementData.length) grow(size + 1);
        System.arraycopy(elementData, index, elementData, index + 1, size - index);
        elementData[index] = e;
        size++;
    }
    public boolean addAll(Collection<? extends E> c) {
        Object[] a = c.toArray();
        modCount++;
        if (a.length == 0) return false;
        if (a.length > elementData.length - size) grow(size + a.length);    // ONE grow for the whole batch
        System.arraycopy(a, 0, elementData, size, a.length);
        size += a.length;
        return true;
    }

    // ================================================================ read / update
    @SuppressWarnings("unchecked") E elementAt(int i) { return (E) elementData[i]; }
    public E get(int index) { Objects.checkIndex(index, size); return elementAt(index); }
    public E set(int index, E e) { Objects.checkIndex(index, size); E old = elementAt(index); elementData[index] = e; return old; }
    public int indexOf(Object o) { for (int i = 0; i < size; i++) if (Objects.equals(o, elementData[i])) return i; return -1; }
    public int lastIndexOf(Object o) { for (int i = size - 1; i >= 0; i--) if (Objects.equals(o, elementData[i])) return i; return -1; }
    public boolean contains(Object o) { return indexOf(o) >= 0; }
    public int size() { return size; }
    public boolean isEmpty() { return size == 0; }

    // ================================================================ remove
    public E remove(int index) { Objects.checkIndex(index, size); E old = elementAt(index); fastRemove(index); return old; }
    public boolean remove(Object o) { int i = indexOf(o); if (i < 0) return false; fastRemove(i); return true; }
    private void fastRemove(int i) {
        modCount++;
        int newSize = size - 1;
        if (newSize > i) System.arraycopy(elementData, i + 1, elementData, i, newSize - i);
        elementData[size = newSize] = null;                                   // let GC reclaim
    }
    public void clear() { modCount++; Arrays.fill(elementData, 0, size, null); size = 0; }

    /**
     * Java 8+ removeIf — single pass, O(n):
     *   phase 1: test every element, set a bit for each one to delete (predicate sees an UNCHANGED list)
     *   phase 2: compact survivors to the front in one sweep, null the tail
     */
    public boolean removeIf(Predicate<? super E> filter) {
        Objects.requireNonNull(filter);
        final int expectedModCount = modCount;
        int i = 0;
        for (; i < size && !filter.test(elementAt(i)); i++) { }               // fast-forward to first match
        if (i == size) { if (modCount != expectedModCount) throw new ConcurrentModificationException(); return false; }
        final int beg = i;
        final long[] deathRow = new long[((size - beg - 1) >> 6) + 1];        // one bit per remaining element
        deathRow[0] = 1L;                                                     // element beg matched
        for (i = beg + 1; i < size; i++) if (filter.test(elementAt(i))) deathRow[(i - beg) >> 6] |= 1L << (i - beg);
        if (modCount != expectedModCount) throw new ConcurrentModificationException();
        modCount++;
        int w = beg;
        for (i = beg; i < size; i++) if ((deathRow[(i - beg) >> 6] & (1L << (i - beg))) == 0) elementData[w++] = elementData[i];
        Arrays.fill(elementData, w, size, null);
        size = w;
        return true;
    }

    public void replaceAll(UnaryOperator<E> op) {
        final int expected = modCount;
        for (int i = 0; modCount == expected && i < size; i++) elementData[i] = op.apply(elementAt(i));
        if (modCount != expected) throw new ConcurrentModificationException();
        modCount++;                                                            // the JDK also bumps modCount here
    }

    @SuppressWarnings("unchecked")
    public void sort(Comparator<? super E> c) {
        final int expected = modCount;
        Arrays.sort((E[]) elementData, 0, size, c);                           // TimSort: stable, O(n log n)
        if (modCount != expected) throw new ConcurrentModificationException();
        modCount++;                                                            // sort invalidates open iterators
    }

    @Override public void forEach(Consumer<? super E> action) {
        final int expected = modCount;
        for (int i = 0; modCount == expected && i < size; i++) action.accept(elementAt(i));
        if (modCount != expected) throw new ConcurrentModificationException();
    }

    // ================================================================ Java 21 SequencedCollection
    public void addFirst(E e) { add(0, e); }
    public void addLast(E e)  { add(e); }
    public E getFirst() { if (size == 0) throw new NoSuchElementException(); return elementAt(0); }
    public E getLast()  { if (size == 0) throw new NoSuchElementException(); return elementAt(size - 1); }
    public E removeFirst() { if (size == 0) throw new NoSuchElementException(); return remove(0); }
    public E removeLast()  { if (size == 0) throw new NoSuchElementException(); return remove(size - 1); }

    /** A reverse-ordered VIEW (no copy). Index i of the view = index size-1-i of this list. */
    public ReversedView reversed() { return new ReversedView(); }

    public final class ReversedView implements Iterable<E> {
        private int map(int i) { return size - 1 - i; }
        public int size() { return size; }
        public E get(int i) { Objects.checkIndex(i, size); return elementAt(map(i)); }
        public E set(int i, E e) { Objects.checkIndex(i, size); return MyArrayList.this.set(map(i), e); }
        public void addFirst(E e) { MyArrayList.this.addLast(e); }             // front of the view = end of the list
        public void addLast(E e)  { MyArrayList.this.addFirst(e); }
        public E getFirst() { return MyArrayList.this.getLast(); }
        public E removeFirst() { return MyArrayList.this.removeLast(); }
        public MyArrayList<E> reversed() { return MyArrayList.this; }          // reversed().reversed() == original
        @Override public Iterator<E> iterator() {
            return new Iterator<>() {
                int i = size - 1; final int expected = modCount;
                public boolean hasNext() { return i >= 0; }
                public E next() {
                    if (modCount != expected) throw new ConcurrentModificationException();
                    if (i < 0) throw new NoSuchElementException();
                    return elementAt(i--);
                }
            };
        }
        @Override public String toString() { StringJoiner sj = new StringJoiner(", ", "[", "]"); for (E e : this) sj.add(String.valueOf(e)); return sj.toString(); }
    }

    // ================================================================ fail-fast iterator
    @Override public Iterator<E> iterator() {
        return new Iterator<>() {
            int cursor, lastRet = -1, expectedModCount = modCount;
            public boolean hasNext() { return cursor != size; }
            public E next() {
                checkForComodification();
                if (cursor >= size) throw new NoSuchElementException();
                lastRet = cursor++;
                return elementAt(lastRet);
            }
            public void remove() {
                if (lastRet < 0) throw new IllegalStateException();
                checkForComodification();
                MyArrayList.this.remove(lastRet);
                cursor = lastRet; lastRet = -1;
                expectedModCount = modCount;
            }
            private void checkForComodification() { if (modCount != expectedModCount) throw new ConcurrentModificationException(); }
        };
    }

    @Override public String toString() {
        StringJoiner sj = new StringJoiner(", ", "[", "]");
        for (int i = 0; i < size; i++) sj.add(String.valueOf(elementData[i]));
        return sj.toString();
    }
    List<E> toJdkList() { List<E> l = new ArrayList<>(size); for (E e : this) l.add(e); return l; }

    // ================================================================ demo + self-test
    public static void main(String[] args) {
        System.out.println("growth with new MyArrayList<>()  : " + growth(new MyArrayList<>()));
        System.out.println("growth with new MyArrayList<>(0) : " + growth(new MyArrayList<>(0)));
        System.out.println("newLength(MAX-8, 1, huge)        : " + newLength(SOFT_MAX_ARRAY_LENGTH, 1, 1 << 30) + "  (past soft max → minimum growth only)");
        try { newLength(Integer.MAX_VALUE, 1, 0); } catch (OutOfMemoryError e) { System.out.println("newLength(MAX, 1, 0)             : OutOfMemoryError ✔ (int overflow detected)"); }

        MyArrayList<Integer> l = new MyArrayList<>();
        for (int i = 1; i <= 10; i++) l.add(i);
        l.removeIf(x -> x % 3 == 0);
        System.out.println("removeIf(x % 3 == 0)             : " + l);
        l.addFirst(0); l.addLast(99);
        System.out.println("addFirst(0) / addLast(99)        : " + l + "  getFirst=" + l.getFirst() + " getLast=" + l.getLast());
        MyArrayList<Integer>.ReversedView rv = l.reversed();
        rv.addFirst(100);                                        // goes to the END of the original
        System.out.println("reversed() view                  : " + rv + "   after rv.addFirst(100) original = " + l);
        try { Iterator<Integer> it = l.iterator(); it.next(); l.sort(null); it.next(); }
        catch (ConcurrentModificationException e) { System.out.println("sort() during iteration          : ConcurrentModificationException ✔ (sort bumps modCount)"); }

        // differential test vs java.util.ArrayList (Java 21)
        MyArrayList<Integer> a = new MyArrayList<>();
        List<Integer> b = new ArrayList<>();
        Random r = new Random(3);
        for (int op = 0; op < 60_000; op++) {
            int v = r.nextInt(200);
            switch (r.nextInt(13)) {
                case 0, 1 -> { a.add(v); b.add(v); }
                case 2 -> { int i = r.nextInt(b.size() + 1); a.add(i, v); b.add(i, v); }
                case 3 -> { if (!b.isEmpty()) { int i = r.nextInt(b.size()); check(a.remove(i).equals(b.remove(i))); } }
                case 4 -> check(a.remove((Integer) v) == b.remove((Integer) v));
                case 5 -> { int m = 2 + r.nextInt(9); check(a.removeIf(x -> x % m == 0) == b.removeIf(x -> x % m == 0)); }
                case 6 -> { a.addFirst(v); b.addFirst(v); }
                case 7 -> { a.addLast(v); b.addLast(v); }
                case 8 -> { if (!b.isEmpty()) check(a.removeFirst().equals(b.removeFirst())); }
                case 9 -> { if (!b.isEmpty()) check(a.removeLast().equals(b.removeLast())); }
                case 10 -> { a.replaceAll(x -> x + 1); b.replaceAll(x -> x + 1); }
                case 11 -> { if (r.nextInt(20) == 0) { a.sort(Comparator.reverseOrder()); b.sort(Comparator.reverseOrder()); } }
                case 12 -> { a.addAll(List.of(v, v + 1)); b.addAll(List.of(v, v + 1)); }
            }
            check(a.size() == b.size());
            if (!b.isEmpty()) { check(a.getFirst().equals(b.getFirst()) && a.getLast().equals(b.getLast())); check(a.reversed().get(0).equals(b.reversed().get(0))); }
        }
        check(a.toJdkList().equals(b));
        System.out.println("60,000 random ops (incl. removeIf, Java 21 sequenced ops, reversed view) match java.util.ArrayList ✔ (size=" + a.size() + ")");
    }

    static String growth(MyArrayList<Object> l) {
        StringBuilder sb = new StringBuilder();
        int last = -1;
        for (int i = 0; i < 40; i++) { l.add(i); if (l.capacity() != last) { sb.append(last = l.capacity()).append(' '); } }
        return sb.toString();
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
