package com.javaprep.memorygcclassloading;

import com.javaprep.common.Check;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A simulated heap with three collectors, to make GC algorithms concrete:
 * <ol>
 *   <li>MARK–SWEEP: mark everything reachable from roots (iterative DFS), free the rest</li>
 *   <li>COPYING (semi-space, Cheney's BFS): copy live objects to to-space, compacting them; forwarding addresses</li>
 *   <li>GENERATIONAL: young (copying) + old; objects surviving N minor GCs are promoted; a card table / remembered set
 *       of old→young references so minor GCs don't scan the old generation</li>
 * </ol>
 */
public final class MyMiniGC {

    /** A heap object: an id, a size, and outgoing references. */
    static final class Obj {
        final String id;
        final int size;
        final List<Obj> refs = new ArrayList<>();
        int age;
        boolean old;
        Obj(String id, int size) { this.id = id; this.size = size; }
        @Override public String toString() { return id; }
    }

    // ============================================================ 1. mark–sweep
    static final class MarkSweepHeap {
        final Set<Obj> heap = new LinkedHashSet<>();
        final Set<Obj> roots = new LinkedHashSet<>();
        Obj alloc(String id, int size) { Obj o = new Obj(id, size); heap.add(o); return o; }

        /** Returns the ids of freed objects. */
        List<String> collect() {
            Set<Obj> marked = new HashSet<>();
            Deque<Obj> stack = new ArrayDeque<>(roots);                // iterative: no recursion depth issues
            while (!stack.isEmpty()) {
                Obj o = stack.pop();
                if (marked.add(o)) for (Obj r : o.refs) stack.push(r);
            }
            List<String> freed = new ArrayList<>();
            heap.removeIf(o -> { boolean dead = !marked.contains(o); if (dead) freed.add(o.id); return dead; });
            return freed;
        }
    }

    // ============================================================ 2. copying (Cheney)
    static final class CopyingHeap {
        Obj[] fromSpace;
        int top;                                                       // bump-pointer allocation
        final List<Obj> roots = new ArrayList<>();
        int copiedLastGc;
        CopyingHeap(int capacity) { fromSpace = new Obj[capacity]; }

        Obj alloc(String id) {
            if (top == fromSpace.length) { collect(); if (top == fromSpace.length) throw new OutOfMemoryError("mini heap full"); }
            Obj o = new Obj(id, 1);
            fromSpace[top++] = o;
            return o;
        }

        void collect() {
            Obj[] toSpace = new Obj[fromSpace.length];
            Map<Obj, Obj> forwarding = new HashMap<>();                // forwarding pointers
            int scan = 0, free = 0;
            for (int i = 0; i < roots.size(); i++) {
                Obj r = roots.get(i);
                if (!forwarding.containsKey(r)) { forwarding.put(r, r); toSpace[free++] = r; }
            }
            while (scan < free) {                                      // breadth-first: scan pointer chases free pointer
                Obj o = toSpace[scan++];
                for (Obj child : o.refs) if (!forwarding.containsKey(child)) { forwarding.put(child, child); toSpace[free++] = child; }
            }
            copiedLastGc = free;
            fromSpace = toSpace;                                       // flip; garbage is never touched
            top = free;
        }
    }

    // ============================================================ 3. generational
    static final class GenerationalHeap {
        final Set<Obj> young = new LinkedHashSet<>();
        final Set<Obj> old = new LinkedHashSet<>();
        final Set<Obj> roots = new LinkedHashSet<>();
        final Set<Obj> rememberedSet = new HashSet<>();                // old objects that point into young ("dirty cards")
        final int tenureAge;
        int minorGcs, promoted;
        GenerationalHeap(int tenureAge) { this.tenureAge = tenureAge; }

        Obj alloc(String id) { Obj o = new Obj(id, 1); young.add(o); return o; }

        /** The write barrier: every reference store goes through here. */
        void writeRef(Obj from, Obj to) {
            from.refs.add(to);
            if (from.old && !to.old) rememberedSet.add(from);
        }

        /** Minor GC: roots + remembered set only; old objects are NOT traversed. Returns how many old objects were scanned. */
        int minorGc() {
            minorGcs++;
            Set<Obj> live = new HashSet<>();
            Deque<Obj> work = new ArrayDeque<>();
            for (Obj r : roots) if (!r.old) work.push(r);
            int oldScanned = 0;
            for (Obj o : rememberedSet) { oldScanned++; for (Obj c : o.refs) if (!c.old) work.push(c); }
            while (!work.isEmpty()) {
                Obj o = work.pop();
                if (o.old || !live.add(o)) continue;
                for (Obj c : o.refs) if (!c.old) work.push(c);
            }
            young.retainAll(live);
            for (Obj o : new ArrayList<>(young)) {
                if (++o.age >= tenureAge) { young.remove(o); o.old = true; old.add(o); promoted++;
                    for (Obj c : o.refs) if (!c.old) rememberedSet.add(o); }
            }
            rememberedSet.removeIf(o -> o.refs.stream().noneMatch(c -> !c.old));
            return oldScanned;
        }
    }

    public static void main(String[] args) {
        Check.section("1. Mark–sweep");
        MarkSweepHeap ms = new MarkSweepHeap();
        Obj a = ms.alloc("A", 10), b = ms.alloc("B", 10), c = ms.alloc("C", 10), d = ms.alloc("D", 10), e = ms.alloc("E", 10);
        a.refs.add(b);
        b.refs.add(c);
        d.refs.add(e);
        e.refs.add(d);                                                 // D ⇄ E: a cycle with no root
        ms.roots.add(a);
        Check.eq("freed: the unreachable cycle D⇄E", ms.collect(), List.of("D", "E"));
        a.refs.clear();
        Check.eq("after A drops B: B and C freed", ms.collect(), List.of("B", "C"));
        Check.eq("heap now", ms.heap.toString(), "[A]");

        Check.section("2. Copying collector: cost ∝ live objects");
        CopyingHeap cp = new CopyingHeap(1000);
        Obj root = cp.alloc("root");
        cp.roots.add(root);
        for (int i = 0; i < 999; i++) { Obj t = cp.alloc("tmp" + i); if (i % 100 == 0) root.refs.add(t); }   // 10 survive
        cp.alloc("trigger");                                           // heap full → GC
        Check.eq("objects copied (root + 10 referenced)", cp.copiedLastGc, 11);
        Check.eq("allocation resumes right after the live objects (compacted)", cp.top, 12);
        Check.eq("compacted order: root first, then its children", cp.fromSpace[0].id + "," + cp.fromSpace[1].id, "root,tmp0");
        CopyingHeap full = new CopyingHeap(3);
        Obj r1 = full.alloc("r1");
        full.roots.add(r1);
        r1.refs.add(full.alloc("x"));
        r1.refs.add(full.alloc("y"));
        Check.throwsEx("everything live and heap full → OutOfMemoryError", OutOfMemoryError.class, () -> full.alloc("z"));

        Check.section("3. Generational: promotion + remembered set");
        GenerationalHeap gen = new GenerationalHeap(3);
        Obj cache = gen.alloc("cache");
        gen.roots.add(cache);
        for (int round = 0; round < 3; round++) { for (int i = 0; i < 50; i++) gen.alloc("garbage"); gen.minorGc(); }
        Check.eq("long-lived 'cache' promoted to old after 3 minor GCs", cache.old, true);
        Check.eq("young generation emptied of garbage", gen.young.size(), 0);
        Obj fresh = gen.alloc("fresh");
        gen.writeRef(cache, fresh);                                    // old → young store: write barrier records it
        Check.eq("write barrier added cache to the remembered set", gen.rememberedSet.contains(cache), true);
        for (int i = 0; i < 1000; i++) { Obj filler = new Obj("old-filler", 1); filler.old = true; gen.old.add(filler); }
        int scanned = gen.minorGc();
        Check.eq("minor GC scanned only remembered old objects, not all 1001", scanned, 1);
        Check.eq("'fresh' survived only because an OLD object references it", gen.young.contains(fresh), true);
        Check.summary();
    }
}
