package com.javaprep.concurrency.solutions;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * Concurrent web crawler (LeetCode 1242 style) over a SIMULATED web (each fetch "takes" 50 ms of I/O):
 *   • one virtual thread per URL fetch (I/O bound → virtual threads are ideal)
 *   • ConcurrentHashMap.newKeySet().add(url) is the atomic "visit once" check
 *   • a Phaser counts in-flight tasks: register before forking, arriveAndDeregister when done → main waits for 0
 *   • a Semaphore caps concurrent fetches per crawl (politeness / bulkhead)
 * Verified: same set of pages as a sequential BFS, much faster.
 */
public class ConcurrentWebCrawler {
    /** Fake web: page i links to a few others, all on host "example.com" except some external links. */
    static Map<String, List<String>> buildWeb(int pages, long seed) {
        Random r = new Random(seed);
        Map<String, List<String>> web = new HashMap<>();
        for (int i = 0; i < pages; i++) {
            List<String> links = new ArrayList<>();
            for (int k = 0; k < 4; k++) links.add("http://example.com/p" + r.nextInt(pages));
            if (r.nextInt(5) == 0) links.add("http://other.org/x" + i);        // must not be followed (other host)
            web.put("http://example.com/p" + i, links);
        }
        return web;
    }
    static String host(String url) { return url.split("/")[2]; }

    static List<String> fetch(Map<String, List<String>> web, String url) {
        try { Thread.sleep(50); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }   // network latency
        return web.getOrDefault(url, List.of());
    }

    static Set<String> crawlConcurrent(Map<String, List<String>> web, String start, int maxConcurrent) throws InterruptedException {
        String h = host(start);
        Set<String> visited = ConcurrentHashMap.newKeySet();
        Semaphore limit = new Semaphore(maxConcurrent);
        Phaser inFlight = new Phaser(1);                                      // party 1 = the main thread
        AtomicInteger maxSeen = new AtomicInteger(), current = new AtomicInteger();
        try (ExecutorService exec = Executors.newVirtualThreadPerTaskExecutor()) {
            visited.add(start);
            submit(exec, web, start, h, visited, limit, inFlight, current, maxSeen);
            inFlight.arriveAndAwaitAdvance();                                 // wait until every task deregistered
        }
        System.out.println("   max concurrent fetches observed: " + maxSeen.get() + " (limit " + maxConcurrent + ")");
        return visited;
    }
    static void submit(ExecutorService exec, Map<String, List<String>> web, String url, String h, Set<String> visited,
                       Semaphore limit, Phaser inFlight, AtomicInteger current, AtomicInteger maxSeen) {
        inFlight.register();                                                  // BEFORE the task starts
        exec.submit(() -> {
            try {
                limit.acquire();
                List<String> links;
                try { maxSeen.accumulateAndGet(current.incrementAndGet(), Math::max); links = fetch(web, url); current.decrementAndGet(); }
                finally { limit.release(); }
                for (String next : links)
                    if (host(next).equals(h) && visited.add(next))           // atomic visit-once
                        submit(exec, web, next, h, visited, limit, inFlight, current, maxSeen);
            } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            finally { inFlight.arriveAndDeregister(); }
        });
    }

    static Set<String> crawlSequential(Map<String, List<String>> web, String start) {
        String h = host(start);
        Set<String> visited = new LinkedHashSet<>(List.of(start));
        Deque<String> q = new ArrayDeque<>(List.of(start));
        while (!q.isEmpty()) for (String next : fetch(web, q.poll())) if (host(next).equals(h) && visited.add(next)) q.add(next);
        return visited;
    }

    public static void main(String[] args) throws Exception {
        Map<String, List<String>> web = buildWeb(400, 7);
        String start = "http://example.com/p0";
        long t0 = System.nanoTime();
        Set<String> par = crawlConcurrent(web, start, 64);
        long tPar = (System.nanoTime() - t0) / 1_000_000;
        Map<String, List<String>> small = buildWeb(60, 7);
        t0 = System.nanoTime();
        Set<String> seqSmall = crawlSequential(small, start);
        long tSeqSmall = (System.nanoTime() - t0) / 1_000_000;
        Set<String> parSmall = crawlConcurrent(small, start, 64);
        System.out.printf("concurrent crawl of 400-page site: %d pages in %d ms (sequential would need ≈ %d ms at 50 ms/page)%n", par.size(), tPar, par.size() * 50);
        System.out.printf("60-page site: sequential %d pages in %d ms; concurrent finds the SAME set: %s%n", seqSmall.size(), tSeqSmall, parSmall.equals(seqSmall) ? "✔" : "✘");
        System.out.println("no external host crawled: " + (par.stream().allMatch(u -> u.startsWith("http://example.com")) ? "✔" : "✘"));
        if (!parSmall.equals(seqSmall)) throw new AssertionError();
    }
}
