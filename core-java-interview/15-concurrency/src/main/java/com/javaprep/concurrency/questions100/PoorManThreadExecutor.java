package com.javaprep.concurrency.questions100;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The smallest useful thread pool: N workers taking tasks from one BlockingQueue.
 *
 * <p>Ported from 100-Java-Concurrency-questions / thread-pool-executor (Artem Prigoda) and fixed:
 * <ul>
 *   <li><b>shutdown() hung idle workers.</b> A worker already blocked in {@code tasks.take()} was never woken,
 *       so {@code awaitTermination} could wait forever. shutdown() now queues one "poison" task per
 *       worker; each worker exits when it takes one, after the real tasks queued before it.</li>
 *   <li><b>execute() accepted tasks after shutdown</b> (only submit() checked). Now every entry point
 *       rejects with {@link RejectedExecutionException}, like the JDK. A lock makes check-and-enqueue atomic.</li>
 *   <li><b>An Error killed the worker for good</b>: {@code catch (Exception ignore)} let Errors escape and the
 *       pool silently shrank. Workers now catch Throwable from tasks and keep running.</li>
 *   <li><b>shutdownNow()</b> now returns the tasks that never started, as ExecutorService does.</li>
 *   <li><b>shutdownNow()</b> relied only on interrupt(): a task that catches InterruptedException clears the
 *       flag, and the worker blocked in take() again forever. A volatile stop flag is checked after every task.</li>
 *   <li>{@code awaitTermination} uses {@code Thread.join(timeout)} instead of polling thread states every 100 ms.</li>
 *   <li>Worker threads are named, so thread dumps are readable.</li>
 * </ul>
 */
public class PoorManThreadExecutor {

    private static final Runnable POISON = () -> { };
    private static final AtomicInteger POOL_IDS = new AtomicInteger();

    private final List<Thread> threads;
    private final BlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
    private final Object stateLock = new Object();
    private final AtomicInteger failures = new AtomicInteger();
    private volatile boolean isShutdown;
    private volatile boolean stopNow;                                  // set by shutdownNow()

    public PoorManThreadExecutor(int amountThreads) {
        if (amountThreads <= 0) throw new IllegalArgumentException("amountThreads must be positive");
        int poolId = POOL_IDS.incrementAndGet();
        threads = new ArrayList<>(amountThreads);
        for (int i = 0; i < amountThreads; i++) {
            Thread thread = new Thread(this::workLoop, "poor-man-" + poolId + "-worker-" + i);
            threads.add(thread);
            thread.start();
        }
    }

    private void workLoop() {
        try {
            while (!stopNow) {
                Runnable task = tasks.take();                          // blocks; woken by a task, POISON or interrupt
                if (task == POISON || stopNow) return;
                try {
                    task.run();
                } catch (Throwable t) {                                // includes Errors: the worker must survive
                    failures.incrementAndGet();
                }
            }
        } catch (InterruptedException e) {
            // shutdownNow() interrupted an idle worker: exit
        }
    }

    public <T> Future<T> submit(Callable<T> task) {
        FutureTask<T> f = new FutureTask<>(task);                      // a FutureTask stores the task's exception itself
        execute(f);
        return f;
    }

    public Future<Void> submit(Runnable task) {
        FutureTask<Void> f = new FutureTask<>(task, null);
        execute(f);
        return f;
    }

    public void execute(Runnable command) {
        if (command == null) throw new NullPointerException();
        synchronized (stateLock) {                                     // no task can slip in after the poison pills
            if (isShutdown) throw new RejectedExecutionException("Pool has been shut down");
            tasks.add(command);
        }
    }

    /** Runs the already-queued tasks, then stops every worker (busy or idle). */
    public void shutdown() {
        synchronized (stateLock) {
            if (isShutdown) return;
            isShutdown = true;
            for (int i = 0; i < threads.size(); i++) tasks.add(POISON);
        }
    }

    /** Interrupts all workers and returns the tasks that never started. */
    public List<Runnable> shutdownNow() {
        List<Runnable> pending = new ArrayList<>();
        synchronized (stateLock) {
            isShutdown = true;
            stopNow = true;                                            // a task may swallow the interrupt, so use a flag too
            tasks.drainTo(pending);
            pending.removeIf(r -> r == POISON);
        }
        threads.forEach(Thread::interrupt);
        return pending;
    }

    public boolean isShutdown() { return isShutdown; }

    public boolean isTerminated() { return threads.stream().noneMatch(Thread::isAlive); }

    public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        for (Thread t : threads) {
            long remainingMs = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remainingMs <= 0) break;
            t.join(remainingMs);
        }
        return isTerminated();
    }

    /** Number of tasks that threw (a FutureTask's exception is kept in its Future and not counted). */
    public int failures() { return failures.get(); }

    /** Number of live worker threads. */
    public int liveWorkers() { return (int) threads.stream().filter(Thread::isAlive).count(); }
}
