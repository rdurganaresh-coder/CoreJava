package com.javaprep.collections.custom;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.function.BiFunction;

/**
 * Two thread-safe hash maps that show how ConcurrentHashMap evolved:
 *
 *  1) StripedMap — Java 7 "segments": N independent locks, each guarding its own sub-table.
 *
 *  2) Java8Map  — the Java 8+ design, with the logic that matters in interviews:
 *       • empty bin            → CAS(null → node)                 no lock
 *       • occupied bin         → synchronized(bin head)           lock ONE bin, then re-check the head
 *       • get()                → never locks (volatile reads); follows ForwardingNodes into the new table
 *       • size                 → LongAdder (striped counter, like CHM's baseCount + CounterCell[])
 *       • COOPERATIVE RESIZE   → old bins are copied in STRIDES that any thread can claim (transferIndex);
 *                                a finished bin is replaced by a ForwardingNode; writers that hit one
 *                                call helpTransfer() and copy bins too
 *       • TREEIFICATION        → bin with >= 8 nodes becomes a TreeBin (table >= 64, else resize instead)
 *       • TreeBin read/write   → lockState: WRITER bit, WAITER bit, READER count. Readers use the red-black
 *                                tree when no writer is active, otherwise they walk the bin's linked list —
 *                                so get() NEVER blocks, even on a tree bin being rebalanced
 *       • untreeify            → tree bin back to a list when it shrinks to <= 6 (remove) or a split half has <= 6
 *       • null keys/values     → NullPointerException
 *
 * Simplifications vs the JDK (see notes/20): the waiting thread spins (Thread.onSpinWait) instead of
 * LockSupport.park; resize start/finish uses an AtomicReference instead of the sizeCtl stamp encoding;
 * the tree is a left-leaning red-black tree.
 *
 * Run: javac MyConcurrentHashMap.java && java MyConcurrentHashMap
 */
public class MyConcurrentHashMap {

    // =========================================================== 1) Lock striping (Java 7 idea)
    static final class StripedMap<K, V> {
        private final int stripes;
        private final HashMap<K, V>[] segments;
        private final ReadWriteLock[] locks;
        @SuppressWarnings("unchecked")
        StripedMap(int stripes) {
            this.stripes = stripes;
            segments = new HashMap[stripes];
            locks = new ReadWriteLock[stripes];
            for (int i = 0; i < stripes; i++) { segments[i] = new HashMap<>(); locks[i] = new ReentrantReadWriteLock(); }
        }
        private int seg(Object k) { int h = k.hashCode(); h ^= (h >>> 16); return (h & 0x7fffffff) % stripes; }
        V get(K k) { int s = seg(k); locks[s].readLock().lock(); try { return segments[s].get(k); } finally { locks[s].readLock().unlock(); } }
        V merge(K k, V v, BiFunction<? super V, ? super V, ? extends V> fn) {
            int s = seg(k); locks[s].writeLock().lock(); try { return segments[s].merge(k, v, fn); } finally { locks[s].writeLock().unlock(); }
        }
        int size() {
            for (ReadWriteLock l : locks) l.readLock().lock();
            try { int n = 0; for (HashMap<K, V> m : segments) n += m.size(); return n; }
            finally { for (ReadWriteLock l : locks) l.readLock().unlock(); }
        }
    }

    // =========================================================== 2) Java 8+ design
    static final class Java8Map<K, V> {
        static final int TREEIFY_THRESHOLD = 8, UNTREEIFY_THRESHOLD = 6, MIN_TREEIFY_CAPACITY = 64;
        static final int MIN_TRANSFER_STRIDE = 16, MAXIMUM_CAPACITY = 1 << 30;
        static final int HASH_BITS = 0x7fffffff;                    // normal hashes are >= 0

        // ---------------- bin types
        static final class Node<K, V> {
            final int hash; final K key; final long seq;
            volatile V val;
            volatile Node<K, V> next;
            Node(int hash, K key, V val, Node<K, V> next, long seq) { this.hash = hash; this.key = key; this.val = val; this.next = next; this.seq = seq; }
        }
        /** Placed in an old-table slot once that bin has been moved. JDK: hash == MOVED (-1). */
        static final class ForwardingNode {
            final Resize resize;
            ForwardingNode(Resize r) { this.resize = r; }
        }
        /** One resize in progress: the shared state helper threads cooperate on. */
        static final class Resize {
            final AtomicReferenceArray<Object> oldTab, newTab;
            final AtomicInteger transferIndex;        // next bins to claim are [transferIndex - stride, transferIndex)
            final AtomicInteger binsDone = new AtomicInteger();
            final ForwardingNode fwd;
            Resize(AtomicReferenceArray<Object> oldTab) {
                this.oldTab = oldTab;
                this.newTab = new AtomicReferenceArray<>(oldTab.length() << 1);
                this.transferIndex = new AtomicInteger(oldTab.length());
                this.fwd = new ForwardingNode(this);
            }
        }

        /** Tree bin. JDK: hash == TREEBIN (-2). Writers hold synchronized(this) AND the WRITER bit for tree changes. */
        final class TreeBin {
            static final int WRITER = 1, WAITER = 2, READER = 4;
            final AtomicInteger lockState = new AtomicInteger();
            volatile Node<K, V> first;                  // all nodes as a linked list (readers' fallback path)
            volatile TNode root;
            int size;
            final class TNode { Node<K, V> e; TNode left, right; boolean red = true; TNode(Node<K, V> e) { this.e = e; } }

            TreeBin(Node<K, V> chain) {
                first = chain;
                for (Node<K, V> e = chain; e != null; e = e.next) { root = insert(root, e); root.red = false; size++; }
            }

            // ---- reader/writer protocol (JDK TreeBin.lockRoot / contendedLock / find)
            void lockRoot() {
                while (true) {
                    int s = lockState.get();
                    if ((s & ~WAITER) == 0) { if (lockState.compareAndSet(s, WRITER)) return; }     // no readers → take it
                    else if ((s & WAITER) == 0) lockState.compareAndSet(s, s | WAITER);           // tell new readers to use the list
                    else Thread.onSpinWait();                                                     // JDK parks here
                }
            }
            void unlockRoot() { lockState.set(0); }

            /** Never blocks: tree search if no writer; otherwise linear walk of the `first` list. */
            Node<K, V> find(int h, Object k) {
                for (Node<K, V> e = first; e != null; ) {
                    int s = lockState.get();
                    if ((s & (WAITER | WRITER)) != 0) {
                        if (e.hash == h && k.equals(e.key)) return e;
                        e = e.next;
                    } else if (lockState.compareAndSet(s, s + READER)) {
                        try { TNode p = findTree(root, h, k); return p == null ? null : p.e; }
                        finally { lockState.addAndGet(-READER); }
                    }
                }
                return null;
            }

            /** Caller holds synchronized(this). Returns existing node, or null after inserting a new one. */
            Node<K, V> putTreeVal(int h, K k, V v, long seq) {
                TNode p = findTree(root, h, k);
                if (p != null) return p.e;
                Node<K, V> x = new Node<>(h, k, v, first, seq);
                first = x;                                   // visible to list-walking readers immediately
                lockRoot();
                try { root = insert(root, x); root.red = false; size++; }
                finally { unlockRoot(); }
                return null;
            }

            /** Caller holds synchronized(this). Returns true if the bin is now small enough to untreeify. */
            boolean removeTreeNode(Node<K, V> target) {
                if (first == target) first = target.next;                       // unlink from list
                else for (Node<K, V> q = first; q != null; q = q.next) if (q.next == target) { q.next = target.next; break; }
                lockRoot();
                try {
                    if (!isRed(root.left) && !isRed(root.right)) root.red = true;
                    root = delete(root, target);
                    if (root != null) root.red = false;
                    size--;
                } finally { unlockRoot(); }
                return size <= UNTREEIFY_THRESHOLD;
            }

            // ---- tree ordering & search (same rules as HashMap's tree bins)
            int cmp(Node<K, V> a, Node<K, V> b) {
                if (a.hash != b.hash) return a.hash < b.hash ? -1 : 1;
                if (a.key instanceof Comparable && a.key.getClass() == b.key.getClass()) {
                    @SuppressWarnings("unchecked") int d = ((Comparable<Object>) a.key).compareTo(b.key);
                    if (d != 0) return d;
                }
                int d = a.key.getClass().getName().compareTo(b.key.getClass().getName());
                if (d != 0) return d;
                int ia = System.identityHashCode(a.key), ib = System.identityHashCode(b.key);
                if (ia != ib) return ia < ib ? -1 : 1;
                return Long.compare(a.seq, b.seq);
            }
            TNode findTree(TNode p, int h, Object k) {
                while (p != null) {
                    int ph = p.e.hash;
                    if (ph > h) p = p.left;
                    else if (ph < h) p = p.right;
                    else {
                        Object pk = p.e.key;
                        if (k.equals(pk)) return p;
                        int dir = 0;
                        if (k instanceof Comparable && k.getClass() == pk.getClass()) {
                            @SuppressWarnings("unchecked") int d = ((Comparable<Object>) k).compareTo(pk);
                            dir = d;
                        }
                        if (dir != 0) p = dir < 0 ? p.left : p.right;
                        else { TNode q = findTree(p.right, h, k); if (q != null) return q; p = p.left; }
                    }
                }
                return null;
            }
            boolean isRed(TNode x) { return x != null && x.red; }
            TNode rotL(TNode h) { TNode x = h.right; h.right = x.left; x.left = h; x.red = h.red; h.red = true; return x; }
            TNode rotR(TNode h) { TNode x = h.left; h.left = x.right; x.right = h; x.red = h.red; h.red = true; return x; }
            void flip(TNode h) { h.red = !h.red; h.left.red = !h.left.red; h.right.red = !h.right.red; }
            TNode fix(TNode h) {
                if (isRed(h.right) && !isRed(h.left)) h = rotL(h);
                if (isRed(h.left) && isRed(h.left.left)) h = rotR(h);
                if (isRed(h.left) && isRed(h.right)) flip(h);
                return h;
            }
            TNode insert(TNode h, Node<K, V> e) {
                if (h == null) return new TNode(e);
                if (cmp(e, h.e) < 0) h.left = insert(h.left, e); else h.right = insert(h.right, e);
                return fix(h);
            }
            TNode moveRedLeft(TNode h) { flip(h); if (isRed(h.right.left)) { h.right = rotR(h.right); h = rotL(h); flip(h); } return h; }
            TNode moveRedRight(TNode h) { flip(h); if (isRed(h.left.left)) { h = rotR(h); flip(h); } return h; }
            TNode delete(TNode h, Node<K, V> t) {
                if (cmp(t, h.e) < 0) {
                    if (!isRed(h.left) && !isRed(h.left.left)) h = moveRedLeft(h);
                    h.left = delete(h.left, t);
                } else {
                    if (isRed(h.left)) h = rotR(h);
                    if (h.e == t && h.right == null) return null;
                    if (!isRed(h.right) && !isRed(h.right.left)) h = moveRedRight(h);
                    if (h.e == t) { TNode m = h.right; while (m.left != null) m = m.left; h.e = m.e; h.right = deleteMin(h.right); }
                    else h.right = delete(h.right, t);
                }
                return fix(h);
            }
            TNode deleteMin(TNode h) {
                if (h.left == null) return null;
                if (!isRed(h.left) && !isRed(h.left.left)) h = moveRedLeft(h);
                h.left = deleteMin(h.left);
                return fix(h);
            }
        }

        // ---------------- map fields
        volatile AtomicReferenceArray<Object> table;
        volatile int sizeCtl;                                       // next resize threshold (0.75 n)
        final AtomicReference<Resize> resizing = new AtomicReference<>();
        final LongAdder count = new LongAdder();
        final AtomicLong seqGen = new AtomicLong();
        // statistics
        final AtomicLong casInserts = new AtomicLong(), lockedInserts = new AtomicLong(), resizes = new AtomicLong(),
                helperBins = new AtomicLong(), treeifies = new AtomicLong(), untreeifies = new AtomicLong(),
                forwardedReads = new AtomicLong(), resizeInsteadOfTreeify = new AtomicLong();

        Java8Map(int initialCapacityPowerOf2) {
            table = new AtomicReferenceArray<>(initialCapacityPowerOf2);
            sizeCtl = initialCapacityPowerOf2 - (initialCapacityPowerOf2 >>> 2);
        }

        static int spread(int h) { return (h ^ (h >>> 16)) & HASH_BITS; }

        // ---------------- get: lock-free
        @SuppressWarnings("unchecked")
        V get(Object key) {
            int h = spread(key.hashCode());
            AtomicReferenceArray<Object> tab = table;
            while (true) {
                Object b = tab.get((tab.length() - 1) & h);
                if (b == null) return null;
                if (b instanceof ForwardingNode f) { forwardedReads.incrementAndGet(); tab = f.resize.newTab; continue; }
                if (b instanceof Java8Map<?, ?>.TreeBin tb) { Node<K, V> e = ((TreeBin) tb).find(h, key); return e == null ? null : e.val; }
                for (Node<K, V> e = (Node<K, V>) b; e != null; e = e.next) if (e.hash == h && key.equals(e.key)) return e.val;
                return null;
            }
        }

        V put(K key, V value) { return putVal(key, value, null); }
        V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> fn) { return putVal(key, value, fn); }

        // ---------------- putVal: CAS empty bin, lock occupied bin, help resizes, treeify
        @SuppressWarnings("unchecked")
        private V putVal(K key, V value, BiFunction<? super V, ? super V, ? extends V> mergeFn) {
            if (key == null || value == null) throw new NullPointerException();
            int h = spread(key.hashCode());
            AtomicReferenceArray<Object> tab = table;
            while (true) {
                int i = (tab.length() - 1) & h;
                Object f = tab.get(i);
                if (f == null) {
                    if (tab.compareAndSet(i, null, new Node<>(h, key, value, null, seqGen.getAndIncrement()))) {
                        casInserts.incrementAndGet();
                        addCount(1, tab);
                        return null;
                    }
                    continue;                                              // lost the CAS race → retry
                }
                if (f instanceof ForwardingNode fwd) { tab = helpTransfer(fwd.resize); continue; }

                V oldVal = null; boolean found = false; int binCount = 0;
                synchronized (f) {
                    if (tab.get(i) != f) continue;                         // head changed while we waited → retry
                    if (f instanceof Java8Map<?, ?>.TreeBin raw) {
                        TreeBin tb = (TreeBin) raw;
                        Node<K, V> p = tb.putTreeVal(h, key, value, seqGen.getAndIncrement());
                        if (p != null) { found = true; oldVal = p.val; p.val = mergeFn == null ? value : mergeFn.apply(oldVal, value); }
                        else lockedInserts.incrementAndGet();
                    } else {
                        for (Node<K, V> e = (Node<K, V>) f; ; e = e.next) {
                            binCount++;
                            if (e.hash == h && key.equals(e.key)) {
                                found = true; oldVal = e.val;
                                e.val = mergeFn == null ? value : mergeFn.apply(oldVal, value);
                                break;
                            }
                            if (e.next == null) {
                                e.next = new Node<>(h, key, value, null, seqGen.getAndIncrement());
                                lockedInserts.incrementAndGet();
                                break;
                            }
                        }
                    }
                }
                if (binCount >= TREEIFY_THRESHOLD) treeifyBin(tab, i);
                if (found) return oldVal;
                addCount(1, tab);
                return null;
            }
        }

        // ---------------- remove (with untreeify)
        @SuppressWarnings("unchecked")
        V remove(Object key) {
            int h = spread(key.hashCode());
            AtomicReferenceArray<Object> tab = table;
            while (true) {
                int i = (tab.length() - 1) & h;
                Object f = tab.get(i);
                if (f == null) return null;
                if (f instanceof ForwardingNode fwd) { tab = helpTransfer(fwd.resize); continue; }
                V old = null;
                synchronized (f) {
                    if (tab.get(i) != f) continue;
                    if (f instanceof Java8Map<?, ?>.TreeBin raw) {
                        TreeBin tb = (TreeBin) raw;
                        TreeBin.TNode p = tb.findTree(tb.root, h, key);
                        if (p == null) return null;
                        Node<K, V> target = p.e;
                        old = target.val;
                        if (tb.removeTreeNode(target)) {                      // too small → back to a list
                            tab.set(i, tb.first);
                            untreeifies.incrementAndGet();
                        }
                    } else {
                        Node<K, V> pred = null;
                        for (Node<K, V> e = (Node<K, V>) f; e != null; pred = e, e = e.next) {
                            if (e.hash == h && key.equals(e.key)) {
                                old = e.val;
                                if (pred == null) tab.set(i, e.next); else pred.next = e.next;
                                break;
                            }
                        }
                        if (old == null) return null;
                    }
                }
                count.decrement();
                return old;
            }
        }

        // ---------------- treeify (or resize when the table is small)
        @SuppressWarnings("unchecked")
        private void treeifyBin(AtomicReferenceArray<Object> tab, int index) {
            if (tab.length() < MIN_TREEIFY_CAPACITY) { resizeInsteadOfTreeify.incrementAndGet(); tryStartResize(tab, true); return; }
            Object b = tab.get(index);
            if (!(b instanceof Node)) return;
            synchronized (b) {
                if (tab.get(index) != b) return;
                Node<K, V> chain = (Node<K, V>) b;
                int n = 0; for (Node<K, V> e = chain; e != null; e = e.next) n++;
                if (n < TREEIFY_THRESHOLD) return;
                tab.set(index, new TreeBin(chain));                     // the chain itself becomes TreeBin.first
                treeifies.incrementAndGet();
            }
        }

        // ---------------- counting + resize trigger
        private void addCount(long x, AtomicReferenceArray<Object> tab) {
            count.add(x);
            if (count.sum() >= sizeCtl) tryStartResize(tab, false);
        }

        private void tryStartResize(AtomicReferenceArray<Object> tab, boolean forTreeify) {
            if (tab != table || tab.length() >= MAXIMUM_CAPACITY) return;
            Resize current = resizing.get();
            if (current != null) { if (current.oldTab == tab) helpTransfer(current); return; }
            if (!forTreeify && count.sum() < sizeCtl) return;
            Resize r = new Resize(tab);
            if (resizing.compareAndSet(null, r)) {
                if (table != tab) { resizing.set(null); return; }        // somebody already finished this table
                resizes.incrementAndGet();
                transfer(r, false);
            } else {
                Resize other = resizing.get();
                if (other != null && other.oldTab == tab) helpTransfer(other);
            }
        }

        /** Join an in-progress resize; returns the table to retry on. */
        AtomicReferenceArray<Object> helpTransfer(Resize r) {
            transfer(r, true);
            return table;
        }

        /** Claim strides of bins (high → low, like the JDK) until none are left, then wait for completion. */
        private void transfer(Resize r, boolean helper) {
            int n = r.oldTab.length();
            int stride = Math.max(MIN_TRANSFER_STRIDE, n / (4 * Runtime.getRuntime().availableProcessors()));
            while (true) {
                int hi = r.transferIndex.get();
                if (hi <= 0) break;
                int lo = Math.max(0, hi - stride);
                if (!r.transferIndex.compareAndSet(hi, lo)) continue;   // another thread claimed this stride
                for (int i = hi - 1; i >= lo; i--) {
                    transferBin(r, i, n);
                    if (helper) helperBins.incrementAndGet();
                    if (r.binsDone.incrementAndGet() == n) {             // last bin overall → publish new table
                        sizeCtl = (n << 1) - (n >>> 1);                  // 0.75 × 2n
                        table = r.newTab;
                        resizing.set(null);
                    }
                }
            }
            while (table == r.oldTab) Thread.onSpinWait();               // wait for other movers to finish
        }

        @SuppressWarnings("unchecked")
        private void transferBin(Resize r, int i, int n) {
            AtomicReferenceArray<Object> oldTab = r.oldTab, newTab = r.newTab;
            while (true) {
                Object f = oldTab.get(i);
                if (f == null) { if (oldTab.compareAndSet(i, null, r.fwd)) return; continue; }
                synchronized (f) {
                    if (oldTab.get(i) != f) continue;
                    List<Node<K, V>> nodes = new ArrayList<>();
                    if (f instanceof Java8Map<?, ?>.TreeBin raw) { for (Node<K, V> e = ((TreeBin) raw).first; e != null; e = e.next) nodes.add(e); }
                    else for (Node<K, V> e = (Node<K, V>) f; e != null; e = e.next) nodes.add(e);
                    List<Node<K, V>> lo = new ArrayList<>(), hi = new ArrayList<>();
                    for (Node<K, V> e : nodes) ((e.hash & n) == 0 ? lo : hi).add(e);
                    // NEW nodes are built so readers still walking the old bin are never disturbed
                    newTab.set(i, buildBin(lo, f instanceof Java8Map<?, ?>.TreeBin));
                    newTab.set(i + n, buildBin(hi, f instanceof Java8Map<?, ?>.TreeBin));
                    oldTab.set(i, r.fwd);                                    // readers now get redirected
                    return;
                }
            }
        }

        private Object buildBin(List<Node<K, V>> nodes, boolean wasTree) {
            if (nodes.isEmpty()) return null;
            Node<K, V> head = null;
            for (int k = nodes.size() - 1; k >= 0; k--) { Node<K, V> e = nodes.get(k); head = new Node<>(e.hash, e.key, e.val, head, e.seq); }
            if (wasTree) {
                if (nodes.size() <= UNTREEIFY_THRESHOLD) { untreeifies.incrementAndGet(); return head; }
                return new TreeBin(head);
            }
            return head;
        }

        long size() { return count.sum(); }
        int capacity() { return table.length(); }
        int treeBins() { int t = 0; AtomicReferenceArray<Object> tab = table; for (int i = 0; i < tab.length(); i++) if (tab.get(i) instanceof Java8Map<?, ?>.TreeBin) t++; return t; }

        @SuppressWarnings("unchecked")
        Map<K, V> snapshot() {
            Map<K, V> m = new HashMap<>();
            AtomicReferenceArray<Object> tab = table;
            for (int i = 0; i < tab.length(); i++) {
                Object b = tab.get(i);
                Node<K, V> e = b instanceof Java8Map<?, ?>.TreeBin tb ? ((TreeBin) tb).first : (Node<K, V>) b;
                for (; e != null; e = e.next) m.put(e.key, e.val);
            }
            return m;
        }
    }

    // =========================================================== tests
    record Colliding(int id) implements Comparable<Colliding> {        // all instances → same bin → tree bins
        @Override public int hashCode() { return 1_000_003; }
        @Override public int compareTo(Colliding o) { return Integer.compare(id, o.id); }
    }

    public static void main(String[] args) throws Exception {
        int threads = 8, perThread = 50_000, keys = 1_000;

        System.out.println("── A. Contended merge(k, 1, sum): 8 threads × 50,000 over 1,000 keys ──");
        StripedMap<Integer, Integer> striped = new StripedMap<>(16);
        Java8Map<Integer, Integer> j8 = new Java8Map<>(2);               // start TINY → many concurrent resizes
        ConcurrentHashMap<Integer, Integer> jdk = new ConcurrentHashMap<>();
        Map<Integer, Integer> unsafe = new HashMap<>();
        long t0 = System.nanoTime();
        hammer(threads, perThread, keys, k -> striped.merge(k, 1, Integer::sum));
        long t1 = System.nanoTime();
        hammer(threads, perThread, keys, k -> j8.merge(k, 1, Integer::sum));
        long t2 = System.nanoTime();
        hammer(threads, perThread, keys, k -> jdk.merge(k, 1, Integer::sum));
        long t3 = System.nanoTime();
        hammer(threads, perThread, keys, k -> unsafe.merge(k, 1, Integer::sum));
        long expected = (long) threads * perThread, s1 = 0, s2 = 0, s3 = 0, s4 = 0;
        for (int k = 0; k < keys; k++) {
            s1 += Optional.ofNullable(striped.get(k)).orElse(0); s2 += Optional.ofNullable(j8.get(k)).orElse(0);
            s3 += jdk.getOrDefault(k, 0); s4 += unsafe.getOrDefault(k, 0);
        }
        System.out.printf("  StripedMap (16 locks)       total=%d %s %d ms%n", s1, s1 == expected ? "✔" : "✘", (t1 - t0) / 1_000_000);
        System.out.printf("  Java8Map (CAS + bin locks)  total=%d %s %d ms  (started at capacity 2 → %d; resizes=%d; bins copied by helper threads=%d)%n",
                s2, s2 == expected ? "✔" : "✘", (t2 - t1) / 1_000_000, j8.capacity(), j8.resizes.get(), j8.helperBins.get());
        System.out.printf("  java.util.ConcurrentHashMap total=%d %s %d ms%n", s3, s3 == expected ? "✔" : "✘", (t3 - t2) / 1_000_000);
        System.out.printf("  plain HashMap (UNSAFE)      total=%d %s%n", s4, s4 == expected ? "(got lucky)" : "✘ lost updates");

        System.out.println("\n── B. Concurrent treeify + resize + lock-free readers (colliding keys) ──");
        Java8Map<Object, Integer> m = new Java8Map<>(4);
        int writers = 6, perWriter = 40_000;
        AtomicBoolean stop = new AtomicBoolean();
        AtomicLong readerViolations = new AtomicLong(), reads = new AtomicLong();
        Thread[] readers = new Thread[2];
        for (int rI = 0; rI < readers.length; rI++) {
            readers[rI] = new Thread(() -> {
                Random r = new Random();
                Map<Object, Integer> seenMax = new HashMap<>();          // per reader: values it has already observed
                while (!stop.get()) {
                    Object k = r.nextBoolean() ? new Colliding(r.nextInt(120)) : (Object) r.nextInt(5_000);
                    Integer v = m.get(k);
                    reads.incrementAndGet();
                    Integer prev = seenMax.get(k);
                    if (prev != null && (v == null || v < prev)) readerViolations.incrementAndGet();   // values only grow in this phase
                    if (v != null) seenMax.merge(k, v, Math::max);
                }
            });
            readers[rI].start();
        }
        ExecutorService pool = Executors.newFixedThreadPool(writers);
        List<Future<Map<Object, Integer>>> futures = new ArrayList<>();
        for (int w = 0; w < writers; w++) {
            final int seed = w;
            futures.add(pool.submit(() -> {
                Random r = new Random(seed);
                Map<Object, Integer> mine = new HashMap<>();
                for (int i = 0; i < perWriter; i++) {
                    Object k = r.nextInt(3) == 0 ? new Colliding(r.nextInt(120)) : (Object) r.nextInt(5_000);
                    m.merge(k, 1, Integer::sum);
                    mine.merge(k, 1, Integer::sum);
                }
                return mine;
            }));
        }
        Map<Object, Integer> expectedCounts = new HashMap<>();
        for (Future<Map<Object, Integer>> f : futures) f.get().forEach((k, v) -> expectedCounts.merge(k, v, Integer::sum));
        stop.set(true);
        for (Thread t : readers) t.join();
        boolean ok = m.snapshot().equals(expectedCounts) && m.size() == expectedCounts.size();
        System.out.printf("  %d writers × %,d merges: every per-key count exact %s  (size=%d, capacity 4 → %d)%n",
                writers, perWriter, ok ? "✔" : "✘", m.size(), m.capacity());
        System.out.printf("  treeifications=%d (resize-instead-of-treeify=%d), tree bins now=%d, resizes=%d, helper-copied bins=%d%n",
                m.treeifies.get(), m.resizeInsteadOfTreeify.get(), m.treeBins(), m.resizes.get(), m.helperBins.get());
        System.out.printf("  %,d concurrent lock-free reads (%,d followed a ForwardingNode), value went backwards/vanished: %d %s%n",
                reads.get(), m.forwardedReads.get(), readerViolations.get(), readerViolations.get() == 0 ? "✔" : "✘");

        System.out.println("\n── C. Concurrent removes → untreeify ──");
        List<Callable<Void>> removers = new ArrayList<>();
        for (int w = 0; w < 4; w++) {
            final int part = w;
            removers.add(() -> { for (int id = part; id < 120; id += 4) if (id >= 4) m.remove(new Colliding(id)); return null; });
        }
        pool.invokeAll(removers);
        pool.shutdown();
        long left = m.snapshot().keySet().stream().filter(k -> k instanceof Colliding).count();
        System.out.printf("  Colliding keys left=%d (expected 4) %s, untreeifications=%d, tree bins now=%d%n",
                left, left == 4 ? "✔" : "✘", m.untreeifies.get(), m.treeBins());
        try { m.put("x", null); } catch (NullPointerException e) { System.out.println("  put(k, null) → NullPointerException ✔"); }
        if (!ok || readerViolations.get() != 0 || left != 4 || s2 != expected) throw new AssertionError("concurrency test failed");
    }

    interface IntTask { void run(int key); }

    static void hammer(int threads, int perThread, int keys, IntTask task) throws InterruptedException {
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1), done = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            final int seed = t;
            pool.submit(() -> {
                try { start.await(); Random r = new Random(seed); for (int i = 0; i < perThread; i++) task.run(r.nextInt(keys)); }
                catch (Exception ignored) { }
                finally { done.countDown(); }
            });
        }
        start.countDown();
        done.await(120, TimeUnit.SECONDS);
        pool.shutdownNow();
    }
}
