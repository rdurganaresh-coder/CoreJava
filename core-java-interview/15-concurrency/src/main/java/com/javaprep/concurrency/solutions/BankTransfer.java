package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * Thread-safe bank transfers — a classic interview design question.
 *   transfer(from, to, amount) must be atomic (no money created/destroyed), must not deadlock when two threads
 *   transfer in opposite directions, and must reject overdrafts.
 * Solution: per-account ReentrantLock, acquired in a GLOBAL ORDER (by account id); balances checked under both locks.
 * Verification: 8 threads × 100k random transfers; total money is conserved; no negative balance; no deadlock.
 */
public class BankTransfer {
    static final class Account {
        final int id; private long balance; final ReentrantLock lock = new ReentrantLock();
        Account(int id, long b) { this.id = id; this.balance = b; }
        long balance() { lock.lock(); try { return balance; } finally { lock.unlock(); } }
    }

    static final AtomicLong rejected = new AtomicLong();

    static boolean transfer(Account from, Account to, long amount) {
        if (from == to || amount <= 0) return false;
        Account first = from.id < to.id ? from : to, second = first == from ? to : from;   // global lock order
        first.lock.lock();
        try {
            second.lock.lock();
            try {
                if (from.balance < amount) { rejected.incrementAndGet(); return false; }  // invariant: no overdraft
                from.balance -= amount;
                to.balance += amount;
                return true;
            } finally { second.lock.unlock(); }
        } finally { first.lock.unlock(); }
    }

    /** A consistent snapshot needs ALL locks (in order) — otherwise a transfer could be half-counted. */
    static long totalSnapshot(Account[] accts) {
        Account[] sorted = accts.clone();
        Arrays.sort(sorted, Comparator.comparingInt(a -> a.id));
        for (Account a : sorted) a.lock.lock();
        try { long s = 0; for (Account a : sorted) s += a.balance; return s; }
        finally { for (int i = sorted.length - 1; i >= 0; i--) sorted[i].lock.unlock(); }
    }

    public static void main(String[] args) throws Exception {
        int n = 10;
        Account[] accts = new Account[n];
        for (int i = 0; i < n; i++) accts[i] = new Account(i, 1_000);
        long initial = 10_000;
        AtomicInteger badSnapshots = new AtomicInteger();
        AtomicBoolean done = new AtomicBoolean();
        Thread auditor = new Thread(() -> { while (!done.get()) if (totalSnapshot(accts) != initial) badSnapshots.incrementAndGet(); });
        auditor.start();
        long t0 = System.nanoTime();
        try (ExecutorService pool = Executors.newFixedThreadPool(8)) {
            for (int t = 0; t < 8; t++) pool.submit(() -> {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                for (int k = 0; k < 100_000; k++) transfer(accts[r.nextInt(n)], accts[r.nextInt(n)], 1 + r.nextInt(300));
            });
        }
        done.set(true); auditor.join();
        long total = Arrays.stream(accts).mapToLong(Account::balance).sum();
        boolean noNegative = Arrays.stream(accts).allMatch(a -> a.balance() >= 0);
        System.out.printf("800,000 concurrent transfers in %d ms (%,d rejected for insufficient funds)%n", (System.nanoTime() - t0) / 1_000_000, rejected.get());
        System.out.println("total conserved: " + total + (total == initial ? " ✔" : " ✘") + ", no negative balance " + (noNegative ? "✔" : "✘")
                + ", auditor snapshots that saw a wrong total: " + badSnapshots.get() + (badSnapshots.get() == 0 ? " ✔" : " ✘"));
        if (total != initial || !noNegative || badSnapshots.get() != 0) throw new AssertionError();
    }
}
