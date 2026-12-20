package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.locks.*;

/**
 * LeetCode 1195 Fizz Buzz Multithreaded: 4 threads — fizz(), buzz(), fizzbuzz(), number() — together print
 * the FizzBuzz sequence 1..n. Each thread waits until the shared counter is "its kind", prints, advances, signalAll.
 */
public class FizzBuzzMultithreaded {
    private final int n;
    private int i = 1;
    private final ReentrantLock lock = new ReentrantLock();
    private final Condition changed = lock.newCondition();
    FizzBuzzMultithreaded(int n) { this.n = n; }

    private interface Kind { boolean matches(int x); }
    private void work(Kind kind, java.util.function.IntConsumer action) throws InterruptedException {
        lock.lock();
        try {
            while (true) {
                while (i <= n && !kind.matches(i)) changed.await();
                if (i > n) { changed.signalAll(); return; }
                action.accept(i++);
                changed.signalAll();                   // 4 different conditions-of-interest share one Condition → signalAll
            }
        } finally { lock.unlock(); }
    }
    void fizz(Runnable p) throws InterruptedException { work(x -> x % 3 == 0 && x % 5 != 0, x -> p.run()); }
    void buzz(Runnable p) throws InterruptedException { work(x -> x % 5 == 0 && x % 3 != 0, x -> p.run()); }
    void fizzbuzz(Runnable p) throws InterruptedException { work(x -> x % 15 == 0, x -> p.run()); }
    void number(java.util.function.IntConsumer p) throws InterruptedException { work(x -> x % 3 != 0 && x % 5 != 0, p); }

    public static void main(String[] args) throws Exception {
        int n = 3_000;
        FizzBuzzMultithreaded fb = new FizzBuzzMultithreaded(n);
        List<String> out = Collections.synchronizedList(new ArrayList<>());
        Thread[] ts = {
            new Thread(() -> { try { fb.fizz(() -> out.add("fizz")); } catch (InterruptedException ignored) { } }),
            new Thread(() -> { try { fb.buzz(() -> out.add("buzz")); } catch (InterruptedException ignored) { } }),
            new Thread(() -> { try { fb.fizzbuzz(() -> out.add("fizzbuzz")); } catch (InterruptedException ignored) { } }),
            new Thread(() -> { try { fb.number(x -> out.add(String.valueOf(x))); } catch (InterruptedException ignored) { } })};
        for (Thread t : ts) t.start();
        for (Thread t : ts) t.join();
        List<String> expected = new ArrayList<>();
        for (int x = 1; x <= n; x++) expected.add(x % 15 == 0 ? "fizzbuzz" : x % 3 == 0 ? "fizz" : x % 5 == 0 ? "buzz" : String.valueOf(x));
        System.out.println(out.subList(0, 15) + " … (" + n + " items) " + (out.equals(expected) ? "✔" : "✘"));
        if (!out.equals(expected)) throw new AssertionError();
    }
}
