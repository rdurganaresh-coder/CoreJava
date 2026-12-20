package com.javaprep.memorygcclassloading;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MyMiniGCTest {

    @Test
    void markSweepFreesUnreachableCycles() {
        var heap = new MyMiniGC.MarkSweepHeap();
        var root = heap.alloc("root", 1);
        var x = heap.alloc("x", 1);
        var y = heap.alloc("y", 1);
        x.refs.add(y);
        y.refs.add(x);
        heap.roots.add(root);
        assertEquals(List.of("x", "y"), heap.collect());
    }

    @Test
    void copyingCompactsLiveObjects() {
        var heap = new MyMiniGC.CopyingHeap(10);
        var root = heap.alloc("r");
        heap.roots.add(root);
        for (int i = 0; i < 9; i++) heap.alloc("g" + i);
        heap.alloc("after-gc");
        assertEquals(1, heap.copiedLastGc);
        assertEquals(2, heap.top);
    }

    @Test
    void generationalPromotes() {
        var gen = new MyMiniGC.GenerationalHeap(2);
        var keep = gen.alloc("keep");
        gen.roots.add(keep);
        gen.minorGc();
        gen.minorGc();
        assertTrue(keep.old);
    }
}
