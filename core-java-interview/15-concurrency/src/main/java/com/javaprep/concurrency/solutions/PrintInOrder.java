package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;

/**
 * LeetCode 1114 "Print in Order": three threads call first(), second(), third() in ANY order;
 * output must always be "firstsecondthird".
 * Solution: two CountDownLatches (or Semaphores starting at 0) form a happens-before chain.
 */
public class PrintInOrder {
    private final CountDownLatch firstDone = new CountDownLatch(1), secondDone = new CountDownLatch(1);

    public void first(Runnable printFirst) { printFirst.run(); firstDone.countDown(); }
    public void second(Runnable printSecond) throws InterruptedException { firstDone.await(); printSecond.run(); secondDone.countDown(); }
    public void third(Runnable printThird) throws InterruptedException { secondDone.await(); printThird.run(); }

    public static void main(String[] args) throws Exception {
        int bad = 0;
        for (int trial = 0; trial < 2_000; trial++) {
            PrintInOrder p = new PrintInOrder();
            StringBuffer out = new StringBuffer();
            List<Thread> ts = new ArrayList<>(List.of(
                    new Thread(() -> p.first(() -> out.append("first"))),
                    new Thread(() -> { try { p.second(() -> out.append("second")); } catch (InterruptedException ignored) { } }),
                    new Thread(() -> { try { p.third(() -> out.append("third")); } catch (InterruptedException ignored) { } })));
            Collections.shuffle(ts);                                   // start in random order
            for (Thread t : ts) t.start();
            for (Thread t : ts) t.join();
            if (!out.toString().equals("firstsecondthird")) bad++;
        }
        System.out.println("2,000 trials with random start order, wrong outputs: " + bad + (bad == 0 ? " ✔" : " ✘"));
        if (bad > 0) throw new AssertionError();
    }
}
