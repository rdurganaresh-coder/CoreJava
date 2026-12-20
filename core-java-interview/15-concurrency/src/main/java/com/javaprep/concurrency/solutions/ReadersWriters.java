package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * Readers–writers problem, three policies:
 *   readers-preference (classic semaphores, Courtois 1971) — writers can STARVE while readers keep arriving
 *   ReentrantReadWriteLock non-fair — a queued writer blocks NEW readers (avoids writer starvation)
 *   ReentrantReadWriteLock fair      — FIFO
 * Each run: 6 readers keep reading for 1.5 s; one writer tries to write 20 times. We report how many writes got through.
 */
public class ReadersWriters {
    interface RW { void read(Runnable r) throws InterruptedException; void write(Runnable r) throws InterruptedException; }

    /** Classic readers-preference: the first reader locks out writers, the last reader lets them in. */
    static final class ReadersPreference implements RW {
        private final Semaphore resource = new Semaphore(1), mutex = new Semaphore(1);
        private int readers;
        public void read(Runnable r) throws InterruptedException {
            mutex.acquire(); if (++readers == 1) resource.acquire(); mutex.release();
            try { r.run(); }
            finally { mutex.acquire(); if (--readers == 0) resource.release(); mutex.release(); }
        }
        public void write(Runnable r) throws InterruptedException { resource.acquire(); try { r.run(); } finally { resource.release(); } }
    }
    static final class Rrwl implements RW {
        private final ReentrantReadWriteLock rw;
        Rrwl(boolean fair) { rw = new ReentrantReadWriteLock(fair); }
        public void read(Runnable r) { rw.readLock().lock(); try { r.run(); } finally { rw.readLock().unlock(); } }
        public void write(Runnable r) { rw.writeLock().lock(); try { r.run(); } finally { rw.writeLock().unlock(); } }
    }

    public static void main(String[] args) throws Exception {
        Map<String, RW> impls = new LinkedHashMap<>();
        impls.put("readers-preference (semaphores)", new ReadersPreference());
        impls.put("ReentrantReadWriteLock (non-fair)", new Rrwl(false));
        impls.put("ReentrantReadWriteLock (fair)", new Rrwl(true));
        for (var e : impls.entrySet()) {
            RW rw = e.getValue();
            AtomicBoolean stop = new AtomicBoolean();
            AtomicInteger readersInside = new AtomicInteger(), violations = new AtomicInteger();
            AtomicLong reads = new AtomicLong();
            List<Thread> readers = new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                Thread t = new Thread(() -> {
                    while (!stop.get()) {
                        try { rw.read(() -> { readersInside.incrementAndGet(); busy(200_000); reads.incrementAndGet(); readersInside.decrementAndGet(); }); }
                        catch (InterruptedException ex) { return; }
                    }
                });
                t.setDaemon(true); readers.add(t); t.start();
            }
            AtomicInteger writes = new AtomicInteger();
            Thread writer = new Thread(() -> {
                for (int i = 0; i < 20 && !stop.get(); i++) {
                    try { rw.write(() -> { if (readersInside.get() != 0) violations.incrementAndGet(); writes.incrementAndGet(); }); }
                    catch (InterruptedException ex) { return; }
                }
            });
            writer.setDaemon(true);
            writer.start();
            writer.join(1_500);
            stop.set(true);
            for (Thread t : readers) t.join(1_000);
            System.out.printf("%-36s writes completed %2d/20 (limit 1.5 s), reads while the writer ran %,d, exclusivity violations %d %s%n",
                    e.getKey(), writes.get(), reads.get(), violations.get(), writes.get() < 20 ? "← writer starved" : "✔");
            if (violations.get() != 0) throw new AssertionError();
        }
    }
    static void busy(int n) { long x = 0; for (int i = 0; i < n; i++) x += i; if (x == 42) System.out.print(""); }
}
