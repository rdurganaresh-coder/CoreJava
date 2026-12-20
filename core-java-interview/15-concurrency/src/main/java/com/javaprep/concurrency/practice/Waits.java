package com.javaprep.concurrency.practice;

/** Deterministic waiting for the review programs: poll a thread's state instead of guessing with sleep(). */
final class Waits {
    private Waits() { }

    /** Waits up to 5 s for {@code t} to reach {@code state}; returns whether it did. */
    static boolean awaitState(Thread t, Thread.State state) throws InterruptedException {
        long deadline = System.nanoTime() + 5_000_000_000L;
        while (t.getState() != state) {
            if (System.nanoTime() > deadline) return false;
            Thread.sleep(1);
        }
        return true;
    }
}
