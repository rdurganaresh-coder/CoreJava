package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.locks.*;

/**
 * K threads print 1..N in round-robin order: T0 prints 1, T1 prints 2, …, T(K-1) prints K, T0 prints K+1 …
 * (generalises "three threads print 1 2 3 1 2 3"). One lock, one Condition PER thread → wake exactly the next one.
 */
public class RoundRobinPrinter {
    public static List<String> run(int k, int n) throws InterruptedException {
        ReentrantLock lock = new ReentrantLock();
        Condition[] turn = new Condition[k];
        for (int i = 0; i < k; i++) turn[i] = lock.newCondition();
        int[] next = {1};
        List<String> out = new ArrayList<>();
        Thread[] ts = new Thread[k];
        for (int id = 0; id < k; id++) {
            final int me = id;
            ts[id] = new Thread(() -> {
                lock.lock();
                try {
                    while (true) {
                        while (next[0] <= n && (next[0] - 1) % k != me) turn[me].await();
                        if (next[0] > n) { turn[(me + 1) % k].signal(); return; }   // pass the "finished" signal along
                        out.add("T" + me + ":" + next[0]++);
                        turn[(me + 1) % k].signal();
                    }
                } catch (InterruptedException ignored) {
                } finally { lock.unlock(); }
            });
            ts[id].start();
        }
        for (Thread t : ts) t.join();
        return out;
    }

    public static void main(String[] args) throws Exception {
        List<String> out = run(3, 9);
        System.out.println("3 threads, 1..9 → " + out);
        List<String> big = run(5, 50_000);
        boolean ok = true;
        for (int i = 0; i < big.size(); i++) ok &= big.get(i).equals("T" + (i % 5) + ":" + (i + 1));
        System.out.println("5 threads, 1..50000 in perfect rotation: " + (ok && big.size() == 50_000 ? "✔" : "✘"));
        if (!ok) throw new AssertionError();
    }
}
