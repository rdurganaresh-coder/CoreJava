package com.javaprep.concurrency.custom;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.function.*;

/**
 * MyStructuredConcurrency — StructuredTaskScope (API shape of the JDK 27 preview, final in JDK 28) and ScopedValue
 * (final in JDK 25), re-implemented on Java 21 virtual threads so the semantics can be read and tested.
 *
 *   MyScope.open()                         default joiner: all must succeed; first failure cancels the rest
 *   MyScope.open(Joiner.anySuccessfulOrThrow())      first success wins, losers are interrupted
 *   MyScope.open(Joiner.allSuccessfulOrThrow())      List of results in fork order
 *   MyScope.open(joiner, cfg -> cfg.withTimeout(d))  timeout → cancel + TimeoutException from join()
 *   fork(callable) → Subtask (UNAVAILABLE / SUCCESS / FAILED), each in a NEW virtual thread
 *   join()  waits for all subtasks or cancellation; failure surfaces as ExecutionException (JDK 27 behaviour)
 *   close() cancels and WAITS for every forked thread → no thread outlives the scope
 *   owner confinement: fork/join/close from another thread → WrongThreadException
 *   MyScopedValue: immutable per-call bindings; rebinding nests; forks INHERIT the bindings captured at open()
 * Exact JDK exception/method signatures are simplified; the behaviour is what the tests check.
 * Run: java MyStructuredConcurrency.java
 */
public class MyStructuredConcurrency {

    // ============================================================ ScopedValue
    static final class MyScopedValue<T> {
        /** Immutable linked bindings: each where(..).run(..) pushes one frame; nothing is ever mutated. */
        record Bindings(MyScopedValue<?> key, Object value, Bindings parent) {
            Object find(MyScopedValue<?> k) { for (Bindings b = this; b != null; b = b.parent) if (b.key == k) return b.value; return NOT_FOUND; }
        }
        static final Object NOT_FOUND = new Object();
        static final ThreadLocal<Bindings> CURRENT = new ThreadLocal<>();      // (the JDK keeps this in the Thread itself)

        static <T> MyScopedValue<T> newInstance() { return new MyScopedValue<>(); }

        @SuppressWarnings("unchecked")
        T get() { Object v = lookup(); if (v == NOT_FOUND) throw new NoSuchElementException("ScopedValue not bound"); return (T) v; }
        boolean isBound() { return lookup() != NOT_FOUND; }
        @SuppressWarnings("unchecked") T orElse(T other) { Object v = lookup(); return v == NOT_FOUND ? other : (T) v; }
        private Object lookup() { Bindings b = CURRENT.get(); return b == null ? NOT_FOUND : b.find(this); }

        static <T> Carrier where(MyScopedValue<T> key, T value) { return new Carrier(key, value, null); }

        record Carrier(MyScopedValue<?> key, Object value, Carrier prev) {
            <T> Carrier where(MyScopedValue<T> k, T v) { return new Carrier(k, v, this); }
            void run(Runnable op) { call(() -> { op.run(); return null; }); }
            <R> R call(Callable<R> op) {
                Bindings saved = CURRENT.get(), b = saved;
                Deque<Carrier> chain = new ArrayDeque<>();
                for (Carrier c = this; c != null; c = c.prev) chain.push(c);
                for (Carrier c : chain) b = new Bindings(c.key, c.value, b);
                CURRENT.set(b);
                try { return op.call(); }
                catch (RuntimeException e) { throw e; }
                catch (Exception e) { throw new CompletionException(e); }
                finally { CURRENT.set(saved); }                                // the binding ENDS here: can't leak
            }
        }
    }

    // ============================================================ StructuredTaskScope
    interface Subtask<T> extends Supplier<T> {
        enum State { UNAVAILABLE, SUCCESS, FAILED }
        State state();
        T get();
        Throwable exception();
    }

    /** internal: lets joiners restore fork order */
    interface Indexed { int forkIndex(); }

    interface Joiner<T, R> {
        /** Called in the subtask's thread when it completes; return true to CANCEL the scope. */
        default boolean onComplete(Subtask<? extends T> st) { return false; }
        /** Produces join()'s result after waiting; may throw to signal failure. */
        R result() throws Throwable;

        static <T> Joiner<T, Void> awaitAllSuccessfulOrThrow() {
            return new Joiner<>() {
                volatile Throwable firstFailure;
                public boolean onComplete(Subtask<? extends T> st) {
                    if (st.state() == Subtask.State.FAILED) { synchronized (this) { if (firstFailure == null) firstFailure = st.exception(); } return true; }
                    return false;
                }
                public Void result() throws Throwable { if (firstFailure != null) throw firstFailure; return null; }
            };
        }
        static <T> Joiner<T, List<T>> allSuccessfulOrThrow() {
            List<Subtask<? extends T>> forked = Collections.synchronizedList(new ArrayList<>());
            Joiner<T, Void> inner = awaitAllSuccessfulOrThrow();
            return new Joiner<>() {
                public boolean onComplete(Subtask<? extends T> st) { forked.add(st); return inner.onComplete(st); }
                public List<T> result() throws Throwable {
                    inner.result();
                    synchronized (forked) {
                        List<Subtask<? extends T>> ordered = new ArrayList<>(forked);
                        ordered.sort(Comparator.comparingInt(s -> ((Indexed) s).forkIndex()));
                        List<T> out = new ArrayList<>(); for (Subtask<? extends T> s : ordered) out.add(s.get()); return out;
                    }
                }
            };
        }
        static <T> Joiner<T, T> anySuccessfulOrThrow() {
            return new Joiner<>() {
                final AtomicReference<Subtask<? extends T>> winner = new AtomicReference<>();
                volatile Throwable lastFailure;
                public boolean onComplete(Subtask<? extends T> st) {
                    if (st.state() == Subtask.State.SUCCESS) return winner.compareAndSet(null, st);   // first success cancels the rest
                    lastFailure = st.exception();
                    return false;
                }
                public T result() throws Throwable {
                    Subtask<? extends T> w = winner.get();
                    if (w != null) return w.get();
                    throw lastFailure != null ? lastFailure : new NoSuchElementException("no subtasks");
                }
            };
        }
        static <T> Joiner<T, Void> awaitAll() { return () -> null; }
    }

    record Config(Duration timeout, String name) {
        Config withTimeout(Duration d) { return new Config(d, name); }
        Config withName(String n) { return new Config(timeout, n); }
    }

    static final class MyScope<T, R> implements AutoCloseable {
        private final Joiner<T, R> joiner;
        private final Config config;
        private final Thread owner = Thread.currentThread();
        private final MyScopedValue.Bindings inherited = MyScopedValue.CURRENT.get();   // captured for subtasks
        private final Set<Thread> threads = ConcurrentHashMap.newKeySet();
        private final ReentrantLock lock = new ReentrantLock();
        private final Condition changed = lock.newCondition();
        private int running, forkCount;
        private volatile boolean cancelled, joined, closed;
        private final long deadline;
        final AtomicInteger interruptsSent = new AtomicInteger();

        private MyScope(Joiner<T, R> j, Config c) {
            this.joiner = j; this.config = c;
            this.deadline = c.timeout() == null ? Long.MAX_VALUE : System.nanoTime() + c.timeout().toNanos();
        }
        static <T> MyScope<T, Void> open() { return new MyScope<>(Joiner.awaitAllSuccessfulOrThrow(), new Config(null, null)); }
        static <T, R> MyScope<T, R> open(Joiner<T, R> j) { return new MyScope<>(j, new Config(null, null)); }
        static <T, R> MyScope<T, R> open(Joiner<T, R> j, UnaryOperator<Config> cfg) { return new MyScope<>(j, cfg.apply(new Config(null, null))); }

        final class SubtaskImpl<U extends T> implements Subtask<U>, Indexed {
            final int forkIndex;
            volatile State state = State.UNAVAILABLE;
            volatile U value;
            volatile Throwable error;
            SubtaskImpl(int i) { forkIndex = i; }
            public int forkIndex() { return forkIndex; }
            public State state() { return state; }
            public U get() { if (state != State.SUCCESS) throw new IllegalStateException("subtask " + state); return value; }
            public Throwable exception() { if (state != State.FAILED) throw new IllegalStateException("subtask " + state); return error; }
        }

        private void ensureOwner() { if (Thread.currentThread() != owner) throw new WrongThreadException("not the scope owner"); }

        <U extends T> Subtask<U> fork(Callable<? extends U> task) {
            ensureOwner();
            if (joined || closed) throw new IllegalStateException("already joined/closed");
            SubtaskImpl<U> st;
            lock.lock();
            try { st = new SubtaskImpl<>(forkCount++); if (cancelled) return st; running++; } finally { lock.unlock(); }   // cancelled scope: subtask never runs
            Thread t = Thread.ofVirtual().name((config.name() == null ? "scope" : config.name()) + "-" + st.forkIndex).unstarted(() -> {
                MyScopedValue.CURRENT.set(inherited);                                      // ScopedValue inheritance
                try {
                    try { st.value = task.call(); st.state = Subtask.State.SUCCESS; }
                    catch (Throwable ex) { st.error = ex; st.state = Subtask.State.FAILED; }
                    if (!cancelled && joiner.onComplete(st)) cancel();                      // the Joiner decides the outcome
                } finally {
                    threads.remove(Thread.currentThread());
                    lock.lock();
                    try { running--; changed.signalAll(); } finally { lock.unlock(); }
                }
            });
            threads.add(t);
            t.start();
            return st;
        }

        /** Interrupt every running subtask; no new subtasks will start. */
        private void cancel() {
            cancelled = true;
            for (Thread t : threads) { t.interrupt(); interruptsSent.incrementAndGet(); }
            lock.lock(); try { changed.signalAll(); } finally { lock.unlock(); }
        }

        R join() throws InterruptedException, ExecutionException, TimeoutException {
            ensureOwner();
            joined = true;
            lock.lock();
            try {
                while (running > 0 && !cancelled) {
                    long rem = deadline - System.nanoTime();
                    if (rem <= 0) { lock.unlock(); try { cancel(); } finally { lock.lock(); } throw new TimeoutException("scope timed out"); }
                    try { changed.awaitNanos(Math.min(rem, TimeUnit.SECONDS.toNanos(1))); }
                    catch (InterruptedException ie) { lock.unlock(); try { cancel(); } finally { lock.lock(); } throw ie; }   // owner interrupted → cancel subtasks
                }
            } finally { lock.unlock(); }
            try { return joiner.result(); }
            catch (Throwable t) { throw new ExecutionException(t); }                      // JDK 27: failures surface as ExecutionException
        }

        /** Cancel (if needed) and wait for EVERY forked thread: nothing outlives the scope. */
        @Override public void close() {
            ensureOwner();
            if (closed) return;
            closed = true;
            cancel();
            lock.lock();
            try { while (running > 0) changed.awaitUninterruptibly(); } finally { lock.unlock(); }
        }
        boolean isCancelled() { return cancelled; }
    }

    // ============================================================ tests
    static final MyScopedValue<String> REQUEST_ID = MyScopedValue.newInstance();

    public static void main(String[] args) throws Exception {
        System.out.println("── 1. Default joiner, both succeed ──");
        try (var scope = MyScope.<Object>open()) {
            Subtask<String> user = scope.fork(() -> { Thread.sleep(100); return "alice"; });
            Subtask<Integer> order = scope.fork(() -> { Thread.sleep(150); return 42; });
            scope.join();
            System.out.println("   user=" + user.get() + ", order=" + order.get() + " " + ok(user.get().equals("alice") && order.get() == 42));
        }

        System.out.println("── 2. One subtask fails → siblings cancelled, join() throws ExecutionException fast ──");
        AtomicBoolean slowWasInterrupted = new AtomicBoolean();
        Subtask<String>[] slowRef = new Subtask[1];
        Thread[] slowThread = new Thread[1];
        long t0 = System.nanoTime();
        try (var scope = MyScope.<String>open()) {
            slowRef[0] = scope.fork(() -> { slowThread[0] = Thread.currentThread(); try { Thread.sleep(5_000); return "slow"; } catch (InterruptedException e) { slowWasInterrupted.set(true); throw e; } });
            scope.fork(() -> { Thread.sleep(100); throw new IllegalStateException("inventory service down"); });
            scope.join();
            System.out.println("   ✘ join should have thrown");
        } catch (ExecutionException e) {
            long ms = (System.nanoTime() - t0) / 1_000_000;
            System.out.println("   join() → ExecutionException(" + e.getCause().getMessage() + ") after " + ms + " ms " + ok(ms < 1_000));
        }
        System.out.println("   slow sibling interrupted=" + slowWasInterrupted.get() + ", its thread alive after close()=" + slowThread[0].isAlive() + " " + ok(slowWasInterrupted.get() && !slowThread[0].isAlive()));
        System.out.println("   slow subtask state: " + slowRef[0].state() + " " + ok(slowRef[0].state() == Subtask.State.FAILED));

        System.out.println("── 3. anySuccessfulOrThrow: first success wins, losers interrupted ──");
        AtomicInteger losersInterrupted = new AtomicInteger();
        try (var scope = MyScope.open(Joiner.<String>anySuccessfulOrThrow())) {
            for (int ms : new int[]{400, 50, 300}) scope.fork(() -> { try { Thread.sleep(ms); return "mirror-" + ms + "ms"; } catch (InterruptedException e) { losersInterrupted.incrementAndGet(); throw e; } });
            String r = scope.join();
            System.out.println("   winner = " + r + " " + ok(r.equals("mirror-50ms")));
        }
        System.out.println("   losers interrupted = " + losersInterrupted.get() + " " + ok(losersInterrupted.get() == 2));

        System.out.println("── 4. allSuccessfulOrThrow: results in FORK order ──");
        try (var scope = MyScope.open(Joiner.<Integer>allSuccessfulOrThrow())) {
            for (int i = 1; i <= 5; i++) { final int v = i; scope.fork(() -> { Thread.sleep(100 - v * 15); return v * v; }); }   // finish in reverse order
            List<Integer> r = scope.join();
            System.out.println("   " + r + " " + ok(r.equals(List.of(1, 4, 9, 16, 25))));
        }

        System.out.println("── 5. Timeout ──");
        t0 = System.nanoTime();
        try (var scope = MyScope.open(Joiner.<String>awaitAll(), cfg -> cfg.withTimeout(Duration.ofMillis(200)).withName("checkout"))) {
            scope.fork(() -> { Thread.sleep(5_000); return "never"; });
            scope.join();
        } catch (TimeoutException e) {
            System.out.println("   join() → TimeoutException after " + (System.nanoTime() - t0) / 1_000_000 + " ms " + ok(true));
        }

        System.out.println("── 6. Owner confinement ──");
        try (var scope = MyScope.<String>open()) {
            Thread intruder = new Thread(() -> {
                try { scope.fork(() -> "x"); System.out.println("   ✘"); }
                catch (WrongThreadException e) { System.out.println("   fork() from another thread → WrongThreadException " + ok(true)); }
            });
            intruder.start(); intruder.join();
            scope.join();
        }

        System.out.println("── 7. ScopedValue: binding, rebinding, inheritance into forks, no leaks ──");
        System.out.println("   before: isBound=" + REQUEST_ID.isBound() + ", orElse=" + REQUEST_ID.orElse("none"));
        MyScopedValue.where(REQUEST_ID, "req-7").run(() -> {
            System.out.println("   inside run(): " + REQUEST_ID.get());
            MyScopedValue.where(REQUEST_ID, "req-7/retry").run(() -> System.out.println("   nested rebinding: " + REQUEST_ID.get()));
            System.out.println("   back in outer scope: " + REQUEST_ID.get() + " " + ok(REQUEST_ID.get().equals("req-7")));
            try (var scope = MyScope.open(Joiner.<String>allSuccessfulOrThrow())) {
                for (int i = 0; i < 3; i++) scope.fork(() -> "subtask sees " + REQUEST_ID.get());
                List<String> seen = scope.join();
                System.out.println("   " + seen + " " + ok(seen.stream().allMatch(s -> s.endsWith("req-7"))));
            } catch (Exception e) { throw new RuntimeException(e); }
        });
        System.out.println("   after run(): isBound=" + REQUEST_ID.isBound() + " " + ok(!REQUEST_ID.isBound()));
        try { REQUEST_ID.get(); } catch (NoSuchElementException e) { System.out.println("   get() when unbound → NoSuchElementException " + ok(true)); }

        System.out.println("── 8. Interrupting the owner cancels the whole tree ──");
        AtomicInteger childInterrupts = new AtomicInteger();
        Thread ownerThread = Thread.ofPlatform().start(() -> {
            try (var scope = MyScope.<String>open()) {
                for (int i = 0; i < 4; i++) scope.fork(() -> { try { Thread.sleep(10_000); return "x"; } catch (InterruptedException e) { childInterrupts.incrementAndGet(); throw e; } });
                scope.join();
            } catch (InterruptedException e) { System.out.println("   owner's join() → InterruptedException " + ok(true)); }
            catch (Exception e) { System.out.println("   ✘ " + e); }
        });
        Thread.sleep(200);
        ownerThread.interrupt();
        ownerThread.join(3_000);
        System.out.println("   children interrupted = " + childInterrupts.get() + " " + ok(childInterrupts.get() == 4) + ", owner finished " + ok(!ownerThread.isAlive()));
        if (failures > 0) throw new AssertionError(failures + " failures");
    }

    static int failures;
    static String ok(boolean b) { if (!b) failures++; return b ? "✔" : "✘"; }
}
