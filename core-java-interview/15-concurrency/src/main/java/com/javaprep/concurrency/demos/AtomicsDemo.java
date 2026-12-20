package com.javaprep.concurrency.demos;

import java.lang.invoke.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * AtomicInteger (every method), AtomicReference, AtomicBoolean, arrays, field updaters, VarHandle,
 * ABA problem + AtomicStampedReference, AtomicMarkableReference, LongAdder vs AtomicLong contention,
 * LongAccumulator.
 * Run: java AtomicsDemo.java
 */
public class AtomicsDemo {
    static void p(String label, Object value) { System.out.printf("%-48s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        System.out.println("===== AtomicInteger: every method =====");
        AtomicInteger ai = new AtomicInteger(10);
        p("get()", ai.get());
        p("getAndIncrement() / now", ai.getAndIncrement() + " / " + ai.get());
        p("incrementAndGet()", ai.incrementAndGet());
        p("getAndDecrement() / decrementAndGet()", ai.getAndDecrement() + " / " + ai.decrementAndGet());
        p("getAndAdd(5) / addAndGet(5)", ai.getAndAdd(5) + " / " + ai.addAndGet(5));
        p("getAndSet(100)", ai.getAndSet(100) + " → " + ai.get());
        p("compareAndSet(100, 200)", ai.compareAndSet(100, 200) + " → " + ai.get());
        p("compareAndSet(100, 300) (stale expectation)", ai.compareAndSet(100, 300) + " → " + ai.get());
        p("compareAndExchange(999, 1) returns witness", ai.compareAndExchange(999, 1));
        p("updateAndGet(v -> v * 2)", ai.updateAndGet(v -> v * 2));
        p("getAndUpdate(v -> v + 1)", ai.getAndUpdate(v -> v + 1) + " → " + ai.get());
        p("accumulateAndGet(1000, Math::max)", ai.accumulateAndGet(1000, Math::max));
        p("getAndAccumulate(3, (a,b) -> a % b)", ai.getAndAccumulate(3, (a, b) -> a % b) + " → " + ai.get());
        ai.lazySet(7);
        p("lazySet(7) / setRelease / getAcquire", ai.get() + " / " + doRelease(ai) + " / " + ai.getAcquire());
        p("weakCompareAndSetVolatile(42, 43) (may fail spuriously)", ai.weakCompareAndSetVolatile(42, 43) + " → " + ai.get());

        System.out.println("\n===== CAS retry loop by hand =====");
        AtomicInteger capped = new AtomicInteger(95);
        for (int i = 0; i < 10; i++) addCapped(capped, 1, 100);
        p("10 × addCapped(1, max 100) from 95", capped.get());

        System.out.println("\n===== AtomicBoolean: run-once =====");
        AtomicBoolean initialized = new AtomicBoolean();
        AtomicInteger initRuns = new AtomicInteger();
        Thread[] ts = new Thread[8];
        for (int i = 0; i < ts.length; i++) { ts[i] = new Thread(() -> { if (initialized.compareAndSet(false, true)) initRuns.incrementAndGet(); }); ts[i].start(); }
        for (Thread t : ts) t.join();
        p("8 threads racing compareAndSet(false,true) → init runs", initRuns.get() + " ✔");

        System.out.println("\n===== AtomicReference: immutable state swap =====");
        record Range(int lo, int hi) { }
        AtomicReference<Range> range = new AtomicReference<>(new Range(0, 10));
        range.updateAndGet(r -> new Range(r.lo(), r.hi() + 5));
        p("updateAndGet extends range", range.get());
        p("getAndSet / compareAndSet by identity", range.getAndSet(new Range(1, 2)) + " → " + range.get());

        System.out.println("\n===== Atomic arrays & field updaters & VarHandle =====");
        AtomicIntegerArray arr = new AtomicIntegerArray(3);
        arr.incrementAndGet(1); arr.addAndGet(2, 10);
        p("AtomicIntegerArray", arr);
        Account acc = new Account();
        Account.BALANCE.addAndGet(acc, 500);
        p("AtomicLongFieldUpdater on volatile field", acc.balance);
        p("VarHandle getAndAdd on plain field", acc.viaVarHandle(25));

        System.out.println("\n===== ABA problem =====");
        String A = new String("A"), B = new String("B"), C = new String("C");
        AtomicReference<String> top = new AtomicReference<>(A);
        String seenByT1 = top.get();                                     // T1 reads A, then gets delayed
        top.set(B); top.set(A);                                          // T2: A → B → A
        p("plain CAS(A→C) after A→B→A succeeds?", top.compareAndSet(seenByT1, C) + "  ← ABA went unnoticed");
        AtomicStampedReference<String> stamped = new AtomicStampedReference<>(A, 0);
        String ref = stamped.getReference(); int stamp = stamped.getStamp();   // T1 reads (A, stamp 0)
        stamped.compareAndSet(A, B, 0, 1); stamped.compareAndSet(B, A, 1, 2);  // T2: A → B → A, stamp 0 → 2
        p("stamped CAS(A→C, expected stamp 0) succeeds?", stamped.compareAndSet(ref, C, stamp, stamp + 1) + "  ← ABA detected ✔ (stamp is " + stamped.getStamp() + ")");
        AtomicStampedReference<Integer> boxed = new AtomicStampedReference<>(1000, 0);
        p("TRAP: CAS compares REFERENCES (==): CAS(1000→1, ..)", boxed.compareAndSet(1000, 1, 0, 1) + "  ← two different Integer(1000) objects");
        AtomicMarkableReference<String> node = new AtomicMarkableReference<>("node", false);
        node.attemptMark("node", true);
        p("AtomicMarkableReference logical delete mark", node.isMarked());

        System.out.println("\n===== LongAdder vs AtomicLong under contention (8 threads × 2M increments) =====");
        int threads = 8, per = 2_000_000;
        AtomicLong al = new AtomicLong();
        LongAdder adder = new LongAdder();
        long tAl = time(threads, () -> { for (int i = 0; i < per; i++) al.incrementAndGet(); });
        long tAd = time(threads, () -> { for (int i = 0; i < per; i++) adder.increment(); });
        p("AtomicLong  total / time", al.get() + " / " + tAl + " ms");
        p("LongAdder   sum   / time", adder.sum() + " / " + tAd + " ms");
        p("speed-up", String.format("%.1fx (bigger with more cores)", (double) tAl / Math.max(1, tAd)));
        p("sumThenReset() / after", adder.sumThenReset() + " / " + adder.sum());
        LongAccumulator max = new LongAccumulator(Long::max, Long.MIN_VALUE);
        for (long x : new long[]{5, 99, 42}) max.accumulate(x);
        p("LongAccumulator(max)", max.get());
    }

    static int doRelease(AtomicInteger ai) { ai.setRelease(8); return ai.getPlain(); }

    static boolean addCapped(AtomicInteger a, int delta, int max) {
        while (true) {
            int cur = a.get();
            if (cur + delta > max) return false;
            if (a.compareAndSet(cur, cur + delta)) return true;      // lost the race → loop with fresh value
        }
    }

    static class Account {
        volatile long balance;
        static final AtomicLongFieldUpdater<Account> BALANCE = AtomicLongFieldUpdater.newUpdater(Account.class, "balance");
        long points;
        static final VarHandle POINTS;
        static { try { POINTS = MethodHandles.lookup().findVarHandle(Account.class, "points", long.class); } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); } }
        long viaVarHandle(long d) { POINTS.getAndAdd(this, d); return (long) POINTS.getVolatile(this); }
    }

    static long time(int threads, Runnable r) throws InterruptedException {
        Thread[] ts = new Thread[threads];
        CountDownLatch go = new CountDownLatch(1);
        for (int i = 0; i < threads; i++) { ts[i] = new Thread(() -> { try { go.await(); } catch (InterruptedException ignored) { } r.run(); }); ts[i].start(); }
        long t0 = System.nanoTime();
        go.countDown();
        for (Thread t : ts) t.join();
        return (System.nanoTime() - t0) / 1_000_000;
    }
}
