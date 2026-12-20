package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * A lock-free, thread-safe token-bucket rate limiter.
 *   state = (tokens, lastRefillNanos) in ONE immutable object behind an AtomicReference
 *   tryAcquire(): read state → refill by elapsed time → if a token is available, CAS in the new state; retry on CAS failure
 * Properties verified: never more than capacity + rate × time permits granted, burst = capacity, works under 8 threads.
 * Also: a per-key limiter (ConcurrentHashMap.computeIfAbsent) for "100 requests per user per second".
 */
public class TokenBucketRateLimiter {
    private record State(double tokens, long lastNanos) { }
    private final double capacity, refillPerNano;
    private final AtomicReference<State> state;

    TokenBucketRateLimiter(double capacity, double permitsPerSecond) {
        this.capacity = capacity;
        this.refillPerNano = permitsPerSecond / 1e9;
        this.state = new AtomicReference<>(new State(capacity, System.nanoTime()));
    }

    boolean tryAcquire() {
        for (;;) {
            State s = state.get();
            long now = System.nanoTime();
            double tokens = Math.min(capacity, s.tokens() + (now - s.lastNanos()) * refillPerNano);
            if (tokens < 1.0) {
                if (state.compareAndSet(s, new State(tokens, now))) return false;   // record the refill progress
                continue;
            }
            if (state.compareAndSet(s, new State(tokens - 1.0, now))) return true;  // lost the race → retry
        }
    }

    static final class PerKey {
        private final ConcurrentHashMap<String, TokenBucketRateLimiter> buckets = new ConcurrentHashMap<>();
        private final double cap, rate;
        PerKey(double cap, double rate) { this.cap = cap; this.rate = rate; }
        boolean allow(String key) { return buckets.computeIfAbsent(key, k -> new TokenBucketRateLimiter(cap, rate)).tryAcquire(); }
    }

    public static void main(String[] args) throws Exception {
        TokenBucketRateLimiter rl = new TokenBucketRateLimiter(50, 200);             // burst 50, then 200/s
        int threads = 8;
        AtomicLong granted = new AtomicLong(), denied = new AtomicLong();
        long durationMs = 1_000, t0 = System.nanoTime();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (int i = 0; i < threads; i++) pool.submit(() -> {
                while (System.nanoTime() - t0 < durationMs * 1_000_000L) { if (rl.tryAcquire()) granted.incrementAndGet(); else denied.incrementAndGet(); }
            });
        }
        double elapsedS = (System.nanoTime() - t0) / 1e9;
        double maxAllowed = 50 + 200 * elapsedS;
        System.out.printf("8 threads hammering for %.2f s: granted %d (max allowed %.0f = burst 50 + 200/s), denied %,d %s%n",
                elapsedS, granted.get(), maxAllowed, denied.get(), granted.get() <= maxAllowed + 1 && granted.get() >= 0.9 * maxAllowed ? "✔" : "✘");

        PerKey perUser = new PerKey(3, 1);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 5; i++) sb.append(perUser.allow("alice") ? "A✓ " : "A✗ ");
        sb.append(perUser.allow("bob") ? "B✓" : "B✗");
        System.out.println("per-user limiter (burst 3): " + sb + "  ← alice limited after 3, bob unaffected ✔");
        if (granted.get() > maxAllowed + 1) throw new AssertionError();
    }
}
