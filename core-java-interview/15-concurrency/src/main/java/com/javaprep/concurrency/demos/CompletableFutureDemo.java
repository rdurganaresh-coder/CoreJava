package com.javaprep.concurrency.demos;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

/**
 * CompletableFuture — the full catalogue: create, transform, compose, combine, either, allOf/anyOf,
 * exceptionally / handle / whenComplete / exceptionallyCompose, timeouts, which thread runs what,
 * manual completion, Java 19 state/resultNow, and real-world patterns (fan-out, retry).
 * Run: java CompletableFutureDemo.java
 */
public class CompletableFutureDemo {
    static void p(String label, Object value) { System.out.printf("%-56s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        ExecutorService io = Executors.newFixedThreadPool(4, r -> { Thread t = new Thread(r, "io-pool"); t.setDaemon(true); return t; });

        System.out.println("===== Creating =====");
        p("supplyAsync(() -> 21).join()", CompletableFuture.supplyAsync(() -> 21).join());
        p("runAsync(..) result", CompletableFuture.runAsync(() -> { }).join());
        p("completedFuture(\"ok\").getNow(\"-\")", CompletableFuture.completedFuture("ok").getNow("-"));
        p("failedFuture(..).isCompletedExceptionally()", CompletableFuture.failedFuture(new RuntimeException("x")).isCompletedExceptionally());
        CompletableFuture<String> manual = new CompletableFuture<>();
        new Thread(() -> { sleep(100); manual.complete("completed by another thread"); }).start();
        p("manual complete() from callback-style code", manual.get());
        p("complete() a second time returns", manual.complete("again") + "  (first completion wins)");

        System.out.println("\n===== Transforming one stage =====");
        CompletableFuture<Integer> base = CompletableFuture.supplyAsync(() -> 10, io);
        p("thenApply(x -> x * 2)", base.thenApply(x -> x * 2).join());
        StringBuilder sink = new StringBuilder();
        base.thenAccept(x -> sink.append("accepted ").append(x)).join();
        p("thenAccept", sink);
        p("thenRun (ignores the value)", base.thenRun(() -> sink.append(" + ran")).thenApply(v -> sink.toString()).join());
        p("thenCompose(x -> asyncCall(x))  (flatMap)", base.thenCompose(x -> CompletableFuture.supplyAsync(() -> "user#" + x, io)).join());
        p("thenApply with an async fn gives CF<CF<..>>", base.thenApply(x -> CompletableFuture.supplyAsync(() -> x)).join().getClass().getSimpleName() + "  ← use thenCompose");

        System.out.println("\n===== Combining two stages =====");
        CompletableFuture<Double> price = CompletableFuture.supplyAsync(() -> { sleep(100); return 100.0; }, io);
        CompletableFuture<Double> rate = CompletableFuture.supplyAsync(() -> { sleep(150); return 83.0; }, io);
        p("thenCombine(price, rate) → INR", price.thenCombine(rate, (pr, r) -> pr * r).join());
        price.thenAcceptBoth(rate, (pr, r) -> sink.append(" both:").append(pr + r)).join();
        p("thenAcceptBoth", sink.substring(sink.indexOf("both:")));
        CompletableFuture<String> fast = CompletableFuture.supplyAsync(() -> { sleep(50); return "fast mirror"; }, io);
        CompletableFuture<String> slowM = CompletableFuture.supplyAsync(() -> { sleep(300); return "slow mirror"; }, io);
        p("applyToEither(first of two)", fast.applyToEither(slowM, s -> s.toUpperCase()).join());
        p("runAfterBoth / runAfterEither complete", fast.runAfterBoth(slowM, () -> { }).thenApply(v -> "both done").join());

        System.out.println("\n===== allOf / anyOf =====");
        List<CompletableFuture<Integer>> squares = IntStream.rangeClosed(1, 5).mapToObj(i -> CompletableFuture.supplyAsync(() -> { sleep(50 * i); return i * i; }, io)).toList();
        CompletableFuture<List<Integer>> all = CompletableFuture.allOf(squares.toArray(CompletableFuture[]::new))
                .thenApply(v -> squares.stream().map(CompletableFuture::join).toList());
        p("allOf(...) then join each", all.join());
        p("anyOf(...) (type Object): first to complete wins", CompletableFuture.anyOf(CompletableFuture.supplyAsync(() -> { sleep(300); return "slow"; }, io), CompletableFuture.supplyAsync(() -> { sleep(50); return "fast"; }, io)).join());
        p("anyOf with already-completed args", CompletableFuture.anyOf(slowM, fast).join() + "  ← both done: the first COMPLETED argument in order");

        System.out.println("\n===== Error handling =====");
        CompletableFuture<Integer> boom = CompletableFuture.supplyAsync(() -> { if (true) throw new IllegalArgumentException("bad input"); return 1; }, io);
        p("exceptionally(ex -> -1)", boom.exceptionally(ex -> -1).join());
        p("exception type seen in a dependent stage", boom.thenApply(x -> x + 1).exceptionally(ex -> { sink.setLength(0); sink.append(ex.getClass().getSimpleName()).append(" wrapping ").append(ex.getCause().getClass().getSimpleName()); return 0; }).thenApply(x -> sink.toString()).join());
        p("handle((v, ex) -> ..) always runs", boom.handle((v, ex) -> ex == null ? "value " + v : "recovered from " + ex.getCause().getMessage()).join());
        try { boom.whenComplete((v, ex) -> sink.append(" [whenComplete saw ").append(ex != null).append("]")).join(); }
        catch (CompletionException e) { p("whenComplete observes but rethrows → join()", "CompletionException(" + e.getCause().getMessage() + ")" + sink.substring(sink.indexOf(" ["))); }
        try { boom.get(); } catch (ExecutionException e) { p("get() throws checked", "ExecutionException(" + e.getCause().getClass().getSimpleName() + ")"); }
        p("exceptionallyCompose(ex -> fallbackAsync) (Java 12)", boom.exceptionallyCompose(ex -> CompletableFuture.supplyAsync(() -> 99, io)).join());

        System.out.println("\n===== Timeouts (Java 9) =====");
        CompletableFuture<String> hang = CompletableFuture.supplyAsync(() -> { sleep(2_000); return "late"; }, io);
        try { hang.copy().orTimeout(200, TimeUnit.MILLISECONDS).join(); }
        catch (CompletionException e) { p("orTimeout(200ms)", e.getCause().getClass().getSimpleName()); }
        p("completeOnTimeout(\"default\", 200ms)", hang.copy().completeOnTimeout("default", 200, TimeUnit.MILLISECONDS).join());
        p("the original task keeps running (not cancelled)", "isDone=" + hang.isDone());

        System.out.println("\n===== Which thread runs the callback? =====");
        CompletableFuture<String> done = CompletableFuture.completedFuture("x");
        p("thenApply on an ALREADY completed future", done.thenApply(x -> Thread.currentThread().getName()).join() + "  (the caller)");
        CompletableFuture<String> pending = new CompletableFuture<>();
        CompletableFuture<String> dep = pending.thenApply(x -> Thread.currentThread().getName());
        Thread completer = new Thread(() -> pending.complete("x"), "completer-thread");
        completer.start(); completer.join();
        p("thenApply registered BEFORE completion", dep.join() + "  (the completing thread)");
        p("thenApplyAsync(fn) (no executor)", done.thenApplyAsync(x -> Thread.currentThread().getName()).join() + "  (commonPool, or a new thread if parallelism is 1)");
        p("thenApplyAsync(fn, io)", done.thenApplyAsync(x -> Thread.currentThread().getName(), io).join());

        System.out.println("\n===== Inspection (Java 19) =====");
        p("state() / resultNow()", all.state() + " / " + all.resultNow());
        p("boom.state() / exceptionNow()", boom.state() + " / " + boom.exceptionNow().getMessage());
        CompletableFuture<String> cancelled = new CompletableFuture<>();
        cancelled.cancel(true);
        p("cancel(true): isCancelled / state", cancelled.isCancelled() + " / " + cancelled.state());
        CompletableFuture<String> withDeps = new CompletableFuture<>();
        withDeps.thenApply(String::length); withDeps.thenAccept(s -> { });
        p("getNumberOfDependents()", withDeps.getNumberOfDependents());

        System.out.println("\n===== Pattern: fan-out with per-call fallback =====");
        long t0 = System.nanoTime();
        List<CompletableFuture<String>> quotes = List.of("A", "B", "C", "D").stream()
                .map(v -> CompletableFuture.supplyAsync(() -> { sleep(v.equals("C") ? 2_000 : 100); return v + ":" + (int) (Math.random() * 100); }, io)
                        .completeOnTimeout(v + ":unavailable", 300, TimeUnit.MILLISECONDS))
                .toList();
        List<String> result = CompletableFuture.allOf(quotes.toArray(CompletableFuture[]::new)).thenApply(v -> quotes.stream().map(CompletableFuture::join).toList()).join();
        p("4 vendors, C hangs, 300ms per-call timeout", result.stream().map(s -> s.replaceAll(":\\d+", ":<n>")).toList() + " in " + (System.nanoTime() - t0) / 1_000_000 + " ms");

        System.out.println("\n===== Pattern: retry with backoff =====");
        int[] attempts = {0};
        String r = retry(() -> CompletableFuture.supplyAsync(() -> { if (++attempts[0] < 3) throw new IllegalStateException("flaky"); return "succeeded on attempt " + attempts[0]; }, io), 5).join();
        p("retry(op, 5)", r);
        io.shutdownNow();
    }

    static <T> CompletableFuture<T> retry(java.util.function.Supplier<CompletableFuture<T>> op, int attemptsLeft) {
        return op.get().exceptionallyCompose(ex -> attemptsLeft <= 1 ? CompletableFuture.failedFuture(ex)
                : CompletableFuture.runAsync(() -> { }, CompletableFuture.delayedExecutor(50, TimeUnit.MILLISECONDS)).thenCompose(v -> retry(op, attemptsLeft - 1)));
    }

    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
