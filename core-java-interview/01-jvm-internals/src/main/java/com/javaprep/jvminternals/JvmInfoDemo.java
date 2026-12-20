package com.javaprep.jvminternals;

import com.javaprep.common.Check;

import java.io.DataInputStream;
import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;

/**
 * Looks at the running JVM from the inside: version, memory areas, the class-file format,
 * stack depth, lazy class initialisation and JIT warm-up.
 */
public class JvmInfoDemo {

    static int depth;

    static void recurse() { depth++; recurse(); }

    static class Lazy {
        static { System.out.println("    <clinit> of Lazy runs now"); }
        static final int CONSTANT = 42;        // compile-time constant: inlined, no initialisation
        static int counter = 0;                // non-constant: touching it initialises the class
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. Which JVM is this?");
        Check.show("java.version", System.getProperty("java.version"));
        Check.show("java.vm.name", System.getProperty("java.vm.name"));
        Check.show("Runtime.version().feature()", Runtime.version().feature());
        Check.show("available processors", Runtime.getRuntime().availableProcessors());
        Check.show("GC in use", ManagementFactory.getGarbageCollectorMXBeans().stream().map(b -> b.getName()).toList());

        Check.section("2. Memory areas (heap pools, metaspace, code cache)");
        Runtime rt = Runtime.getRuntime();
        Check.show("max heap (MB)", rt.maxMemory() / (1024 * 1024));
        for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
            System.out.printf("    %-36s type=%-8s used=%,d KB%n", pool.getName(), pool.getType(), pool.getUsage().getUsed() / 1024);
        }

        Check.section("3. The class-file format: read our own .class header");
        try (InputStream in = JvmInfoDemo.class.getResourceAsStream("JvmInfoDemo.class");
             DataInputStream data = new DataInputStream(in)) {
            int magic = data.readInt();
            int minor = data.readUnsignedShort();
            int major = data.readUnsignedShort();
            Check.eq("magic number", Integer.toHexString(magic).toUpperCase(), "CAFEBABE");
            Check.show("major version (65 = Java 21, 69 = 25, 71 = 27)", major + " (minor " + minor + ")");
            Check.that("major version = 44 + feature release", major - 44 >= 21);
        }

        Check.section("4. Each thread has its own stack: how deep can we recurse?");
        try { recurse(); } catch (StackOverflowError e) {
            Check.show("frames before StackOverflowError (depends on -Xss)", depth);
            Check.that("StackOverflowError is an Error, not an Exception", e instanceof Error);
        }

        Check.section("5. Lazy class initialisation");
        System.out.println("    reading Lazy.CONSTANT (inlined by javac)...");
        Check.eq("Lazy.CONSTANT", Lazy.CONSTANT, 42);
        System.out.println("    reading Lazy.counter (a real static field)...");
        Check.eq("Lazy.counter", Lazy.counter, 0);

        Check.section("6. JIT warm-up: the same work gets faster as it gets compiled");
        for (int round = 1; round <= 5; round++) {
            long t0 = System.nanoTime();
            long r = 0;
            for (int i = 0; i < 2_000_000; i++) r += Integer.bitCount(i) * (long) i % 7;
            long micros = (System.nanoTime() - t0) / 1000;
            System.out.printf("    round %d: %,7d µs (result %d)%n", round, micros, r);
        }
        System.out.println("    (round 1 runs interpreted/C1; later rounds run C2-compiled code. Use JMH for real benchmarks.)");

        Check.section("7. Where does an object live? Identity hash lives in the header, not the address");
        Object o = new Object();
        Check.show("System.identityHashCode(o)", Integer.toHexString(System.identityHashCode(o)));
        Check.eq("default toString uses that hash", o.toString(), "java.lang.Object@" + Integer.toHexString(o.hashCode()));
        Check.summary();
    }
}
