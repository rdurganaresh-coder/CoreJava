package com.javaprep.concurrency.practice;

import com.javaprep.common.Check;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static com.javaprep.concurrency.practice.Waits.awaitState;

/**
 * concurrency-in-practice, part 1: the six {@link Thread.State}s.
 *
 * <p>Ported from {@code thread_states/Main}. The original walked one thread through NEW → RUNNABLE →
 * TIMED_WAITING → WAITING → TERMINATED using {@code sleep(500)} and {@code sleep(2000)} and hoping the
 * other thread was where it expected. That is timing-dependent and never shows BLOCKED. Here every
 * state is reached deterministically with latches and state polling, and the original's two hidden
 * pitfalls (locking on a String literal, lost notifications) are demonstrated.
 */
public class ThreadStatesWalkthrough {

    /** Another "class" that also locks on the literal "object", as library code might. */
    static final class SomeOtherComponent {
        static final String LOCK = "object";                           // interned: the SAME object as every "object" literal
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. The six states, each reached deterministically");
        Object monitor = new Object();
        AtomicBoolean spin = new AtomicBoolean(true);
        CountDownLatch atGate = new CountDownLatch(1), gate = new CountDownLatch(1), release = new CountDownLatch(1);

        Thread t = new Thread(() -> {
            while (spin.get()) Thread.onSpinWait();                    // RUNNABLE: busy on the CPU
            try {
                Thread.sleep(10_000);                                  // TIMED_WAITING (interrupted below)
            } catch (InterruptedException expected) { }
            synchronized (monitor) {
                try {
                    monitor.wait();                                    // WAITING: releases the monitor
                } catch (InterruptedException ignored) { }
            }
            try {
                atGate.countDown();
                gate.await();                                          // main grabs the monitor meanwhile
            } catch (InterruptedException ignored) { }
            synchronized (monitor) { }                                 // BLOCKED: main holds it
            try { release.await(); } catch (InterruptedException ignored) { }
        }, "walker");

        Check.eq("after new Thread(...)", t.getState(), Thread.State.NEW);
        t.start();
        Check.eq("spinning on a flag", awaitState(t, Thread.State.RUNNABLE), true);
        spin.set(false);
        Check.eq("inside Thread.sleep(10_000)", awaitState(t, Thread.State.TIMED_WAITING), true);
        t.interrupt();                                                 // wake it from sleep
        Check.eq("inside monitor.wait()", awaitState(t, Thread.State.WAITING), true);
        synchronized (monitor) { monitor.notifyAll(); }
        atGate.await();
        synchronized (monitor) {
            gate.countDown();
            Check.eq("entering synchronized while main holds the monitor", awaitState(t, Thread.State.BLOCKED), true);
        }
        Check.eq("waiting on a CountDownLatch is WAITING too", awaitState(t, Thread.State.WAITING), true);
        release.countDown();
        t.join();
        Check.eq("after run() returns", t.getState(), Thread.State.TERMINATED);
        // Note: a thread notified inside wait() is BLOCKED only once it actually competes for the monitor;
        // HotSpot may keep it parked (WAITING) until the notifier exits, so that moment is not a reliable test.
        Check.throwsEx("start() twice", IllegalThreadStateException.class, () -> { t.start(); return null; });

        Check.section("2. Pitfall in the original: synchronized on a String literal");
        String object = "object";                                      // exactly what thread_states/Main did
        Check.eq("\"object\" literal here == literal in another class", object == SomeOtherComponent.LOCK, true);
        CountDownLatch held = new CountDownLatch(1), done = new CountDownLatch(1);
        Thread other = new Thread(() -> {
            synchronized (SomeOtherComponent.LOCK) {                   // unrelated code takes "its own" lock…
                held.countDown();
                try { done.await(); } catch (InterruptedException ignored) { }
            }
        }, "other-component");
        other.start();
        held.await();
        Thread mine = new Thread(() -> { synchronized (object) { } }, "my-code");
        mine.start();
        Check.eq("…and blocks our thread: it is the same monitor", awaitState(mine, Thread.State.BLOCKED), true);
        done.countDown();
        other.join();
        mine.join();
        // Fix: lock on a private final Object nobody else can reach:  private final Object lock = new Object();

        Check.section("3. wait/notify rules the original relied on");
        Check.throwsEx("wait() without holding the monitor", IllegalMonitorStateException.class, () -> { monitor.wait(); return null; });
        Check.throwsEx("notifyAll() without holding the monitor", IllegalMonitorStateException.class, () -> { monitor.notifyAll(); return null; });

        Object lost = new Object();
        synchronized (lost) { lost.notifyAll(); }                      // notify BEFORE anyone waits…
        AtomicReference<Boolean> flagAfterInterrupt = new AtomicReference<>();
        Thread late = new Thread(() -> {
            synchronized (lost) {
                try {
                    lost.wait();                                       // …so this waits forever
                } catch (InterruptedException e) {
                    flagAfterInterrupt.set(Thread.currentThread().isInterrupted());
                }
            }
        }, "late-waiter");
        late.start();
        Check.eq("a notify sent before wait() is lost: still WAITING", awaitState(late, Thread.State.WAITING), true);
        late.interrupt();
        late.join();
        Check.eq("interrupt ends the wait; the flag is CLEARED when the exception is thrown", flagAfterInterrupt.get(), false);
        // Fix: wait for a CONDITION in a loop (while (!ready) lock.wait();), never for "a notification".
        Check.summary();
    }
}
