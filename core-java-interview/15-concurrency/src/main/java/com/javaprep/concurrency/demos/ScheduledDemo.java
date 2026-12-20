package com.javaprep.concurrency.demos;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * ScheduledExecutorService: schedule, scheduleAtFixedRate vs scheduleWithFixedDelay (timelines),
 * an exception silently kills a periodic task, cancel + removeOnCancelPolicy, CompletableFuture.delayedExecutor.
 * Run: java ScheduledDemo.java
 */
public class ScheduledDemo {
    static void p(String label, Object value) { System.out.printf("%-50s %s%n", label, value); }

    public static void main(String[] args) throws Exception {
        ScheduledThreadPoolExecutor ses = new ScheduledThreadPoolExecutor(2);
        long t0 = System.nanoTime();

        ScheduledFuture<String> once = ses.schedule(() -> "done", 200, TimeUnit.MILLISECONDS);
        p("schedule(callable, 200ms) → getDelay ≈", once.getDelay(TimeUnit.MILLISECONDS) + " ms");
        p("result / elapsed", once.get() + " / " + ms(t0) + " ms");

        System.out.println("\n===== fixed RATE vs fixed DELAY (task takes 150 ms, period/delay 100 ms) =====");
        List<Long> rateStarts = Collections.synchronizedList(new ArrayList<>());
        List<Long> delayStarts = Collections.synchronizedList(new ArrayList<>());
        long base = System.nanoTime();
        ScheduledFuture<?> rate = ses.scheduleAtFixedRate(() -> { rateStarts.add(ms(base)); sleep(150); }, 0, 100, TimeUnit.MILLISECONDS);
        ScheduledFuture<?> delay = ses.scheduleWithFixedDelay(() -> { delayStarts.add(ms(base)); sleep(150); }, 0, 100, TimeUnit.MILLISECONDS);
        Thread.sleep(1_000);
        rate.cancel(false); delay.cancel(false);
        p("fixedRate start times (ms)", rateStarts + "  ← back-to-back: runs never overlap, they just start late");
        p("fixedDelay start times (ms)", delayStarts + "  ← every ~250 ms = 150 run + 100 delay");

        System.out.println("\n===== An exception cancels ALL future runs of a periodic task =====");
        AtomicInteger runs = new AtomicInteger();
        ScheduledFuture<?> fragile = ses.scheduleAtFixedRate(() -> { if (runs.incrementAndGet() == 3) throw new IllegalStateException("boom on run 3"); }, 0, 50, TimeUnit.MILLISECONDS);
        Thread.sleep(500);
        p("runs after 500ms at 50ms period", runs.get() + "  (stopped silently!)");
        try { fragile.get(); } catch (ExecutionException e) { p("only visible via future.get()", e.getCause().getMessage()); }
        AtomicInteger safeRuns = new AtomicInteger();
        ScheduledFuture<?> robust = ses.scheduleAtFixedRate(() -> {
            try { if (safeRuns.incrementAndGet() % 3 == 0) throw new IllegalStateException("handled"); }
            catch (RuntimeException e) { /* log it */ }
        }, 0, 50, TimeUnit.MILLISECONDS);
        Thread.sleep(500);
        robust.cancel(false);
        p("with try/catch inside the task: runs", safeRuns.get() + " ✔ keeps going");

        System.out.println("\n===== cancel() and the queue =====");
        ses.setRemoveOnCancelPolicy(false);
        for (int i = 0; i < 100; i++) ses.schedule(() -> { }, 1, TimeUnit.HOURS).cancel(false);
        p("removeOnCancel=false: queue size after cancelling 100", ses.getQueue().size() + "  (cancelled tasks linger until their time)");
        ses.purge();
        ses.setRemoveOnCancelPolicy(true);
        for (int i = 0; i < 100; i++) ses.schedule(() -> { }, 1, TimeUnit.HOURS).cancel(false);
        p("removeOnCancel=true:  queue size", ses.getQueue().size() + " ✔");

        System.out.println("\n===== CompletableFuture.delayedExecutor (Java 9) =====");
        long t1 = System.nanoTime();
        String r = CompletableFuture.supplyAsync(() -> "delayed hello", CompletableFuture.delayedExecutor(300, TimeUnit.MILLISECONDS)).join();
        p("result / elapsed", r + " / " + ms(t1) + " ms");

        ses.shutdown();
        p("shutdown + awaitTermination", ses.awaitTermination(2, TimeUnit.SECONDS));
    }

    static long ms(long since) { return (System.nanoTime() - since) / 1_000_000; }
    static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
}
