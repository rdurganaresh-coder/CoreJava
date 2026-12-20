package com.javaprep.concurrency.interview;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;

/**
 * "What is the output?" — deterministic concurrency puzzles asked in interviews.
 * Every answer in notes/19 comes from running this file (Java 21).
 * Run: java TrickyOutputs.java
 */
public class TrickyOutputs {
    static int n = 0;
    static void q(String code, Object result) { System.out.printf("Q%-2d %-66s => %s%n", ++n, code, result); }
    interface Action { Object run() throws Exception; }
    static String ex(Action a) {
        try { Object r = a.run(); return r == null ? "no exception" : String.valueOf(r); }
        catch (Exception e) { return e.getClass().getSimpleName(); }
    }

    public static void main(String[] args) throws Exception {
        // ---------------- Thread basics
        String[] where = new String[1];
        Thread t = new Thread(() -> where[0] = Thread.currentThread().getName(), "worker");
        t.run();
        q("new Thread(r, \"worker\").run() → name seen inside r", where[0]);
        q("calling start() twice", ex(() -> { Thread x = new Thread(() -> { }); x.start(); x.join(); x.start(); return null; }));
        q("setDaemon(true) AFTER start()", ex(() -> { Thread x = new Thread(() -> sleep(100)); x.start(); x.setDaemon(true); return null; }));
        q("Thread.ofVirtual().unstarted(r).setDaemon(false)", ex(() -> { Thread.ofVirtual().unstarted(() -> { }).setDaemon(false); return null; }));
        Thread v = Thread.ofVirtual().unstarted(() -> { }); v.setPriority(Thread.MAX_PRIORITY);
        q("virtual thread setPriority(10) → getPriority()", v.getPriority());
        Thread[] child = new Thread[1];
        Thread d = new Thread(() -> child[0] = new Thread(() -> { }));
        d.setDaemon(true); d.start(); d.join();
        q("thread created BY a daemon thread → isDaemon()", child[0].isDaemon());
        long t0 = System.nanoTime(); Thread.currentThread().join(100);
        q("Thread.currentThread().join(100) (joining yourself)", "returns after ~" + (System.nanoTime() - t0) / 1_000_000 + " ms (join() without timeout = hang forever)");

        // ---------------- interrupts
        Thread.currentThread().interrupt();
        q("interrupt(); Thread.interrupted(); Thread.interrupted()", Thread.interrupted() + ", " + Thread.interrupted());
        Thread.currentThread().interrupt();
        String sleepRes = ex(() -> { Thread.sleep(1000); return null; });
        q("interrupt() then sleep(1000) → result, flag afterwards", sleepRes + ", " + Thread.currentThread().isInterrupted());
        Thread.currentThread().interrupt();
        q("interrupt() then new ArrayBlockingQueue<>(1).take()", ex(() -> new ArrayBlockingQueue<Integer>(1).take()));
        Thread.currentThread().interrupt();
        LockSupport.park();
        q("interrupt() then LockSupport.park() → returns? flag?", "returns immediately, flag=" + Thread.interrupted());

        // ---------------- monitors
        Object o = new Object();
        q("o.wait() without synchronized(o)", ex(() -> { o.wait(); return null; }));
        q("o.notify() without synchronized(o)", ex(() -> { o.notify(); return null; }));
        q("Thread.holdsLock(o) inside synchronized(o)", ex(() -> { synchronized (o) { return Thread.holdsLock(o); } }));
        Integer boxedLock = 0;
        Integer before = boxedLock; boxedLock++;
        q("Integer lock = 0; lock++ → same object as before?", (before == boxedLock) + "  (synchronizing on it gives a DIFFERENT lock each time)");
        String s1 = "LOCK", s2 = "LOCK";
        q("two \"LOCK\" literals in different classes → same object?", (s1 == s2) + "  (interned: unrelated code shares your lock!)");
        CountDownLatch inStatic = new CountDownLatch(1), release = new CountDownLatch(1);
        Thread st = new Thread(() -> StaticVsInstance.staticHold(inStatic, release)); st.start(); inStatic.await();
        q("static synchronized running; call instance synchronized method", new StaticVsInstance().instanceMethod() + " (returns at once: different locks)");
        release.countDown(); st.join();

        // ---------------- locks
        ReentrantLock rl = new ReentrantLock();
        rl.lock(); rl.lock(); rl.unlock();
        q("lock(); lock(); unlock() → isLocked, getHoldCount", rl.isLocked() + ", " + rl.getHoldCount());
        rl.unlock();
        q("unlock() from a thread that doesn't own it", ex(() -> { ReentrantLock l = new ReentrantLock(); l.lock(); String[] r = new String[1]; Thread x = new Thread(() -> r[0] = ex(() -> { l.unlock(); return null; })); x.start(); x.join(); l.unlock(); return r[0]; }));
        q("condition.await() without holding the lock", ex(() -> { new ReentrantLock().newCondition().await(); return null; }));
        q("readLock held, same thread calls writeLock().tryLock()", ex(() -> { ReentrantReadWriteLock rw = new ReentrantReadWriteLock(); rw.readLock().lock(); boolean b = rw.writeLock().tryLock(); rw.readLock().unlock(); return b + " (upgrade impossible; lock() would deadlock)"; }));
        q("writeLock held, same thread calls readLock().tryLock()", ex(() -> { ReentrantReadWriteLock rw = new ReentrantReadWriteLock(); rw.writeLock().lock(); boolean b = rw.readLock().tryLock(); return b + " (downgrade allowed)"; }));
        q("StampedLock: writeLock() twice in the same thread", ex(() -> { StampedLock sl = new StampedLock(); sl.writeLock(); long s = sl.tryWriteLock(); return "tryWriteLock() = " + s + " (NOT reentrant; writeLock() would deadlock)"; }));

        // ---------------- synchronizers
        Semaphore sem = new Semaphore(1); sem.release();
        q("new Semaphore(1); release() (never acquired) → availablePermits", sem.availablePermits());
        CountDownLatch latch = new CountDownLatch(1); latch.countDown(); latch.countDown();
        q("CountDownLatch(1): countDown() twice → getCount", latch.getCount());
        CyclicBarrier bar = new CyclicBarrier(2);
        int[] idx = new int[2];
        Thread first = new Thread(() -> { try { idx[0] = bar.await(); } catch (Exception ignored) { } });
        first.start(); Thread.sleep(100); idx[1] = bar.await(); first.join();
        q("CyclicBarrier(2).await() return value: first arrival, last arrival", idx[0] + ", " + idx[1]);

        // ---------------- executors
        ExecutorService es = Executors.newSingleThreadExecutor();
        Future<?> f = es.submit(() -> { throw new IllegalStateException("x"); });
        q("submit(() -> throw ISE) → future.get()", ex(f::get) + " (exception hidden until get())");
        Future<Integer> done = es.submit(() -> 1); done.get();
        q("future.cancel(true) on an already completed future", done.cancel(true));
        q("invokeAny([fails, fails, returns \"ok\"])", es.invokeAny(List.of(() -> { throw new RuntimeException(); }, () -> { throw new RuntimeException(); }, () -> "ok")));
        es.shutdown();
        q("submit() after shutdown()", ex(() -> es.submit(() -> 1)));
        ThreadPoolExecutor tpe = new ThreadPoolExecutor(2, 10, 1, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
        CountDownLatch hold = new CountDownLatch(1);
        for (int i = 0; i < 20; i++) tpe.execute(() -> await(hold));
        q("TPE(core 2, max 10, UNBOUNDED queue) + 20 blocked tasks → poolSize", tpe.getPoolSize() + " (max is never reached)");
        hold.countDown(); tpe.shutdown();
        ThreadPoolExecutor zeroCore = new ThreadPoolExecutor(0, 5, 1, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
        Future<String> zf = zeroCore.submit(() -> Thread.currentThread().getName());
        q("TPE(core 0, max 5, unbounded queue): does a task run? poolSize", (zf.get() != null) + ", " + zeroCore.getPoolSize() + " (one worker is started for the queue)");
        zeroCore.shutdown();
        ScheduledExecutorService ses = Executors.newSingleThreadScheduledExecutor();
        AtomicInteger runs = new AtomicInteger();
        ses.scheduleAtFixedRate(() -> { if (runs.incrementAndGet() == 2) throw new RuntimeException(); }, 0, 20, TimeUnit.MILLISECONDS);
        Thread.sleep(300); ses.shutdownNow();
        q("periodic task throws on run 2 → total runs after 300 ms", runs.get() + " (silently cancelled)");

        // ---------------- CompletableFuture
        CompletableFuture<Integer> bad = CompletableFuture.supplyAsync(() -> { throw new IllegalArgumentException("bad"); });
        q("supplyAsync(throw IAE).handle((val, ex) -> type of ex)", bad.handle((val, e) -> e.getClass().getSimpleName() + " wrapping " + e.getCause().getClass().getSimpleName()).join());
        StringBuilder sb = new StringBuilder();
        q("failed.thenApply(x -> {sb.append(\"ran\"); ..}) runs?", ex(() -> bad.thenApply(x -> { sb.append("ran"); return x; }).handle((v2, e) -> "skipped=" + sb.isEmpty()).join()));
        q("failed.join() / failed.get()", ex(bad::join) + " / " + ex(bad::get));
        CompletableFuture<String> cf = new CompletableFuture<>();
        q("cf.complete(\"a\"), cf.complete(\"b\"), cf.join()", cf.complete("a") + ", " + cf.complete("b") + ", " + cf.join());
        q("CompletableFuture.allOf(a, b).join()", CompletableFuture.allOf(CompletableFuture.completedFuture(1), CompletableFuture.completedFuture(2)).join());
        AtomicBoolean supplierFinished = new AtomicBoolean();
        CompletableFuture<String> slowTask = CompletableFuture.supplyAsync(() -> { sleep(300); supplierFinished.set(true); return "done"; });
        String timeoutRes = ex(() -> slowTask.orTimeout(50, TimeUnit.MILLISECONDS).join());
        boolean doneAfterTimeout = slowTask.isDone();
        Thread.sleep(500);
        q("slow.orTimeout(50ms).join(); slow.isDone(); did the supplier keep running?", timeoutRes + "; " + doneAfterTimeout + "; " + supplierFinished.get() + " (not cancelled!)");
        q("completedFuture(1).thenApply(x -> thread name)", CompletableFuture.completedFuture(1).thenApply(x -> Thread.currentThread().getName()).join() + " (the caller)");

        // ---------------- atomics & visibility
        AtomicInteger ai = new AtomicInteger(5);
        q("ai=5: getAndIncrement(), incrementAndGet()", ai.getAndIncrement() + ", " + ai.incrementAndGet());
        AtomicReference<Integer> ref = new AtomicReference<>(1000);
        q("AtomicReference<Integer>(1000).compareAndSet(1000, 1)", ref.compareAndSet(1000, 1) + " (compares REFERENCES; 1000 is not cached)");
        AtomicReference<Integer> ref2 = new AtomicReference<>(100);
        q("AtomicReference<Integer>(100).compareAndSet(100, 1)", ref2.compareAndSet(100, 1) + " (Integer cache -128..127 → same object)");

        // ---------------- ThreadLocal & collections
        ThreadLocal<String> tl = new ThreadLocal<>(); tl.set("main-value");
        String[] seen = new String[1]; Thread other = new Thread(() -> seen[0] = tl.get()); other.start(); other.join();
        q("ThreadLocal set in main → get() in another thread", seen[0]);
        InheritableThreadLocal<String> itl = new InheritableThreadLocal<>(); itl.set("parent");
        Thread kid = new Thread(() -> seen[0] = itl.get()); kid.start(); kid.join();
        q("InheritableThreadLocal set in main → get() in child", seen[0]);
        q("new ConcurrentHashMap<>().put(\"k\", null)", ex(() -> new ConcurrentHashMap<String, String>().put("k", null)));
        ConcurrentHashMap<Integer, Integer> chm = new ConcurrentHashMap<>(Map.of(1, 1, 2, 2));
        q("CHM: put new keys while iterating keySet()", ex(() -> { for (Integer k : chm.keySet()) if (k < 3) chm.put(k + 10, 0); return "no exception, size=" + chm.size(); }));
        LockSupport.unpark(Thread.currentThread());
        long tp = System.nanoTime(); LockSupport.park();
        q("unpark(self) BEFORE park() → park blocks?", "no, returned in " + (System.nanoTime() - tp) / 1_000 + " µs (permit remembered)");
    }

    static class StaticVsInstance {
        static synchronized void staticHold(CountDownLatch in, CountDownLatch rel) { in.countDown(); await(rel); }
        synchronized boolean instanceMethod() { return true; }
    }
    static void await(CountDownLatch l) { try { l.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
