package com.javaprep.concurrency.demos;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * ReentrantLock (every method), fairness, Condition (bounded buffer), ReentrantReadWriteLock
 * (concurrent readers, downgrade, no upgrade), StampedLock (optimistic read), LockSupport.
 * Run: java LocksDemo.java
 */
public class LocksDemo {
    static void p(String label, Object value) { System.out.printf("%-50s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== ReentrantLock methods =====");
        ReentrantLock lock = new ReentrantLock();
        lock.lock(); lock.lock();
        p("getHoldCount after lock() x2", lock.getHoldCount());
        p("isHeldByCurrentThread / isLocked / isFair", lock.isHeldByCurrentThread() + " / " + lock.isLocked() + " / " + lock.isFair());
        Thread waiter = new Thread(() -> { lock.lock(); lock.unlock(); });
        waiter.start(); Thread.sleep(100);
        p("hasQueuedThreads / getQueueLength", lock.hasQueuedThreads() + " / " + lock.getQueueLength());
        p("waiter thread state (parked)", waiter.getState());
        lock.unlock(); lock.unlock(); waiter.join();
        p("after unlock() x2: isLocked", lock.isLocked());
        try { lock.unlock(); } catch (IllegalMonitorStateException e) { p("unlock() when not owner", "IllegalMonitorStateException"); }

        System.out.println("\n===== tryLock / tryLock(timeout) / lockInterruptibly =====");
        CountDownLatch held = new CountDownLatch(1), done = new CountDownLatch(1);
        Thread owner = new Thread(() -> { lock.lock(); held.countDown(); try { done.await(); } catch (InterruptedException ignored) { } finally { lock.unlock(); } });
        owner.start(); held.await();
        p("tryLock() while owned elsewhere", lock.tryLock());
        long t0 = System.nanoTime();
        p("tryLock(200ms) while owned elsewhere", lock.tryLock(200, TimeUnit.MILLISECONDS) + " after " + (System.nanoTime() - t0) / 1_000_000 + " ms");
        Thread intr = new Thread(() -> {
            try { lock.lockInterruptibly(); lock.unlock(); }
            catch (InterruptedException e) { p("lockInterruptibly() interrupted", "InterruptedException ✔"); }
        });
        intr.start(); Thread.sleep(100); intr.interrupt(); intr.join();
        done.countDown(); owner.join();

        System.out.println("\n===== Fair vs non-fair: acquisitions by 4 threads in 300 ms =====");
        p("non-fair (default)", acquisitionCounts(new ReentrantLock(false)));
        p("fair", acquisitionCounts(new ReentrantLock(true)));

        System.out.println("\n===== Condition: bounded buffer with notFull / notEmpty =====");
        CondBuffer<Integer> buf = new CondBuffer<>(3);
        AtomicLong sum = new AtomicLong();
        Thread prod = new Thread(() -> { try { for (int i = 1; i <= 5_000; i++) buf.put(i); } catch (InterruptedException ignored) { } });
        Thread cons1 = new Thread(() -> { try { for (int i = 0; i < 2_500; i++) sum.addAndGet(buf.take()); } catch (InterruptedException ignored) { } });
        Thread cons2 = new Thread(() -> { try { for (int i = 0; i < 2_500; i++) sum.addAndGet(buf.take()); } catch (InterruptedException ignored) { } });
        prod.start(); cons1.start(); cons2.start(); prod.join(); cons1.join(); cons2.join();
        p("sum through capacity-3 buffer (1..5000)", sum.get() + (sum.get() == 12_502_500L ? " ✔" : " ✘"));
        Condition c = lock.newCondition();
        try { c.await(); } catch (IllegalMonitorStateException e) { p("await() without holding the lock", "IllegalMonitorStateException"); }
        lock.lock();
        try { p("awaitNanos(50ms) returns remaining (<=0 = timeout)", c.awaitNanos(50_000_000)); } finally { lock.unlock(); }

        System.out.println("\n===== ReentrantReadWriteLock =====");
        ReentrantReadWriteLock rw = new ReentrantReadWriteLock();
        AtomicInteger concurrentReaders = new AtomicInteger(), maxReaders = new AtomicInteger();
        Thread[] readers = new Thread[4];
        for (int i = 0; i < readers.length; i++) {
            readers[i] = new Thread(() -> {
                rw.readLock().lock();
                try { maxReaders.accumulateAndGet(concurrentReaders.incrementAndGet(), Math::max); sleep(100); concurrentReaders.decrementAndGet(); }
                finally { rw.readLock().unlock(); }
            });
            readers[i].start();
        }
        for (Thread t : readers) t.join();
        p("max readers holding the read lock simultaneously", maxReaders.get() + " ✔ (shared)");
        rw.writeLock().lock();
        rw.readLock().lock();                                  // downgrade step 1
        rw.writeLock().unlock();                               // downgrade step 2
        p("downgrade write→read: isWriteLocked / readHolds", rw.isWriteLocked() + " / " + rw.getReadHoldCount() + " ✔");
        Thread up = new Thread(() -> p("upgrade attempt: tryLock(100ms) on write lock", tryWrite(rw)));
        up.start(); up.join();
        rw.readLock().unlock();
        p("(blocking writeLock().lock() while reading would DEADLOCK)", "");

        System.out.println("\n===== StampedLock optimistic read =====");
        StampedPoint pt = new StampedPoint();
        p("distance with no writers (optimistic, validated)", pt.distance() + "  optimistic hits=" + pt.optimisticHits + " fallbacks=" + pt.fallbacks);
        Thread mover = new Thread(() -> { for (int i = 0; i < 200_000; i++) pt.move(1, 1); });
        mover.start();
        for (int i = 0; i < 200_000; i++) pt.distance();
        mover.join();
        p("under concurrent writes", "optimistic hits=" + pt.optimisticHits + " fallbacks to readLock=" + pt.fallbacks);
        long s = pt.sl.tryOptimisticRead();
        p("tryConvertToWriteLock(optimistic stamp) succeeds?", pt.sl.tryConvertToWriteLock(s) != 0);

        System.out.println("\n===== LockSupport park/unpark (permit is remembered) =====");
        Thread parker = new Thread(() -> { sleep(200); LockSupport.park(); p("park() returned immediately", "unpark came first ✔"); });
        parker.start();
        LockSupport.unpark(parker);            // BEFORE the thread parks
        parker.join();
        Thread blocked = new Thread(() -> LockSupport.park("my-blocker-object"));
        blocked.start(); Thread.sleep(100);
        p("LockSupport.getBlocker(thread)", LockSupport.getBlocker(blocked));
        LockSupport.unpark(blocked); blocked.join();
    }

    static String acquisitionCounts(ReentrantLock lock) throws InterruptedException {
        int[] counts = new int[4];
        long end = System.nanoTime() + 300_000_000L;
        Thread[] ts = new Thread[4];
        for (int i = 0; i < 4; i++) {
            final int id = i;
            ts[i] = new Thread(() -> { while (System.nanoTime() < end) { lock.lock(); try { counts[id]++; } finally { lock.unlock(); } } });
            ts[i].start();
        }
        for (Thread t : ts) t.join();
        return Arrays.toString(counts) + " total=" + Arrays.stream(counts).sum();
    }

    static String tryWrite(ReentrantReadWriteLock rw) {
        try { boolean got = rw.writeLock().tryLock(100, TimeUnit.MILLISECONDS); if (got) rw.writeLock().unlock(); return got + " (blocked by the reader)"; }
        catch (InterruptedException e) { return "interrupted"; }
    }

    static class CondBuffer<E> {
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition notFull = lock.newCondition(), notEmpty = lock.newCondition();
        private final Object[] items; private int putIdx, takeIdx, count;
        CondBuffer(int cap) { items = new Object[cap]; }
        void put(E e) throws InterruptedException {
            lock.lock();
            try { while (count == items.length) notFull.await(); items[putIdx] = e; putIdx = (putIdx + 1) % items.length; count++; notEmpty.signal(); }
            finally { lock.unlock(); }
        }
        @SuppressWarnings("unchecked")
        E take() throws InterruptedException {
            lock.lock();
            try { while (count == 0) notEmpty.await(); E e = (E) items[takeIdx]; items[takeIdx] = null; takeIdx = (takeIdx + 1) % items.length; count--; notFull.signal(); return e; }
            finally { lock.unlock(); }
        }
    }

    static class StampedPoint {
        final StampedLock sl = new StampedLock();
        private double x = 3, y = 4;
        long optimisticHits, fallbacks;
        double distance() {
            long stamp = sl.tryOptimisticRead();
            double cx = x, cy = y;
            if (!sl.validate(stamp)) {
                fallbacks++;
                stamp = sl.readLock();
                try { cx = x; cy = y; } finally { sl.unlockRead(stamp); }
            } else optimisticHits++;
            return Math.hypot(cx, cy);
        }
        void move(double dx, double dy) { long st = sl.writeLock(); try { x += dx; y += dy; } finally { sl.unlockWrite(st); } }
    }

    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
