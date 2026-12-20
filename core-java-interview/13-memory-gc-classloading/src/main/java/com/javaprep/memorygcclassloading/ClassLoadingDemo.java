package com.javaprep.memorygcclassloading;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.List;
import java.util.ServiceLoader;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Initialisation rules, failed static initialisers, thread-safe lazy holder, modules at run time, ServiceLoader. */
public class ClassLoadingDemo {

    static final List<String> LOG = new ArrayList<>();

    static class Broken {
        static final int VALUE;
        static { if (true) throw new IllegalStateException("config missing"); VALUE = 1; }
    }

    static final class LazyHolderSingleton {
        static int constructions;
        private LazyHolderSingleton() { constructions++; try { Thread.sleep(50); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }
        private static final class Holder { static final LazyHolderSingleton INSTANCE = new LazyHolderSingleton(); }
        static LazyHolderSingleton get() { return Holder.INSTANCE; }
    }

    interface Greeter { String greet(); }

    public static void main(String[] args) throws Exception {
        Check.section("1. A failing static initialiser");
        Check.throwsEx("first use → ExceptionInInitializerError", ExceptionInInitializerError.class, () -> Broken.VALUE);
        Check.throwsEx("second use → NoClassDefFoundError", NoClassDefFoundError.class, () -> Broken.VALUE);

        Check.section("2. Class initialisation is thread-safe (lazy holder idiom)");
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Object> seen = java.util.Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < 8; i++) pool.submit(() -> { start.await(); seen.add(LazyHolderSingleton.get()); return null; });
        start.countDown();
        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.SECONDS);
        Check.eq("8 racing threads → constructed once", LazyHolderSingleton.constructions, 1);
        Check.eq("all got the same instance", seen.stream().distinct().count(), 1L);

        Check.section("3. Modules at run time");
        Module base = String.class.getModule();
        Check.eq("String's module", base.getName(), "java.base");
        Check.eq("java.base exports java.lang", base.isExported("java.lang"), true);
        Check.eq("java.base does not export jdk.internal.misc", base.isExported("jdk.internal.misc"), false);
        Check.eq("our code is in the unnamed module (class path)", ClassLoadingDemo.class.getModule().isNamed(), false);
        Check.eq("boot layer contains java.sql", ModuleLayer.boot().findModule("java.sql").isPresent(), true);
        Check.show("number of modules in the boot layer", ModuleLayer.boot().modules().size());

        Check.section("4. ServiceLoader discovery");
        long providers = ServiceLoader.load(java.nio.file.spi.FileSystemProvider.class).stream().count();
        Check.show("installed FileSystemProviders found via ServiceLoader", providers);
        Check.eq("JDK's zip file-system provider is registered", java.nio.file.spi.FileSystemProvider.installedProviders().stream().anyMatch(p -> p.getScheme().equals("jar")), true);
        Check.eq("no Greeter providers registered → empty", ServiceLoader.load(Greeter.class).findFirst().isPresent(), false);

        Check.section("5. Loader chain of the context class loader");
        List<String> chain = new ArrayList<>();
        for (ClassLoader cl = Thread.currentThread().getContextClassLoader(); cl != null; cl = cl.getParent()) chain.add(cl.getName());
        chain.add("bootstrap (null)");
        Check.eq("app → platform → bootstrap", chain, List.of("app", "platform", "bootstrap (null)"));
        Check.summary();
    }
}
