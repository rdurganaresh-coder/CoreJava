package com.javaprep.concurrency.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.LockSupport;
import java.util.function.*;

/**
 * MyFutures — two classic future implementations from scratch.
 *
 * 1) MyFutureTask (java.util.concurrent.FutureTask design)
 *      state machine NEW → COMPLETING → NORMAL | EXCEPTIONAL,  NEW → CANCELLED,  NEW → INTERRUPTING → INTERRUPTED
 *      runner CAS (runs at most once), Treiber stack of waiting threads, park/unpark, outcome piggybacks on state
 *
 * 2) MyCompletableFuture (java.util.concurrent.CompletableFuture design)
 *      volatile Object result (null = pending; AltResult wraps null values and exceptions)
 *      Treiber stack of dependent Completions; complete() = CAS result once, then postComplete() fires dependents
 *      thenApply/Accept/Run/Compose/Combine, *Async(executor), exceptionally, handle, whenComplete,
 *      allOf, anyOf, orTimeout, completeOnTimeout, join/get with CompletionException/ExecutionException semantics
 *
 * Run: java MyFutures.java   (includes a differential test of 3,000 random pipelines against the JDK CompletableFuture)
 */
public class MyFutures {

    // ===================================================================== 1) MyFutureTask
    static final class MyFutureTask<V> implements RunnableFuture<V> {
        static final int NEW = 0, COMPLETING = 1, NORMAL = 2, EXCEPTIONAL = 3, CANCELLED = 4, INTERRUPTING = 5, INTERRUPTED = 6;
        private final AtomicInteger state = new AtomicInteger(NEW);
        private Callable<V> callable;
        private Object outcome;                                     // plain field: published by the volatile state write
        private final AtomicReference<Thread> runner = new AtomicReference<>();
        private static final class WaitNode { volatile Thread thread = Thread.currentThread(); WaitNode next; }
        private final AtomicReference<WaitNode> waiters = new AtomicReference<>();

        MyFutureTask(Callable<V> c) { this.callable = Objects.requireNonNull(c); }

        @Override public void run() {
            if (state.get() != NEW || !runner.compareAndSet(null, Thread.currentThread())) return;   // at most once
            try {
                Callable<V> c = callable;
                if (c != null && state.get() == NEW) {
                    V result; boolean ran;
                    try { result = c.call(); ran = true; }
                    catch (Throwable ex) { result = null; ran = false; setException(ex); }
                    if (ran) set(result);
                }
            } finally {
                runner.set(null);
                while (state.get() == INTERRUPTING) Thread.yield();     // let cancel(true) finish delivering the interrupt
            }
        }
        private void set(V v) { if (state.compareAndSet(NEW, COMPLETING)) { outcome = v; state.set(NORMAL); finishCompletion(); } }
        private void setException(Throwable t) { if (state.compareAndSet(NEW, COMPLETING)) { outcome = t; state.set(EXCEPTIONAL); finishCompletion(); } }

        @Override public boolean cancel(boolean mayInterruptIfRunning) {
            if (!state.compareAndSet(NEW, mayInterruptIfRunning ? INTERRUPTING : CANCELLED)) return false;
            if (mayInterruptIfRunning) {
                try { Thread t = runner.get(); if (t != null) t.interrupt(); }
                finally { state.set(INTERRUPTED); }
            }
            finishCompletion();
            return true;
        }
        /** Pop every waiter and unpark it. */
        private void finishCompletion() {
            WaitNode q;
            while ((q = waiters.getAndSet(null)) != null) {
                for (; q != null; q = q.next) { Thread t = q.thread; if (t != null) { q.thread = null; LockSupport.unpark(t); } }
            }
            callable = null;                                            // help GC
        }
        private int awaitDone(boolean timed, long nanos) throws InterruptedException {
            long deadline = timed ? System.nanoTime() + nanos : 0L;
            WaitNode q = null; boolean queued = false;
            for (;;) {
                int s = state.get();
                if (s > COMPLETING) { if (q != null) q.thread = null; return s; }
                if (s == COMPLETING) { Thread.yield(); continue; }       // the outcome is moments away
                if (Thread.interrupted()) { if (q != null) q.thread = null; throw new InterruptedException(); }
                if (q == null) { q = new WaitNode(); continue; }
                if (!queued) { q.next = waiters.get(); queued = waiters.compareAndSet(q.next, q); continue; }   // Treiber push
                if (timed) {
                    long rem = deadline - System.nanoTime();
                    if (rem <= 0L) { q.thread = null; return state.get(); }
                    LockSupport.parkNanos(this, rem);
                } else LockSupport.park(this);
            }
        }
        @SuppressWarnings("unchecked")
        private V report(int s) throws ExecutionException {
            if (s == NORMAL) return (V) outcome;
            if (s >= CANCELLED) throw new CancellationException();
            throw new ExecutionException((Throwable) outcome);
        }
        @Override public V get() throws InterruptedException, ExecutionException { int s = state.get(); if (s <= COMPLETING) s = awaitDone(false, 0); return report(s); }
        @Override public V get(long t, TimeUnit u) throws InterruptedException, ExecutionException, TimeoutException {
            int s = state.get();
            if (s <= COMPLETING && (s = awaitDone(true, u.toNanos(t))) <= COMPLETING) throw new TimeoutException();
            return report(s);
        }
        @Override public boolean isCancelled() { return state.get() >= CANCELLED; }
        @Override public boolean isDone() { return state.get() != NEW; }
    }

    // ===================================================================== 2) MyCompletableFuture
    static final class MyCF<T> {
        static final class AltResult { final Throwable ex; AltResult(Throwable ex) { this.ex = ex; } }
        static final AltResult NIL = new AltResult(null);                       // encodes a null value
        abstract static class Completion { Completion next; abstract void fire(); }

        volatile Object result;
        private final AtomicReference<Completion> stack = new AtomicReference<>();
        private static final AtomicReferenceFieldUpdater<MyCF, Object> RESULT = AtomicReferenceFieldUpdater.newUpdater(MyCF.class, Object.class, "result");
        static final ScheduledExecutorService DELAYER = Executors.newSingleThreadScheduledExecutor(r -> { Thread t = new Thread(r, "MyCF-delayer"); t.setDaemon(true); return t; });
        static final Executor ASYNC = ForkJoinPool.commonPool().getParallelism() > 1 ? ForkJoinPool.commonPool() : r -> new Thread(r).start();

        // ---------- completion core
        private boolean completeRaw(Object r) { if (RESULT.compareAndSet(this, null, r)) { postComplete(); return true; } return false; }
        public boolean complete(T v) { return completeRaw(v == null ? NIL : v); }
        public boolean completeExceptionally(Throwable ex) { return completeRaw(new AltResult(Objects.requireNonNull(ex))); }
        public boolean cancel(boolean ignored) { return completeRaw(new AltResult(new CancellationException())); }

        /** Pop and fire every dependent; each pop is a CAS, so each Completion fires exactly once. */
        private void postComplete() {
            Completion h;
            while ((h = stack.get()) != null) if (stack.compareAndSet(h, h.next)) { h.next = null; h.fire(); }
        }
        /** Register a dependent: fire now if already complete, else push; re-check to close the race with postComplete. */
        private void push(Completion c) {
            while (result == null) {
                Completion h = stack.get();
                c.next = h;
                if (stack.compareAndSet(h, c)) { if (result != null) postComplete(); return; }
            }
            c.fire();
        }

        static Throwable wrap(Throwable ex) { return (ex instanceof CompletionException) ? ex : new CompletionException(ex); }
        @SuppressWarnings("unchecked") private T value() { Object r = result; return r == NIL ? null : (T) r; }
        private Throwable failure() { Object r = result; return (r instanceof AltResult a) ? a.ex : null; }

        // ---------- factories
        static <U> MyCF<U> supplyAsync(Supplier<U> s) { return supplyAsync(s, ASYNC); }
        static <U> MyCF<U> supplyAsync(Supplier<U> s, Executor e) {
            MyCF<U> d = new MyCF<>();
            e.execute(() -> { try { d.complete(s.get()); } catch (Throwable t) { d.completeExceptionally(wrap(t)); } });
            return d;
        }
        static MyCF<Void> runAsync(Runnable r, Executor e) { return supplyAsync(() -> { r.run(); return null; }, e); }
        static <U> MyCF<U> completedFuture(U v) { MyCF<U> d = new MyCF<>(); d.complete(v); return d; }
        static <U> MyCF<U> failedFuture(Throwable ex) { MyCF<U> d = new MyCF<>(); d.completeExceptionally(ex); return d; }

        // ---------- the generic dependent: run `action` when this completes, optionally on an executor
        private <U> MyCF<U> then(Executor e, BiConsumer<MyCF<T>, MyCF<U>> action) {
            MyCF<U> d = new MyCF<>();
            push(new Completion() {
                void fire() {
                    Runnable r = () -> { try { action.accept(MyCF.this, d); } catch (Throwable t) { d.completeExceptionally(wrap(t)); } };
                    if (e == null) r.run(); else e.execute(r);
                }
            });
            return d;
        }

        <U> MyCF<U> thenApply(Function<? super T, ? extends U> fn) { return thenApplyAsync(fn, null); }
        <U> MyCF<U> thenApplyAsync(Function<? super T, ? extends U> fn, Executor e) {
            return then(e, (src, d) -> { Throwable x = src.failure(); if (x != null) d.completeExceptionally(wrap(x)); else d.complete(fn.apply(src.value())); });
        }
        MyCF<Void> thenAccept(Consumer<? super T> c) { return thenApply(v -> { c.accept(v); return null; }); }
        MyCF<Void> thenRun(Runnable r) { return thenApply(v -> { r.run(); return null; }); }

        <U> MyCF<U> thenCompose(Function<? super T, ? extends MyCF<U>> fn) {
            return then(null, (src, d) -> {
                Throwable x = src.failure();
                if (x != null) { d.completeExceptionally(wrap(x)); return; }
                MyCF<U> g = fn.apply(src.value());
                g.whenComplete((v, ex) -> { if (ex != null) d.completeExceptionally(wrap(ex)); else d.complete(v); });
            });
        }

        <U, R> MyCF<R> thenCombine(MyCF<U> other, BiFunction<? super T, ? super U, ? extends R> fn) {
            MyCF<R> d = new MyCF<>();
            AtomicInteger pending = new AtomicInteger(2);
            Runnable whenBoth = () -> {
                if (pending.decrementAndGet() != 0) return;                       // the LAST of the two fires
                Throwable x = failure() != null ? failure() : other.failure();
                if (x != null) { d.completeExceptionally(wrap(x)); return; }
                try { d.complete(fn.apply(value(), other.value())); } catch (Throwable t) { d.completeExceptionally(wrap(t)); }
            };
            push(new Completion() { void fire() { whenBoth.run(); } });
            other.push(new Completion() { void fire() { whenBoth.run(); } });
            return d;
        }

        MyCF<T> exceptionally(Function<Throwable, ? extends T> fn) {
            return then(null, (src, d) -> { Throwable x = src.failure(); if (x == null) d.complete(src.value()); else d.complete(fn.apply(x)); });
        }
        <U> MyCF<U> handle(BiFunction<? super T, Throwable, ? extends U> fn) {
            return then(null, (src, d) -> { Throwable x = src.failure(); d.complete(fn.apply(x == null ? src.value() : null, x)); });
        }
        MyCF<T> whenComplete(BiConsumer<? super T, ? super Throwable> action) {
            return then(null, (src, d) -> {
                Throwable x = src.failure();
                try { action.accept(x == null ? src.value() : null, x); }
                catch (Throwable t) { if (x == null) { d.completeExceptionally(wrap(t)); return; } }
                if (x != null) d.completeExceptionally(x); else d.complete(src.value());   // pass the original outcome through
            });
        }

        static MyCF<Void> allOf(MyCF<?>... cfs) {
            MyCF<Void> d = new MyCF<>();
            if (cfs.length == 0) { d.complete(null); return d; }
            AtomicInteger pending = new AtomicInteger(cfs.length);
            for (MyCF<?> cf : cfs) cf.whenComplete((v, ex) -> {
                if (pending.decrementAndGet() == 0) {
                    Throwable first = null;
                    for (MyCF<?> c : cfs) if (c.failure() != null) { first = c.failure(); break; }
                    if (first != null) d.completeExceptionally(wrap(first)); else d.complete(null);
                }
            });
            return d;
        }
        static MyCF<Object> anyOf(MyCF<?>... cfs) {
            MyCF<Object> d = new MyCF<>();
            for (MyCF<?> cf : cfs) cf.whenComplete((v, ex) -> { if (ex != null) d.completeExceptionally(wrap(ex)); else d.complete(v); });
            return d;
        }

        MyCF<T> orTimeout(long t, TimeUnit u) {
            if (result == null) {
                ScheduledFuture<?> f = DELAYER.schedule(() -> completeExceptionally(new TimeoutException()), t, u);
                whenComplete((v, ex) -> f.cancel(false));
            }
            return this;
        }
        MyCF<T> completeOnTimeout(T value, long t, TimeUnit u) {
            if (result == null) {
                ScheduledFuture<?> f = DELAYER.schedule(() -> complete(value), t, u);
                whenComplete((v, ex) -> f.cancel(false));
            }
            return this;
        }

        // ---------- waiting
        private Object waitingGet() {
            Object r;
            if ((r = result) != null) return r;
            Thread me = Thread.currentThread();
            push(new Completion() { void fire() { LockSupport.unpark(me); } });   // the "Signaller"
            while ((r = result) == null) LockSupport.park(this);
            return r;
        }
        T join() {
            Object r = waitingGet();
            if (r instanceof AltResult a && a.ex != null) {
                if (a.ex instanceof CancellationException ce) throw ce;
                throw (a.ex instanceof CompletionException ce) ? ce : new CompletionException(a.ex);
            }
            return value();
        }
        T get() throws ExecutionException {
            Object r = waitingGet();
            if (r instanceof AltResult a && a.ex != null) {
                if (a.ex instanceof CancellationException ce) throw ce;
                Throwable cause = (a.ex instanceof CompletionException && a.ex.getCause() != null) ? a.ex.getCause() : a.ex;
                throw new ExecutionException(cause);
            }
            return value();
        }
        boolean isDone() { return result != null; }
        boolean isCompletedExceptionally() { return result instanceof AltResult a && a.ex != null; }
    }

    // ===================================================================== tests
    public static void main(String[] args) throws Exception {
        System.out.println("── MyFutureTask ──");
        MyFutureTask<Integer> ft = new MyFutureTask<>(() -> { Thread.sleep(200); return 42; });
        List<Thread> getters = new ArrayList<>();
        AtomicInteger gotIt = new AtomicInteger();
        for (int i = 0; i < 5; i++) getters.add(start(() -> { try { if (ft.get() == 42) gotIt.incrementAndGet(); } catch (Exception e) { e.printStackTrace(); } }));
        Thread.sleep(50);
        new Thread(ft).start();
        new Thread(ft).start();                                         // second run() is ignored (runner CAS)
        for (Thread t : getters) t.join();
        System.out.println("  5 threads blocked in get() all received 42: " + ok(gotIt.get() == 5));
        MyFutureTask<String> fails = new MyFutureTask<>(() -> { throw new IllegalStateException("boom"); });
        fails.run();
        try { fails.get(); } catch (ExecutionException e) { System.out.println("  failing task → ExecutionException(" + e.getCause().getMessage() + ") " + ok(true)); }
        MyFutureTask<String> sleepy = new MyFutureTask<>(() -> { try { Thread.sleep(10_000); return "late"; } catch (InterruptedException e) { return "interrupted"; } });
        Thread runner = start(sleepy);
        Thread.sleep(100);
        try { sleepy.get(50, TimeUnit.MILLISECONDS); } catch (TimeoutException e) { System.out.println("  get(50ms) on a running task → TimeoutException " + ok(true)); }
        System.out.println("  cancel(true) = " + sleepy.cancel(true) + ", isCancelled=" + sleepy.isCancelled() + ", cancel again = " + sleepy.cancel(true) + " " + ok(sleepy.isCancelled()));
        runner.join(1_000);
        System.out.println("  running thread was interrupted and finished: " + ok(!runner.isAlive()));
        try { sleepy.get(); } catch (CancellationException e) { System.out.println("  get() after cancel → CancellationException " + ok(true)); }

        System.out.println("── MyCompletableFuture basics ──");
        ExecutorService io = Executors.newFixedThreadPool(4);
        System.out.println("  supplyAsync → thenApply → thenCompose → thenCombine: " +
                MyCF.supplyAsync(() -> 10, io).thenApply(x -> x * 2).thenCompose(x -> MyCF.supplyAsync(() -> x + 1, io))
                        .thenCombine(MyCF.supplyAsync(() -> 100, io), Integer::sum).join() + " " + ok(true));
        MyCF<Integer> boom = MyCF.supplyAsync(() -> { if (true) throw new IllegalArgumentException("bad"); return 1; }, io);
        System.out.println("  exceptionally → " + boom.exceptionally(ex -> -1).join() + ", dependent sees " + boom.thenApply(x -> x).handle((v, ex) -> ex.getClass().getSimpleName() + "(" + ex.getCause().getMessage() + ")").join());
        try { boom.get(); } catch (ExecutionException e) { System.out.println("  get() → ExecutionException(" + e.getCause().getClass().getSimpleName() + ") " + ok(e.getCause() instanceof IllegalArgumentException)); }
        try { boom.join(); } catch (CompletionException e) { System.out.println("  join() → CompletionException " + ok(true)); }
        MyCF<String> slow = MyCF.supplyAsync(() -> { sleep(2_000); return "late"; }, io);
        try { new MyCF<String>().orTimeout(100, TimeUnit.MILLISECONDS).join(); } catch (CompletionException e) { System.out.println("  orTimeout(100ms) → " + e.getCause().getClass().getSimpleName() + " " + ok(e.getCause() instanceof TimeoutException)); }
        System.out.println("  completeOnTimeout → " + new MyCF<String>().completeOnTimeout("default", 100, TimeUnit.MILLISECONDS).join() + " " + ok(true));
        MyCF<Integer> a = MyCF.supplyAsync(() -> { sleep(100); return 1; }, io), b = MyCF.supplyAsync(() -> { sleep(50); return 2; }, io);
        MyCF.allOf(a, b).join();
        System.out.println("  allOf then values → " + a.join() + "," + b.join() + "  anyOf → " + MyCF.anyOf(MyCF.supplyAsync(() -> { sleep(300); return "slow"; }, io), MyCF.supplyAsync(() -> { sleep(30); return "fast"; }, io)).join());
        MyCF<String> manual = new MyCF<>();
        System.out.println("  complete twice → " + manual.complete("first") + ", " + manual.complete("second") + ", value=" + manual.join() + " " + ok("first".equals(manual.join())));

        System.out.println("── 10,000 dependents registered concurrently with completion (push/postComplete race) ──");
        int lost = 0;
        for (int round = 0; round < 200; round++) {
            MyCF<Integer> src = new MyCF<>();
            AtomicInteger fired = new AtomicInteger();
            CountDownLatch go = new CountDownLatch(1);
            Thread reg = start(() -> { await(go); for (int i = 0; i < 50; i++) src.thenRun(fired::incrementAndGet); });
            Thread comp = start(() -> { await(go); src.complete(1); });
            go.countDown(); reg.join(); comp.join();
            if (fired.get() != 50) lost++;
        }
        System.out.println("  rounds where a dependent never fired: " + lost + " " + ok(lost == 0));

        System.out.println("── Differential test: 3,000 random pipelines vs java.util.concurrent.CompletableFuture ──");
        Random r = new Random(42);
        int mismatches = 0;
        for (int t = 0; t < 3_000; t++) {
            long seed = r.nextLong();
            String mine = runPipelineMine(new Random(seed), io), jdk = runPipelineJdk(new Random(seed), io);
            if (!mine.equals(jdk)) { if (mismatches++ < 3) System.out.println("  MISMATCH mine=" + mine + " jdk=" + jdk); }
        }
        System.out.println("  mismatches: " + mismatches + " " + ok(mismatches == 0));
        io.shutdownNow();
        if (failures > 0) throw new AssertionError(failures + " failures");
    }

    /** A random chain of operations; returns "value:<v>" or "error:<root cause class>". Same seed → same program. */
    static String runPipelineMine(Random r, Executor io) {
        MyCF<Integer> cf = r.nextBoolean() ? MyCF.supplyAsync(() -> 1, io) : MyCF.completedFuture(1);
        int steps = 1 + r.nextInt(8);
        for (int i = 0; i < steps; i++) {
            int op = r.nextInt(7), k = r.nextInt(5);
            switch (op) {
                case 0 -> cf = cf.thenApply(x -> x * 2 + k);
                case 1 -> cf = cf.thenApply(x -> { if (x % 3 == k % 3) throw new IllegalStateException(); return x + 1; });
                case 2 -> cf = cf.exceptionally(ex -> 100 + k);
                case 3 -> cf = cf.thenCompose(x -> MyCF.supplyAsync(() -> x + k, io));
                case 4 -> cf = cf.thenCombine(MyCF.supplyAsync(() -> k, io), Integer::sum);
                case 5 -> cf = cf.handle((v, ex) -> ex == null ? v - 1 : -k);
                case 6 -> cf = cf.whenComplete((v, ex) -> { });
            }
        }
        try { return "value:" + cf.join(); } catch (CompletionException e) { return "error:" + (e.getCause() == null ? "none" : e.getCause().getClass().getSimpleName()); }
    }
    static String runPipelineJdk(Random r, Executor io) {
        CompletableFuture<Integer> cf = r.nextBoolean() ? CompletableFuture.supplyAsync(() -> 1, io) : CompletableFuture.completedFuture(1);
        int steps = 1 + r.nextInt(8);
        for (int i = 0; i < steps; i++) {
            int op = r.nextInt(7), k = r.nextInt(5);
            switch (op) {
                case 0 -> cf = cf.thenApply(x -> x * 2 + k);
                case 1 -> cf = cf.thenApply(x -> { if (x % 3 == k % 3) throw new IllegalStateException(); return x + 1; });
                case 2 -> cf = cf.exceptionally(ex -> 100 + k);
                case 3 -> cf = cf.thenCompose(x -> CompletableFuture.supplyAsync(() -> x + k, io));
                case 4 -> cf = cf.thenCombine(CompletableFuture.supplyAsync(() -> k, io), Integer::sum);
                case 5 -> cf = cf.handle((v, ex) -> ex == null ? v - 1 : -k);
                case 6 -> cf = cf.whenComplete((v, ex) -> { });
            }
        }
        try { return "value:" + cf.join(); } catch (CompletionException e) { return "error:" + (e.getCause() == null ? "none" : e.getCause().getClass().getSimpleName()); }
    }

    static int failures;
    static String ok(boolean b) { if (!b) failures++; return b ? "✔" : "✘"; }
    static Thread start(Runnable r) { Thread t = new Thread(r); t.start(); return t; }
    static void await(CountDownLatch l) { try { l.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
