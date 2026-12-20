package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

/**
 * Three LeetCode concurrency problems solved with Semaphores (+ a CyclicBarrier):
 *   1115 Print FooBar Alternately   – "foobarfoobar…"
 *   1116 Print Zero Even Odd        – "0102030405…"
 *   1117 Building H2O               – every group of 3 output characters is exactly 2 H + 1 O
 */
public class FooBarZeroEvenOddH2O {

    static final class FooBar {
        private final int n;
        private final Semaphore fooTurn = new Semaphore(1), barTurn = new Semaphore(0);
        FooBar(int n) { this.n = n; }
        void foo(Runnable printFoo) throws InterruptedException { for (int i = 0; i < n; i++) { fooTurn.acquire(); printFoo.run(); barTurn.release(); } }
        void bar(Runnable printBar) throws InterruptedException { for (int i = 0; i < n; i++) { barTurn.acquire(); printBar.run(); fooTurn.release(); } }
    }

    static final class ZeroEvenOdd {
        private final int n;
        private final Semaphore zero = new Semaphore(1), odd = new Semaphore(0), even = new Semaphore(0);
        ZeroEvenOdd(int n) { this.n = n; }
        void zero(IntConsumer print) throws InterruptedException {
            for (int i = 1; i <= n; i++) { zero.acquire(); print.accept(0); (i % 2 == 1 ? odd : even).release(); }
        }
        void even(IntConsumer print) throws InterruptedException { for (int i = 2; i <= n; i += 2) { even.acquire(); print.accept(i); zero.release(); } }
        void odd(IntConsumer print) throws InterruptedException { for (int i = 1; i <= n; i += 2) { odd.acquire(); print.accept(i); zero.release(); } }
    }

    static final class H2O {
        private final Semaphore hSlots = new Semaphore(2), oSlots = new Semaphore(1);
        private final CyclicBarrier molecule = new CyclicBarrier(3);       // the 3 atoms of one molecule meet here
        void hydrogen(Runnable releaseHydrogen) throws Exception {
            hSlots.acquire();
            try { molecule.await(); releaseHydrogen.run(); } finally { hSlots.release(); }
        }
        void oxygen(Runnable releaseOxygen) throws Exception {
            oSlots.acquire();
            try { molecule.await(); releaseOxygen.run(); } finally { oSlots.release(); }
        }
    }

    public static void main(String[] args) throws Exception {
        FooBar fb = new FooBar(5_000);
        StringBuffer s1 = new StringBuffer();
        Thread f = new Thread(() -> { try { fb.foo(() -> s1.append("foo")); } catch (InterruptedException ignored) { } });
        Thread b = new Thread(() -> { try { fb.bar(() -> s1.append("bar")); } catch (InterruptedException ignored) { } });
        f.start(); b.start(); f.join(); b.join();
        boolean ok1 = s1.toString().equals("foobar".repeat(5_000));
        System.out.println("1115 FooBar ×5000: " + s1.substring(0, 18) + "… " + (ok1 ? "✔" : "✘"));

        ZeroEvenOdd zeo = new ZeroEvenOdd(9);
        StringBuffer s2 = new StringBuffer();
        Thread z = new Thread(() -> { try { zeo.zero(s2::append); } catch (InterruptedException ignored) { } });
        Thread e = new Thread(() -> { try { zeo.even(s2::append); } catch (InterruptedException ignored) { } });
        Thread o = new Thread(() -> { try { zeo.odd(s2::append); } catch (InterruptedException ignored) { } });
        z.start(); e.start(); o.start(); z.join(); e.join(); o.join();
        boolean ok2 = s2.toString().equals("010203040506070809");
        System.out.println("1116 ZeroEvenOdd n=9: " + s2 + " " + (ok2 ? "✔" : "✘"));

        H2O h2o = new H2O();
        StringBuffer s3 = new StringBuffer();
        List<Thread> atoms = new ArrayList<>();
        String input = "HOH".repeat(500) + "OHH".repeat(500);           // 2000 H + 1000 O in mixed order
        for (char c : input.toCharArray()) atoms.add(new Thread(() -> {
            try { if (c == 'H') h2o.hydrogen(() -> s3.append('H')); else h2o.oxygen(() -> s3.append('O')); } catch (Exception ignored) { }
        }));
        Collections.shuffle(atoms);
        for (Thread t : atoms) t.start();
        for (Thread t : atoms) t.join();
        boolean ok3 = s3.length() == 3_000;
        for (int i = 0; i < s3.length(); i += 3) { String g = s3.substring(i, i + 3); ok3 &= g.chars().filter(ch -> ch == 'H').count() == 2; }
        System.out.println("1117 H2O, 3000 shuffled atom threads: every group of 3 = 2H+1O " + (ok3 ? "✔" : "✘") + "  (first molecules: " + s3.substring(0, 12) + ")");
        if (!(ok1 && ok2 && ok3)) throw new AssertionError();
    }
}
