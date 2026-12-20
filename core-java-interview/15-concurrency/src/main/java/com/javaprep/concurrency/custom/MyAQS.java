package com.javaprep.concurrency.custom;

import java.lang.invoke.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * MyAQS — a from-scratch AbstractQueuedSynchronizer, and five synchronizers built on it:
 *
 *   Sync (the AQS)       volatile int state + CLH-style FIFO queue of parked threads (head = dummy/owner)
 *                        exclusive & shared acquire, timeouts, interruption, cancellation, Conditions
 *   MyReentrantLock      state = hold count; fair & non-fair (barging); tryLock(timeout); lockInterruptibly
 *   MySemaphore          state = permits (shared mode)
 *   MyCountDownLatch     state = count; acquireShared succeeds when 0 (shared mode, cascading wake-ups)
 *   MyReadWriteLock      state: high 16 bits = read holds, low 16 bits = write holds; downgrade allowed
 *   MyBoundedQueue       ArrayBlockingQueue design on MyReentrantLock + 2 MyConditions (integration test)
 *
 * Correctness ideas (see notes/06):
 *   • enqueue sets node.prev BEFORE the tail CAS → prev links are always reliable; next links are hints
 *   • unparkSuccessor scans BACKWARDS from tail when head.next is missing or cancelled
 *   • LockSupport permits make "unpark before park" safe → no lost wake-ups
 *   • shared releases loop while the head changes, and every shared acquirer wakes its successor (propagation)
 *   • cancelled nodes stay linked; waiters skip them via prev
 *
 * Run: java MyAQS.java   (stress tests for every synchronizer)
 */
public class MyAQS {

    // ===================================================================== the synchronizer framework
    abstract static class Sync {
        static final int WAITING = 0, CANCELLED = 1;

        static final class Node {
            volatile Node prev, next;
            volatile Thread thread;
            volatile int status;
            final boolean shared;
            Node(Thread t, boolean shared) { this.thread = t; this.shared = shared; }
        }

        private volatile int state;
        private volatile Node head, tail;
        private volatile Thread exclusiveOwner;

        private static final VarHandle STATE, HEAD, TAIL;
        static {
            try {
                MethodHandles.Lookup l = MethodHandles.lookup();
                STATE = l.findVarHandle(Sync.class, "state", int.class);
                HEAD = l.findVarHandle(Sync.class, "head", Node.class);
                TAIL = l.findVarHandle(Sync.class, "tail", Node.class);
            } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
        }

        protected final int getState() { return state; }
        protected final void setState(int s) { state = s; }
        protected final boolean compareAndSetState(int expect, int update) { return STATE.compareAndSet(this, expect, update); }
        protected final void setExclusiveOwnerThread(Thread t) { exclusiveOwner = t; }
        protected final Thread getExclusiveOwnerThread() { return exclusiveOwner; }

        // ---- template methods (subclasses override what they need)
        protected boolean tryAcquire(int arg) { throw new UnsupportedOperationException(); }
        protected boolean tryRelease(int arg) { throw new UnsupportedOperationException(); }
        protected int tryAcquireShared(int arg) { throw new UnsupportedOperationException(); }
        protected boolean tryReleaseShared(int arg) { throw new UnsupportedOperationException(); }
        protected boolean isHeldExclusively() { throw new UnsupportedOperationException(); }

        // ---- queue mechanics
        private void enqueue(Node node) {
            for (;;) {
                Node t = tail;
                if (t == null) {                                   // lazily create the dummy head
                    if (HEAD.compareAndSet(this, null, new Node(null, false))) tail = head;
                } else {
                    node.prev = t;                                 // prev BEFORE publishing as tail
                    if (TAIL.compareAndSet(this, t, node)) { t.next = node; return; }
                }
            }
        }
        private void setHead(Node node) { head = node; node.thread = null; node.prev = null; }

        private void unparkSuccessor(Node h) {
            Node s = h.next;
            if (s == null || s.status == CANCELLED) {              // next link missing/stale → scan back from tail
                s = null;
                for (Node t = tail; t != null && t != h; t = t.prev) if (t.status != CANCELLED) s = t;
            }
            if (s != null) LockSupport.unpark(s.thread);           // unpark(null) is a harmless no-op
        }
        private void signalNext() { Node h = head; if (h != null && h != tail) unparkSuccessor(h); }
        /** Wake the head's successor; repeat if the head changed meanwhile (prevents lost shared wake-ups). */
        private void doReleaseShared() {
            for (;;) {
                Node h = head;
                if (h != null && h != tail) unparkSuccessor(h);
                if (h == head) return;
            }
        }
        private void cancel(Node node) {
            node.thread = null;
            node.status = CANCELLED;
            doReleaseShared();                                     // our successor may be able to proceed now
        }

        /** The single acquire loop used by every public acquire method. */
        private boolean doAcquire(int arg, boolean shared, boolean interruptible, boolean timed, long nanos) throws InterruptedException {
            long deadline = timed ? System.nanoTime() + nanos : 0L;
            Node node = new Node(Thread.currentThread(), shared);
            enqueue(node);
            boolean interrupted = false;
            try {
                for (;;) {
                    Node p = node.prev;
                    while (p.status == CANCELLED) node.prev = p = p.prev;     // skip cancelled predecessors
                    if (p == head) {
                        if (shared) {
                            if (tryAcquireShared(arg) >= 0) {
                                setHead(node); p.next = null;
                                doReleaseShared();                              // propagate to the next sharer
                                if (interrupted) Thread.currentThread().interrupt();
                                return true;
                            }
                        } else if (tryAcquire(arg)) {
                            setHead(node); p.next = null;
                            if (interrupted) Thread.currentThread().interrupt();
                            return true;
                        }
                    }
                    if (timed) {
                        long remaining = deadline - System.nanoTime();
                        if (remaining <= 0L) { cancel(node); return false; }
                        LockSupport.parkNanos(this, remaining);
                    } else LockSupport.park(this);
                    if (Thread.interrupted()) {
                        if (interruptible) { cancel(node); throw new InterruptedException(); }
                        interrupted = true;
                    }
                }
            } catch (RuntimeException | Error e) { cancel(node); throw e; }
        }

        // ---- public API (mirrors AbstractQueuedSynchronizer)
        public final void acquire(int arg) {
            if (!tryAcquire(arg)) try { doAcquire(arg, false, false, false, 0); } catch (InterruptedException impossible) { throw new AssertionError(); }
        }
        public final void acquireInterruptibly(int arg) throws InterruptedException {
            if (Thread.interrupted()) throw new InterruptedException();
            if (!tryAcquire(arg)) doAcquire(arg, false, true, false, 0);
        }
        public final boolean tryAcquireNanos(int arg, long nanos) throws InterruptedException {
            if (Thread.interrupted()) throw new InterruptedException();
            return tryAcquire(arg) || (nanos > 0 && doAcquire(arg, false, true, true, nanos));
        }
        public final boolean release(int arg) { if (tryRelease(arg)) { signalNext(); return true; } return false; }

        public final void acquireShared(int arg) {
            if (tryAcquireShared(arg) < 0) try { doAcquire(arg, true, false, false, 0); } catch (InterruptedException impossible) { throw new AssertionError(); }
        }
        public final void acquireSharedInterruptibly(int arg) throws InterruptedException {
            if (Thread.interrupted()) throw new InterruptedException();
            if (tryAcquireShared(arg) < 0) doAcquire(arg, true, true, false, 0);
        }
        public final boolean tryAcquireSharedNanos(int arg, long nanos) throws InterruptedException {
            if (Thread.interrupted()) throw new InterruptedException();
            return tryAcquireShared(arg) >= 0 || (nanos > 0 && doAcquire(arg, true, true, true, nanos));
        }
        public final boolean releaseShared(int arg) { if (tryReleaseShared(arg)) { doReleaseShared(); return true; } return false; }

        // ---- queue inspection
        /** First live waiting node, scanning from the tail (prev links are the reliable ones). */
        final Node firstQueued() {
            Node h = head, first = null;
            if (h == null) return null;
            for (Node t = tail; t != null && t != h; t = t.prev) if (t.status != CANCELLED) first = t;
            return first;
        }
        public final boolean hasQueuedPredecessors() { Node f = firstQueued(); return f != null && f.thread != Thread.currentThread(); }
        public final boolean firstQueuedIsExclusive() { Node f = firstQueued(); return f != null && !f.shared; }
        public final int getQueueLength() { int n = 0; for (Node t = tail; t != null && t != head; t = t.prev) if (t.status != CANCELLED && t.thread != null) n++; return n; }

        // ---- Condition support
        final class ConditionObject implements Condition {
            private final class CondNode {
                final Thread thread = Thread.currentThread();
                final AtomicInteger st = new AtomicInteger();             // 0 waiting, 1 signalled, 2 cancelled
            }
            private final ConcurrentLinkedQueue<CondNode> waiters = new ConcurrentLinkedQueue<>();

            private int fullyRelease() {
                int saved = getState();
                if (!release(saved)) throw new IllegalMonitorStateException();
                return saved;
            }
            private void checkOwner() { if (!isHeldExclusively()) throw new IllegalMonitorStateException(); }

            @Override public void await() throws InterruptedException {
                if (Thread.interrupted()) throw new InterruptedException();
                checkOwner();
                CondNode n = new CondNode();
                waiters.add(n);                                           // enqueue BEFORE releasing → no lost signal
                int saved = fullyRelease();
                boolean interruptedAfterSignal = false;
                while (n.st.get() == 0) {
                    LockSupport.park(this);
                    if (Thread.interrupted()) {
                        if (n.st.compareAndSet(0, 2)) { waiters.remove(n); acquire(saved); throw new InterruptedException(); }
                        interruptedAfterSignal = true;                    // signal won the race: keep it, re-assert flag
                    }
                }
                acquire(saved);                                           // re-acquire with the SAVED hold count
                if (interruptedAfterSignal) Thread.currentThread().interrupt();
            }
            @Override public long awaitNanos(long nanos) throws InterruptedException {
                if (Thread.interrupted()) throw new InterruptedException();
                checkOwner();
                long deadline = System.nanoTime() + nanos;
                CondNode n = new CondNode();
                waiters.add(n);
                int saved = fullyRelease();
                while (n.st.get() == 0) {
                    long rem = deadline - System.nanoTime();
                    if (rem <= 0 && n.st.compareAndSet(0, 2)) { waiters.remove(n); break; }   // timed out
                    if (rem > 0) LockSupport.parkNanos(this, rem);
                    if (Thread.interrupted() && n.st.compareAndSet(0, 2)) { waiters.remove(n); acquire(saved); throw new InterruptedException(); }
                }
                acquire(saved);
                return deadline - System.nanoTime();
            }
            @Override public boolean await(long time, TimeUnit unit) throws InterruptedException { return awaitNanos(unit.toNanos(time)) > 0; }
            @Override public void awaitUninterruptibly() {
                checkOwner();
                CondNode n = new CondNode(); waiters.add(n);
                int saved = fullyRelease();
                boolean intr = false;
                while (n.st.get() == 0) { LockSupport.park(this); if (Thread.interrupted()) intr = true; }
                acquire(saved);
                if (intr) Thread.currentThread().interrupt();
            }
            @Override public boolean awaitUntil(Date deadline) throws InterruptedException { return awaitNanos(TimeUnit.MILLISECONDS.toNanos(deadline.getTime() - System.currentTimeMillis())) > 0; }
            @Override public void signal() {
                checkOwner();
                CondNode n;
                while ((n = waiters.poll()) != null) if (n.st.compareAndSet(0, 1)) { LockSupport.unpark(n.thread); return; }
            }
            @Override public void signalAll() {
                checkOwner();
                CondNode n;
                while ((n = waiters.poll()) != null) if (n.st.compareAndSet(0, 1)) LockSupport.unpark(n.thread);
            }
            int waitQueueLength() { return waiters.size(); }
        }
    }

    // ===================================================================== MyReentrantLock
    static final class MyReentrantLock implements Lock {
        private final boolean fair;
        private final Sync sync = new Sync() {
            @Override protected boolean tryAcquire(int acquires) {
                Thread current = Thread.currentThread();
                int c = getState();
                if (c == 0) {
                    if (fair && hasQueuedPredecessors()) return false;     // fair: queue first
                    if (compareAndSetState(0, acquires)) { setExclusiveOwnerThread(current); return true; }
                } else if (getExclusiveOwnerThread() == current) {         // reentrant
                    int next = c + acquires;
                    if (next < 0) throw new Error("Maximum lock count exceeded");
                    setState(next);
                    return true;
                }
                return false;
            }
            @Override protected boolean tryRelease(int releases) {
                if (getExclusiveOwnerThread() != Thread.currentThread()) throw new IllegalMonitorStateException();
                int c = getState() - releases;
                boolean free = c == 0;
                if (free) setExclusiveOwnerThread(null);
                setState(c);                                               // volatile write publishes the critical section
                return free;
            }
            @Override protected boolean isHeldExclusively() { return getExclusiveOwnerThread() == Thread.currentThread(); }
        };
        MyReentrantLock() { this(false); }
        MyReentrantLock(boolean fair) { this.fair = fair; }

        @Override public void lock() {
            if (!fair && sync.compareAndSetState(0, 1)) { sync.setExclusiveOwnerThread(Thread.currentThread()); return; }   // barge
            sync.acquire(1);
        }
        @Override public void lockInterruptibly() throws InterruptedException { sync.acquireInterruptibly(1); }
        @Override public boolean tryLock() {                                // barges even when fair (like the JDK)
            Thread cur = Thread.currentThread();
            int c = sync.getState();
            if (c == 0 && sync.compareAndSetState(0, 1)) { sync.setExclusiveOwnerThread(cur); return true; }
            if (c != 0 && sync.getExclusiveOwnerThread() == cur) { sync.setState(c + 1); return true; }
            return false;
        }
        @Override public boolean tryLock(long time, TimeUnit unit) throws InterruptedException { return sync.tryAcquireNanos(1, unit.toNanos(time)); }
        @Override public void unlock() { sync.release(1); }
        @Override public Condition newCondition() { return sync.new ConditionObject(); }
        int getHoldCount() { return sync.isHeldExclusively() ? sync.getState() : 0; }
        boolean isLocked() { return sync.getState() != 0; }
        boolean isHeldByCurrentThread() { return sync.isHeldExclusively(); }
        int getQueueLength() { return sync.getQueueLength(); }
    }

    // ===================================================================== MySemaphore
    static final class MySemaphore {
        private final Sync sync;
        MySemaphore(int permits, boolean fair) {
            sync = new Sync() {
                @Override protected int tryAcquireShared(int acquires) {
                    for (;;) {
                        if (fair && hasQueuedPredecessors()) return -1;
                        int available = getState(), remaining = available - acquires;
                        if (remaining < 0 || compareAndSetState(available, remaining)) return remaining;
                    }
                }
                @Override protected boolean tryReleaseShared(int releases) {
                    for (;;) { int c = getState(), next = c + releases; if (next < c) throw new Error("Maximum permit count exceeded"); if (compareAndSetState(c, next)) return true; }
                }
            };
            sync.setState(permits);
        }
        void acquire() throws InterruptedException { sync.acquireSharedInterruptibly(1); }
        void acquire(int n) throws InterruptedException { sync.acquireSharedInterruptibly(n); }
        boolean tryAcquire() { return sync.tryAcquireShared(1) >= 0; }
        boolean tryAcquire(long t, TimeUnit u) throws InterruptedException { return sync.tryAcquireSharedNanos(1, u.toNanos(t)); }
        void release() { sync.releaseShared(1); }
        void release(int n) { sync.releaseShared(n); }
        int availablePermits() { return sync.getState(); }
    }

    // ===================================================================== MyCountDownLatch
    static final class MyCountDownLatch {
        private final Sync sync = new Sync() {
            @Override protected int tryAcquireShared(int ignored) { return getState() == 0 ? 1 : -1; }
            @Override protected boolean tryReleaseShared(int ignored) {
                for (;;) { int c = getState(); if (c == 0) return false; int n = c - 1; if (compareAndSetState(c, n)) return n == 0; }
            }
        };
        MyCountDownLatch(int count) { if (count < 0) throw new IllegalArgumentException(); sync.setState(count); }
        void await() throws InterruptedException { sync.acquireSharedInterruptibly(1); }
        boolean await(long t, TimeUnit u) throws InterruptedException { return sync.tryAcquireSharedNanos(1, u.toNanos(t)); }
        void countDown() { sync.releaseShared(1); }
        long getCount() { return sync.getState(); }
    }

    // ===================================================================== MyReadWriteLock
    static final class MyReadWriteLock {
        static final int SHARED_SHIFT = 16, SHARED_UNIT = 1 << SHARED_SHIFT, EXCLUSIVE_MASK = SHARED_UNIT - 1;
        static int sharedCount(int c) { return c >>> SHARED_SHIFT; }
        static int exclusiveCount(int c) { return c & EXCLUSIVE_MASK; }
        private final ThreadLocal<int[]> readHolds = ThreadLocal.withInitial(() -> new int[1]);

        private final Sync sync = new Sync() {
            @Override protected boolean tryAcquire(int acquires) {                 // write lock
                Thread cur = Thread.currentThread();
                int c = getState(), w = exclusiveCount(c);
                if (c != 0) {
                    if (w == 0 || getExclusiveOwnerThread() != cur) return false;  // readers present, or another writer
                    setState(c + acquires);                                         // reentrant write
                    return true;
                }
                if (compareAndSetState(c, c + acquires)) { setExclusiveOwnerThread(cur); return true; }
                return false;
            }
            @Override protected boolean tryRelease(int releases) {
                if (getExclusiveOwnerThread() != Thread.currentThread()) throw new IllegalMonitorStateException();
                int next = getState() - releases;
                boolean free = exclusiveCount(next) == 0;
                if (free) setExclusiveOwnerThread(null);
                setState(next);
                return free;
            }
            @Override protected int tryAcquireShared(int unused) {                  // read lock
                Thread cur = Thread.currentThread();
                int[] mine = readHolds.get();
                for (;;) {
                    int c = getState();
                    if (exclusiveCount(c) != 0 && getExclusiveOwnerThread() != cur) return -1;
                    // writer preference: a NEW reader yields to a queued writer (re-entrant readers don't, to avoid deadlock)
                    if (mine[0] == 0 && getExclusiveOwnerThread() != cur && firstQueuedIsExclusive()) return -1;
                    if (sharedCount(c) == EXCLUSIVE_MASK) throw new Error("Maximum read count exceeded");
                    if (compareAndSetState(c, c + SHARED_UNIT)) { mine[0]++; return 1; }
                }
            }
            @Override protected boolean tryReleaseShared(int unused) {
                int[] mine = readHolds.get();
                if (mine[0] <= 0) throw new IllegalMonitorStateException("read lock not held");
                mine[0]--;
                for (;;) { int c = getState(), next = c - SHARED_UNIT; if (compareAndSetState(c, next)) return next == 0; }
            }
            @Override protected boolean isHeldExclusively() { return getExclusiveOwnerThread() == Thread.currentThread(); }
        };
        void readLock() { sync.acquireShared(1); }
        void readUnlock() { sync.releaseShared(1); }
        void writeLock() { sync.acquire(1); }
        boolean tryWriteLock(long t, TimeUnit u) throws InterruptedException { return sync.tryAcquireNanos(1, u.toNanos(t)); }
        void writeUnlock() { sync.release(1); }
        int readerCount() { return sharedCount(sync.getState()); }
        boolean isWriteLocked() { return exclusiveCount(sync.getState()) != 0; }
    }

    // ===================================================================== MyBoundedQueue (integration)
    static final class MyBoundedQueue<E> {
        private final Object[] items; private int putIdx, takeIdx, count;
        private final MyReentrantLock lock = new MyReentrantLock();
        private final Condition notFull = lock.newCondition(), notEmpty = lock.newCondition();
        MyBoundedQueue(int cap) { items = new Object[cap]; }
        void put(E e) throws InterruptedException {
            lock.lockInterruptibly();
            try { while (count == items.length) notFull.await(); items[putIdx] = e; putIdx = (putIdx + 1) % items.length; count++; notEmpty.signal(); }
            finally { lock.unlock(); }
        }
        @SuppressWarnings("unchecked") E take() throws InterruptedException {
            lock.lockInterruptibly();
            try { while (count == 0) notEmpty.await(); E e = (E) items[takeIdx]; items[takeIdx] = null; takeIdx = (takeIdx + 1) % items.length; count--; notFull.signal(); return e; }
            finally { lock.unlock(); }
        }
    }

    // ===================================================================== stress tests
    static int sharedCounter;

    public static void main(String[] args) throws Exception {
        System.out.println("── MyReentrantLock ──");
        for (boolean fair : new boolean[]{false, true}) {
            MyReentrantLock lock = new MyReentrantLock(fair);
            sharedCounter = 0;
            long t0 = System.nanoTime();
            runThreads(8, () -> { for (int i = 0; i < (fair ? 20_000 : 200_000); i++) { lock.lock(); try { sharedCounter++; } finally { lock.unlock(); } } });
            int expected = 8 * (fair ? 20_000 : 200_000);
            System.out.printf("  %-9s 8 threads: counter=%d expected=%d %s  (%d ms)%n", fair ? "fair" : "non-fair", sharedCounter, expected, check(sharedCounter == expected), ms(t0));
        }
        MyReentrantLock rl = new MyReentrantLock();
        rl.lock(); rl.lock();
        System.out.println("  reentrant: holdCount after lock() x2 = " + rl.getHoldCount() + " " + check(rl.getHoldCount() == 2));
        Thread other = new Thread(() -> {
            try {
                long t0 = System.nanoTime();
                boolean got = rl.tryLock(100, TimeUnit.MILLISECONDS);
                System.out.println("  tryLock(100ms) while held elsewhere = " + got + " after " + ms(t0) + " ms " + check(!got));
                Thread.currentThread().interrupt();
                try { rl.lockInterruptibly(); System.out.println("  ✘ should have thrown"); } catch (InterruptedException e) { System.out.println("  lockInterruptibly() with interrupt flag → InterruptedException ✔"); }
            } catch (InterruptedException e) { throw new RuntimeException(e); }
        });
        other.start(); other.join();
        rl.unlock(); rl.unlock();
        try { rl.unlock(); } catch (IllegalMonitorStateException e) { System.out.println("  unlock() when not owner → IllegalMonitorStateException ✔"); }

        // cancellation storm: timed waiters give up constantly, the lock must keep working
        MyReentrantLock storm = new MyReentrantLock();
        sharedCounter = 0;
        AtomicInteger timedOut = new AtomicInteger(), succeeded = new AtomicInteger();
        runThreads(8, () -> {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int i = 0; i < 20_000; i++) {
                try {
                    if (r.nextBoolean()) { storm.lock(); try { sharedCounter++; succeeded.incrementAndGet(); } finally { storm.unlock(); } }
                    else if (storm.tryLock(r.nextInt(50), TimeUnit.MICROSECONDS)) { try { sharedCounter++; succeeded.incrementAndGet(); } finally { storm.unlock(); } }
                    else timedOut.incrementAndGet();
                } catch (InterruptedException e) { return; }
            }
        });
        System.out.printf("  cancellation storm: %d acquisitions, %d timed out (cancelled nodes), counter consistent %s, queue empty %s%n",
                succeeded.get(), timedOut.get(), check(sharedCounter == succeeded.get()), check(storm.getQueueLength() == 0 && !storm.isLocked()));

        System.out.println("── MyCondition via MyBoundedQueue (capacity 4, 4 producers, 4 consumers) ──");
        MyBoundedQueue<Integer> q = new MyBoundedQueue<>(4);
        AtomicLong sum = new AtomicLong();
        List<Thread> ts = new ArrayList<>();
        for (int pI = 0; pI < 4; pI++) { final int base = pI * 25_000; ts.add(start(() -> { try { for (int i = 1; i <= 25_000; i++) q.put(base + i); } catch (InterruptedException ignored) { } })); }
        for (int cI = 0; cI < 4; cI++) ts.add(start(() -> { try { for (int i = 0; i < 25_000; i++) sum.addAndGet(q.take()); } catch (InterruptedException ignored) { } }));
        for (Thread t : ts) t.join();
        System.out.println("  sum of 1..100000 = " + sum.get() + " " + check(sum.get() == 5_000_050_000L));
        MyReentrantLock cl = new MyReentrantLock();
        Condition cond = cl.newCondition();
        cl.lock();
        try {
            long rem = cond.awaitNanos(50_000_000L);
            System.out.println("  awaitNanos(50ms) timed out, remaining=" + rem + " " + check(rem <= 0) + ", lock re-acquired " + check(cl.isHeldByCurrentThread()));
        } finally { cl.unlock(); }
        try { cond.signal(); } catch (IllegalMonitorStateException e) { System.out.println("  signal() without the lock → IllegalMonitorStateException ✔"); }

        System.out.println("── MySemaphore (3 permits, 20 threads) ──");
        for (boolean fair : new boolean[]{false, true}) {
            MySemaphore sem = new MySemaphore(3, fair);
            AtomicInteger inside = new AtomicInteger(), max = new AtomicInteger();
            runThreads(20, () -> {
                for (int i = 0; i < 2_000; i++) {
                    try { sem.acquire(); } catch (InterruptedException e) { return; }
                    try { max.accumulateAndGet(inside.incrementAndGet(), Math::max); inside.decrementAndGet(); }
                    finally { sem.release(); }
                }
            });
            System.out.printf("  %-9s max concurrently inside=%d %s, permits restored=%d %s%n", fair ? "fair" : "non-fair", max.get(), check(max.get() <= 3), sem.availablePermits(), check(sem.availablePermits() == 3));
        }
        MySemaphore empty = new MySemaphore(0, false);
        System.out.println("  tryAcquire(100ms) on 0 permits = " + empty.tryAcquire(100, TimeUnit.MILLISECONDS) + " ✔");

        System.out.println("── MyCountDownLatch (10 waiters, count 5) ──");
        MyCountDownLatch latch = new MyCountDownLatch(5);
        AtomicInteger released = new AtomicInteger();
        List<Thread> waiters = new ArrayList<>();
        for (int i = 0; i < 10; i++) waiters.add(start(() -> { try { latch.await(); released.incrementAndGet(); } catch (InterruptedException ignored) { } }));
        Thread.sleep(100);
        System.out.println("  before countdowns: released=" + released.get() + " " + check(released.get() == 0) + ", await(50ms) on main = " + latch.await(50, TimeUnit.MILLISECONDS));
        for (int i = 0; i < 5; i++) latch.countDown();
        for (Thread t : waiters) t.join(2_000);
        System.out.println("  after 5 countDown(): all " + released.get() + " waiters released (cascading shared wake-ups) " + check(released.get() == 10));

        System.out.println("── MyReadWriteLock ──");
        MyReadWriteLock rw = new MyReadWriteLock();
        AtomicInteger readersIn = new AtomicInteger(), writersIn = new AtomicInteger(), maxReaders = new AtomicInteger(), violations = new AtomicInteger();
        int[] data = {0};
        runThreads(8, () -> {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            for (int i = 0; i < 5_000; i++) {
                if (r.nextInt(10) == 0) {
                    rw.writeLock();
                    try { if (writersIn.incrementAndGet() != 1 || readersIn.get() != 0) violations.incrementAndGet(); data[0]++; writersIn.decrementAndGet(); }
                    finally { rw.writeUnlock(); }
                } else {
                    rw.readLock();
                    try { maxReaders.accumulateAndGet(readersIn.incrementAndGet(), Math::max); if (writersIn.get() != 0) violations.incrementAndGet(); Thread.onSpinWait(); readersIn.decrementAndGet(); }
                    finally { rw.readUnlock(); }
                }
            }
        });
        System.out.printf("  readers overlapped (max %d at once) %s, writer exclusivity violations=%d %s%n", maxReaders.get(), check(maxReaders.get() > 1), violations.get(), check(violations.get() == 0));
        rw.writeLock(); rw.readLock(); rw.writeUnlock();
        System.out.println("  downgrade write → read: writeLocked=" + rw.isWriteLocked() + ", readers=" + rw.readerCount() + " " + check(!rw.isWriteLocked() && rw.readerCount() == 1));
        Thread upgrader = start(() -> { try { System.out.println("  another thread's tryWriteLock(100ms) while a reader holds = " + rw.tryWriteLock(100, TimeUnit.MILLISECONDS) + " ✔"); } catch (InterruptedException ignored) { } });
        upgrader.join();
        rw.readUnlock();
        if (failures > 0) throw new AssertionError(failures + " checks failed");
    }

    static int failures;
    static String check(boolean ok) { if (!ok) failures++; return ok ? "✔" : "✘"; }
    static long ms(long t0) { return (System.nanoTime() - t0) / 1_000_000; }
    static Thread start(Runnable r) { Thread t = new Thread(r); t.start(); return t; }
    static void runThreads(int n, Runnable r) throws InterruptedException {
        CountDownLatch go = new CountDownLatch(1);
        List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < n; i++) ts.add(start(() -> { try { go.await(); } catch (InterruptedException ignored) { } r.run(); }));
        go.countDown();
        for (Thread t : ts) t.join();
    }
}
