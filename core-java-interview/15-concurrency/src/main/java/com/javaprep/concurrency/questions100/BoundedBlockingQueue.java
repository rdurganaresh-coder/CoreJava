package com.javaprep.concurrency.questions100;

import java.util.AbstractQueue;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Iterator;
import java.util.Objects;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * A bounded blocking queue built on one monitor (synchronized + wait/notifyAll).
 *
 * <p>Ported from 100-Java-Concurrency-questions / bounded-blockinq-queue (Artem Prigoda) and fixed:
 * <ul>
 *   <li>{@code offer(e, timeout)} and {@code poll(timeout)} waited ONCE and gave up on the first wake-up,
 *       even when the timeout had not expired (any notifyAll from another operation woke them). They now
 *       wait in a loop until a real deadline.</li>
 *   <li>{@code addAll} ignored the capacity (a queue of 10 could hold 20). It now goes through
 *       {@code add}, as {@link AbstractQueue#addAll} specifies, and throws when full.</li>
 *   <li>Nulls are rejected with NullPointerException, as {@link BlockingQueue} requires.</li>
 *   <li>Extending {@link AbstractQueue} removes ~15 hand-written delegating methods.</li>
 * </ul>
 */
public class BoundedBlockingQueue<T> extends AbstractQueue<T> implements BlockingQueue<T> {

    private final ArrayDeque<T> deque;
    private final int limit;

    public BoundedBlockingQueue(int limit) {
        if (limit <= 0) throw new IllegalArgumentException("limit must be positive");
        this.limit = limit;
        this.deque = new ArrayDeque<>(limit);
    }

    // ---- insert ----

    @Override public synchronized boolean offer(T t) {
        Objects.requireNonNull(t);
        if (deque.size() >= limit) return false;
        enqueue(t);
        return true;
    }

    @Override public synchronized void put(T t) throws InterruptedException {
        Objects.requireNonNull(t);
        while (deque.size() >= limit) wait();
        enqueue(t);
    }

    @Override public synchronized boolean offer(T t, long timeout, TimeUnit unit) throws InterruptedException {
        Objects.requireNonNull(t);
        long remaining = unit.toNanos(timeout);
        long deadline = System.nanoTime() + remaining;
        while (deque.size() >= limit) {                                // loop until the DEADLINE, not one wake-up
            if (remaining <= 0) return false;
            TimeUnit.NANOSECONDS.timedWait(this, remaining);
            remaining = deadline - System.nanoTime();
        }
        enqueue(t);
        return true;
    }

    // ---- remove ----

    @Override public synchronized T poll() {
        return deque.isEmpty() ? null : dequeue();
    }

    @Override public synchronized T take() throws InterruptedException {
        while (deque.isEmpty()) wait();
        return dequeue();
    }

    @Override public synchronized T poll(long timeout, TimeUnit unit) throws InterruptedException {
        long remaining = unit.toNanos(timeout);
        long deadline = System.nanoTime() + remaining;
        while (deque.isEmpty()) {
            if (remaining <= 0) return null;
            TimeUnit.NANOSECONDS.timedWait(this, remaining);
            remaining = deadline - System.nanoTime();
        }
        return dequeue();
    }

    @Override public synchronized boolean remove(Object o) {
        boolean removed = deque.remove(o);
        if (removed) notifyAll();
        return removed;
    }

    @Override public synchronized void clear() {
        deque.clear();
        notifyAll();
    }

    @Override public synchronized int drainTo(Collection<? super T> c) {
        return drainTo(c, Integer.MAX_VALUE);
    }

    @Override public synchronized int drainTo(Collection<? super T> c, int maxElements) {
        if (c == this) throw new IllegalArgumentException("Unable to drain to itself");
        int n = Math.min(Math.max(maxElements, 0), deque.size());
        for (int i = 0; i < n; i++) c.add(deque.remove());
        if (n > 0) notifyAll();
        return n;
    }

    // ---- inspect ----

    @Override public synchronized T peek() { return deque.peek(); }
    @Override public synchronized int size() { return deque.size(); }
    @Override public synchronized int remainingCapacity() { return limit - deque.size(); }
    @Override public synchronized boolean contains(Object o) { return deque.contains(o); }
    @Override public synchronized Object[] toArray() { return deque.toArray(); }
    @Override public synchronized <E> E[] toArray(E[] a) { return deque.toArray(a); }

    /** A snapshot iterator: concurrent changes don't throw, and remove() is unsupported. */
    @Override public synchronized Iterator<T> iterator() {
        return java.util.Collections.unmodifiableList(new ArrayList<>(deque)).iterator();
    }

    // addAll, removeAll, retainAll, containsAll, add, remove(), element come from AbstractQueue / AbstractCollection.
    // removeAll/retainAll go through the snapshot iterator's remove(), which is unsupported, so override them:
    @Override public synchronized boolean removeAll(Collection<?> c) {
        boolean changed = deque.removeAll(c);
        if (changed) notifyAll();
        return changed;
    }

    @Override public synchronized boolean retainAll(Collection<?> c) {
        boolean changed = deque.retainAll(c);
        if (changed) notifyAll();
        return changed;
    }

    private void enqueue(T t) { deque.add(t); notifyAll(); }
    private T dequeue() { T head = deque.remove(); notifyAll(); return head; }
}
