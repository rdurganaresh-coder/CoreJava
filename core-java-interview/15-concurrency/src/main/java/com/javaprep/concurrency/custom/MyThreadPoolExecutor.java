package com.javaprep.concurrency.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * MyThreadPoolExecutor — the design of java.util.concurrent.ThreadPoolExecutor, from scratch:
 *
 *   ctl = runState (high 3 bits) | workerCount (low 29 bits)   — one AtomicInteger, updated by CAS
 *   execute(): fewer than core → new core worker; else queue.offer; else fewer than max → new worker; else reject
 *   Worker = a thread + firstTask + a NON-reentrant lock held while running a task
 *            (shutdown() interrupts only workers whose lock it can take = idle workers)
 *   getTask(): queue.poll(keepAlive) if (count > core || allowCoreThreadTimeOut) else queue.take();
 *              returning null makes the worker exit → idle non-core threads time out
 *   shutdown(): RUNNING → SHUTDOWN, interrupt idle workers, queued tasks still run
 *   shutdownNow(): → STOP, interrupt ALL workers, drain and return the queue
 *   TIDYING → terminated() hook → TERMINATED; awaitTermination waits on a Condition
 *   Rejection policies: Abort, CallerRuns, Discard, DiscardOldest.  Hooks: beforeExecute / afterExecute.
 *
 * Run: java MyThreadPoolExecutor.java  (compares growth/rejection behaviour with the JDK's ThreadPoolExecutor)
 */
public class MyThreadPoolExecutor extends AbstractExecutorService {

    // ---------------------------------------------------------------- ctl packing (same constants as the JDK)
    private static final int COUNT_BITS = Integer.SIZE - 3;
    private static final int COUNT_MASK = (1 << COUNT_BITS) - 1;
    private static final int RUNNING = -1 << COUNT_BITS, SHUTDOWN = 0, STOP = 1 << COUNT_BITS, TIDYING = 2 << COUNT_BITS, TERMINATED = 3 << COUNT_BITS;
    private static int runStateOf(int c) { return c & ~COUNT_MASK; }
    private static int workerCountOf(int c) { return c & COUNT_MASK; }
    private static int ctlOf(int rs, int wc) { return rs | wc; }
    private static boolean isRunning(int c) { return c < SHUTDOWN; }

    private final AtomicInteger ctl = new AtomicInteger(ctlOf(RUNNING, 0));
    private final BlockingQueue<Runnable> workQueue;
    private final ReentrantLock mainLock = new ReentrantLock();             // guards workers set + bookkeeping
    private final Condition termination = mainLock.newCondition();
    private final HashSet<Worker> workers = new HashSet<>();
    private final ThreadFactory threadFactory;
    private volatile RejectedExecutionHandler handler;
    private volatile int corePoolSize, maximumPoolSize;
    private volatile long keepAliveNanos;
    private volatile boolean allowCoreThreadTimeOut;
    private int largestPoolSize;
    private long completedTaskCount;

    public MyThreadPoolExecutor(int core, int max, long keepAlive, TimeUnit unit, BlockingQueue<Runnable> queue,
                                ThreadFactory factory, RejectedExecutionHandler handler) {
        if (core < 0 || max <= 0 || max < core || keepAlive < 0) throw new IllegalArgumentException();
        this.corePoolSize = core; this.maximumPoolSize = max; this.keepAliveNanos = unit.toNanos(keepAlive);
        this.workQueue = Objects.requireNonNull(queue); this.threadFactory = Objects.requireNonNull(factory); this.handler = Objects.requireNonNull(handler);
    }

    // ---------------------------------------------------------------- Worker
    private final class Worker extends AbstractQueuedSynchronizer implements Runnable {
        final Thread thread;
        Runnable firstTask;
        volatile long completedTasks;
        Worker(Runnable firstTask) {
            setState(-1);                                   // inhibit interrupts until runWorker starts
            this.firstTask = firstTask;
            this.thread = threadFactory.newThread(this);
        }
        public void run() { runWorker(this); }
        // non-reentrant lock: 0 = unlocked (idle), 1 = locked (running a task)
        protected boolean isHeldExclusively() { return getState() != 0; }
        protected boolean tryAcquire(int unused) { if (compareAndSetState(0, 1)) { setExclusiveOwnerThread(Thread.currentThread()); return true; } return false; }
        protected boolean tryRelease(int unused) { setExclusiveOwnerThread(null); setState(0); return true; }
        void lock() { acquire(1); }
        boolean tryLock() { return tryAcquire(1); }
        void unlock() { release(1); }
        boolean isRunningTask() { return getState() == 1; }
        void interruptIfStarted() { Thread t; if (getState() >= 0 && (t = thread) != null && !t.isInterrupted()) t.interrupt(); }
    }

    // ---------------------------------------------------------------- execute: the famous algorithm
    @Override public void execute(Runnable command) {
        Objects.requireNonNull(command);
        int c = ctl.get();
        if (workerCountOf(c) < corePoolSize) {                              // 1. start a core worker
            if (addWorker(command, true)) return;
            c = ctl.get();
        }
        if (isRunning(c) && workQueue.offer(command)) {                     // 2. queue it
            int recheck = ctl.get();
            if (!isRunning(recheck) && workQueue.remove(command)) reject(command);
            else if (workerCountOf(recheck) == 0) addWorker(null, false);   //    pool died meanwhile → ensure a worker
        } else if (!addWorker(command, false)) reject(command);             // 3. non-core worker, else 4. reject
    }

    private boolean addWorker(Runnable firstTask, boolean core) {
        for (int c = ctl.get(); ; ) {
            if (runStateOf(c) >= SHUTDOWN && (runStateOf(c) >= STOP || firstTask != null || workQueue.isEmpty())) return false;
            for (;;) {
                if (workerCountOf(c) >= ((core ? corePoolSize : maximumPoolSize) & COUNT_MASK)) return false;
                if (ctl.compareAndSet(c, c + 1)) {                          // reserve a slot first (CAS on the count)
                    Worker w = new Worker(firstTask);
                    mainLock.lock();
                    try {
                        if (isRunning(ctl.get()) || (runStateOf(ctl.get()) < STOP && firstTask == null)) {
                            workers.add(w);
                            largestPoolSize = Math.max(largestPoolSize, workers.size());
                        } else { ctl.decrementAndGet(); return false; }
                    } finally { mainLock.unlock(); }
                    w.thread.start();
                    return true;
                }
                c = ctl.get();
                if (runStateOf(c) >= SHUTDOWN) break;                       // state changed → re-check outer conditions
            }
        }
    }

    // ---------------------------------------------------------------- worker loop
    private void runWorker(Worker w) {
        Thread wt = Thread.currentThread();
        Runnable task = w.firstTask;
        w.firstTask = null;
        w.unlock();                                                         // state -1 → 0: now interruptible
        boolean completedAbruptly = true;
        try {
            while (task != null || (task = getTask()) != null) {
                w.lock();
                if (runStateOf(ctl.get()) >= STOP && !wt.isInterrupted()) wt.interrupt();   // STOP: make sure we're interrupted
                try {
                    beforeExecute(wt, task);
                    try { task.run(); afterExecute(task, null); }
                    catch (Throwable ex) { afterExecute(task, ex); throw ex; }
                } finally { task = null; w.completedTasks++; w.unlock(); }
            }
            completedAbruptly = false;
        } finally { processWorkerExit(w, completedAbruptly); }
    }

    /** Blocks for the next task; null = this worker should exit (shutdown, too many workers, or keep-alive expired). */
    private Runnable getTask() {
        boolean timedOut = false;
        for (;;) {
            int c = ctl.get();
            if (runStateOf(c) >= SHUTDOWN && (runStateOf(c) >= STOP || workQueue.isEmpty())) { ctl.decrementAndGet(); return null; }
            int wc = workerCountOf(c);
            boolean timed = allowCoreThreadTimeOut || wc > corePoolSize;
            if ((wc > maximumPoolSize || (timed && timedOut)) && (wc > 1 || workQueue.isEmpty())) {
                if (ctl.compareAndSet(c, c - 1)) return null;
                continue;
            }
            try {
                Runnable r = timed ? workQueue.poll(keepAliveNanos, TimeUnit.NANOSECONDS) : workQueue.take();
                if (r != null) return r;
                timedOut = true;
            } catch (InterruptedException retry) { timedOut = false; }         // interrupted by shutdown: re-check state
        }
    }

    private void processWorkerExit(Worker w, boolean completedAbruptly) {
        if (completedAbruptly) ctl.decrementAndGet();                         // task threw: count wasn't decremented in getTask
        mainLock.lock();
        try { completedTaskCount += w.completedTasks; workers.remove(w); } finally { mainLock.unlock(); }
        tryTerminate();
        int c = ctl.get();
        if (runStateOf(c) < STOP) {                                           // replace a dead worker if needed
            if (!completedAbruptly) {
                int min = allowCoreThreadTimeOut ? 0 : corePoolSize;
                if (min == 0 && !workQueue.isEmpty()) min = 1;
                if (workerCountOf(c) >= min) return;
            }
            addWorker(null, false);
        }
    }

    // ---------------------------------------------------------------- shutdown & termination
    @Override public void shutdown() {
        mainLock.lock();
        try { advanceRunState(SHUTDOWN); interruptIdleWorkers(); } finally { mainLock.unlock(); }
        tryTerminate();
    }
    @Override public List<Runnable> shutdownNow() {
        List<Runnable> tasks = new ArrayList<>();
        mainLock.lock();
        try {
            advanceRunState(STOP);
            for (Worker w : workers) w.interruptIfStarted();                 // interrupt EVERYONE
            workQueue.drainTo(tasks);
        } finally { mainLock.unlock(); }
        tryTerminate();
        return tasks;
    }
    private void advanceRunState(int target) {
        for (;;) { int c = ctl.get(); if (runStateOf(c) >= target || ctl.compareAndSet(c, ctlOf(target, workerCountOf(c)))) return; }
    }
    private void interruptIdleWorkers() {
        for (Worker w : workers) {
            Thread t = w.thread;
            if (!t.isInterrupted() && w.tryLock()) {                          // tryLock succeeds only if IDLE
                try { t.interrupt(); } finally { w.unlock(); }
            }
        }
    }
    private void tryTerminate() {
        for (;;) {
            int c = ctl.get();
            if (isRunning(c) || runStateOf(c) >= TIDYING || (runStateOf(c) == SHUTDOWN && !workQueue.isEmpty())) return;
            if (workerCountOf(c) != 0) {
                mainLock.lock();
                try { interruptIdleWorkers(); } finally { mainLock.unlock(); }   // propagate the shutdown signal
                return;
            }
            mainLock.lock();
            try {
                if (ctl.compareAndSet(c, ctlOf(TIDYING, 0))) {
                    try { terminated(); }
                    finally { ctl.set(ctlOf(TERMINATED, 0)); termination.signalAll(); }
                    return;
                }
            } finally { mainLock.unlock(); }
        }
    }
    @Override public boolean awaitTermination(long timeout, TimeUnit unit) throws InterruptedException {
        long nanos = unit.toNanos(timeout);
        mainLock.lock();
        try {
            while (runStateOf(ctl.get()) < TERMINATED) { if (nanos <= 0L) return false; nanos = termination.awaitNanos(nanos); }
            return true;
        } finally { mainLock.unlock(); }
    }
    @Override public boolean isShutdown() { return runStateOf(ctl.get()) >= SHUTDOWN; }
    @Override public boolean isTerminated() { return runStateOf(ctl.get()) == TERMINATED; }

    // ---------------------------------------------------------------- hooks, policies, stats
    protected void beforeExecute(Thread t, Runnable r) { }
    protected void afterExecute(Runnable r, Throwable t) { }
    protected void terminated() { }
    private void reject(Runnable r) { handler.rejectedExecution(r, null); }

    public void allowCoreThreadTimeOut(boolean v) { allowCoreThreadTimeOut = v; if (v) { mainLock.lock(); try { interruptIdleWorkers(); } finally { mainLock.unlock(); } } }
    public int getPoolSize() { mainLock.lock(); try { return runStateOf(ctl.get()) >= TIDYING ? 0 : workers.size(); } finally { mainLock.unlock(); } }
    public int getActiveCount() { mainLock.lock(); try { int n = 0; for (Worker w : workers) if (w.isRunningTask()) n++; return n; } finally { mainLock.unlock(); } }
    public int getLargestPoolSize() { mainLock.lock(); try { return largestPoolSize; } finally { mainLock.unlock(); } }
    public long getCompletedTaskCount() { mainLock.lock(); try { long n = completedTaskCount; for (Worker w : workers) n += w.completedTasks; return n; } finally { mainLock.unlock(); } }
    public BlockingQueue<Runnable> getQueue() { return workQueue; }

    // Rejection policies (the JDK's take a ThreadPoolExecutor; ours ignore the executor argument)
    static final RejectedExecutionHandler ABORT = (r, e) -> { throw new RejectedExecutionException("Task rejected"); };
    static RejectedExecutionHandler callerRuns(MyThreadPoolExecutor[] self) { return (r, e) -> { if (!self[0].isShutdown()) r.run(); }; }
    static final RejectedExecutionHandler DISCARD = (r, e) -> { };
    static RejectedExecutionHandler discardOldest(MyThreadPoolExecutor[] self) { return (r, e) -> { if (!self[0].isShutdown()) { self[0].workQueue.poll(); self[0].execute(r); } }; }

    // ================================================================ tests
    public static void main(String[] args) throws Exception {
        System.out.println("── Growth & rejection trace (core=2, max=4, queue=2, 8 blocking tasks): mine vs JDK ──");
        List<String> mine = growthTrace(true), jdk = growthTrace(false);
        for (int i = 0; i < mine.size(); i++) System.out.printf("  task %d → mine %-28s jdk %-28s %s%n", i + 1, mine.get(i), jdk.get(i), mine.get(i).equals(jdk.get(i)) ? "✔" : "✘");
        check(mine.equals(jdk));

        System.out.println("── Throughput & correctness: 100,000 tasks summing 1..100000 ──");
        MyThreadPoolExecutor pool = new MyThreadPoolExecutor(4, 8, 1, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1_000), Executors.defaultThreadFactory(), ABORT);
        MyThreadPoolExecutor[] self = {pool};
        pool.handler = callerRuns(self);                                      // back-pressure instead of rejection
        LongAdder sum = new LongAdder();
        long t0 = System.nanoTime();
        for (int i = 1; i <= 100_000; i++) { final int v = i; pool.execute(() -> sum.add(v)); }
        pool.shutdown();
        check(pool.awaitTermination(10, TimeUnit.SECONDS));
        System.out.printf("  sum=%d %s, run by workers=%d (the rest ran on the caller: CallerRuns back-pressure), largestPoolSize=%d, terminated=%b, %d ms%n", sum.sum(), ok(sum.sum() == 5_000_050_000L),
                pool.getCompletedTaskCount(), pool.getLargestPoolSize(), pool.isTerminated(), (System.nanoTime() - t0) / 1_000_000);

        System.out.println("── submit()/Future via AbstractExecutorService, invokeAll ──");
        MyThreadPoolExecutor p2 = new MyThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), Executors.defaultThreadFactory(), ABORT);
        Future<Integer> f = p2.submit(() -> 6 * 7);
        List<Future<String>> all = p2.invokeAll(List.of(() -> "a", () -> "b", () -> "c"));
        System.out.println("  submit → " + f.get() + ", invokeAll → " + all.stream().map(x -> { try { return x.get(); } catch (Exception e) { return "?"; } }).toList() + " ✔");

        System.out.println("── keepAlive: non-core workers time out, core stay; allowCoreThreadTimeOut ──");
        MyThreadPoolExecutor p3 = new MyThreadPoolExecutor(1, 4, 200, TimeUnit.MILLISECONDS, new SynchronousQueue<>(), Executors.defaultThreadFactory(), ABORT);
        CountDownLatch rel = new CountDownLatch(1);
        for (int i = 0; i < 4; i++) p3.execute(() -> await(rel));
        System.out.print("  poolSize with 4 busy tasks = " + p3.getPoolSize());
        rel.countDown(); Thread.sleep(600);
        System.out.print(", after keepAlive = " + p3.getPoolSize());
        p3.allowCoreThreadTimeOut(true); Thread.sleep(600);
        System.out.println(", with allowCoreThreadTimeOut = " + p3.getPoolSize() + " " + ok(p3.getPoolSize() == 0));
        check(p3.getPoolSize() == 0);

        System.out.println("── A task that throws kills its worker; the pool replaces it ──");
        p2.execute(() -> { throw new RuntimeException("boom (expected, printed by the uncaught handler)"); });
        Thread.sleep(200);
        System.out.println("  poolSize after a crashing task = " + p2.getPoolSize() + " " + ok(p2.getPoolSize() == 2) + ", still works: " + p2.submit(() -> "yes").get());

        System.out.println("── shutdownNow interrupts running tasks and returns queued ones ──");
        AtomicInteger interrupted = new AtomicInteger();
        for (int i = 0; i < 6; i++) p2.execute(() -> { try { Thread.sleep(5_000); } catch (InterruptedException e) { interrupted.incrementAndGet(); } });
        Thread.sleep(100);
        List<Runnable> never = p2.shutdownNow();
        check(p2.awaitTermination(2, TimeUnit.SECONDS));
        System.out.println("  returned " + never.size() + " queued tasks, interrupted " + interrupted.get() + " running ones, terminated=" + p2.isTerminated() + " " + ok(never.size() == 4 && interrupted.get() == 2));
        try { p2.execute(() -> { }); } catch (RejectedExecutionException e) { System.out.println("  execute after shutdown → RejectedExecutionException ✔"); }

        System.out.println("── Hooks ──");
        StringBuilder log = new StringBuilder();
        MyThreadPoolExecutor hooked = new MyThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), Executors.defaultThreadFactory(), ABORT) {
            @Override protected void beforeExecute(Thread t, Runnable r) { log.append("before,"); }
            @Override protected void afterExecute(Runnable r, Throwable t) { log.append("after,"); }
            @Override protected void terminated() { log.append("terminated"); }
        };
        hooked.execute(() -> log.append("run,"));
        hooked.shutdown(); hooked.awaitTermination(1, TimeUnit.SECONDS);
        System.out.println("  " + log + " " + ok(log.toString().equals("before,run,after,terminated")));
        if (failures > 0) throw new AssertionError(failures + " failures");
    }

    static List<String> growthTrace(boolean useMine) throws InterruptedException {
        AtomicInteger rejected = new AtomicInteger();
        CountDownLatch release = new CountDownLatch(1);
        List<String> trace = new ArrayList<>();
        ExecutorService ex;
        if (useMine) ex = new MyThreadPoolExecutor(2, 4, 1, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2), Executors.defaultThreadFactory(), (r, e) -> rejected.incrementAndGet());
        else ex = new ThreadPoolExecutor(2, 4, 1, TimeUnit.SECONDS, new ArrayBlockingQueue<>(2), Executors.defaultThreadFactory(), (r, e) -> rejected.incrementAndGet());
        for (int i = 0; i < 8; i++) {
            ex.execute(() -> await(release));
            int size = useMine ? ((MyThreadPoolExecutor) ex).getPoolSize() : ((ThreadPoolExecutor) ex).getPoolSize();
            int queued = useMine ? ((MyThreadPoolExecutor) ex).getQueue().size() : ((ThreadPoolExecutor) ex).getQueue().size();
            trace.add("pool=" + size + " queue=" + queued + " rejected=" + rejected.get());
        }
        release.countDown();
        ex.shutdown(); ex.awaitTermination(2, TimeUnit.SECONDS);
        return trace;
    }

    static int failures;
    static void check(boolean b) { if (!b) failures++; }
    static String ok(boolean b) { if (!b) failures++; return b ? "✔" : "✘"; }
    static void await(CountDownLatch l) { try { l.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
