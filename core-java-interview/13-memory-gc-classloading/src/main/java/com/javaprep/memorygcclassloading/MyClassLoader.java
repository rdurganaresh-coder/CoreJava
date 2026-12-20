package com.javaprep.memorygcclassloading;

import com.javaprep.common.Check;

import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.function.Supplier;
import java.util.stream.Stream;

/**
 * A custom class loader that loads classes from a directory, used to show:
 * class identity = name + loader, ClassCastException between "the same" class, parent-first vs child-first
 * delegation, hot reloading a new version, and class unloading when the loader becomes unreachable.
 * The plugin source is compiled at run time with the JDK's javax.tools compiler.
 */
public final class MyClassLoader extends ClassLoader {
    private final Path dir;
    private final boolean childFirst;

    public MyClassLoader(Path dir, ClassLoader parent, boolean childFirst) {
        super("my-loader", parent);
        this.dir = dir;
        this.childFirst = childFirst;
    }

    @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
        Path file = dir.resolve(name.replace('.', '/') + ".class");
        try {
            byte[] bytes = Files.readAllBytes(file);
            return defineClass(name, bytes, 0, bytes.length);
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        }
    }

    /** Child-first for application classes (like Tomcat's web-app loader), but java.* always goes to the parent. */
    @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        if (!childFirst || name.startsWith("java.")) return super.loadClass(name, resolve);
        synchronized (getClassLoadingLock(name)) {
            Class<?> c = findLoadedClass(name);
            if (c == null) {
                try { c = findClass(name); } catch (ClassNotFoundException e) { c = super.loadClass(name, false); }
            }
            if (resolve) resolveClass(c);
            return c;
        }
    }

    static void compile(Path dir, String className, String source) throws IOException {
        Path src = dir.resolve(className + ".java");
        Files.writeString(src, source);
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        int rc = javac.run(null, null, null, "-d", dir.toString(), src.toString());
        if (rc != 0) throw new IllegalStateException("compilation failed");
    }

    static String pluginSource(String version) {
        return "public class Plugin implements java.util.function.Supplier<String> {"
                + " public String get() { return \"plugin " + version + "\"; } }";
    }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("plugins");
        try {
            compile(dir, "Plugin", pluginSource("v1"));
            ClassLoader app = MyClassLoader.class.getClassLoader();

            Check.section("1. Class identity = name + defining loader");
            MyClassLoader l1 = new MyClassLoader(dir, app, false), l2 = new MyClassLoader(dir, app, false);
            Class<?> p1 = l1.loadClass("Plugin"), p2 = l2.loadClass("Plugin");
            Check.eq("same name", p1.getName().equals(p2.getName()), true);
            Check.eq("but different Class objects", p1 == p2, false);
            Object instance1 = p1.getDeclaredConstructor().newInstance();
            Check.throwsEx("casting a loader-1 instance to the loader-2 class", ClassCastException.class, () -> p2.cast(instance1));
            Check.eq("shared interface from the parent works across loaders", ((Supplier<String>) instance1).get(), "plugin v1");
            Check.eq("defining loader", p1.getClassLoader() == l1, true);
            Check.eq("loading again from the same loader returns the cached class", l1.loadClass("Plugin") == p1, true);

            Check.section("2. Delegation");
            Check.eq("String comes from the bootstrap loader (null)", l1.loadClass("java.lang.String").getClassLoader(), null);
            Check.eq("java.sql.Date comes from the platform loader", java.sql.Date.class.getClassLoader() == ClassLoader.getPlatformClassLoader(), true);
            Check.eq("this class comes from the application loader", MyClassLoader.class.getClassLoader() == ClassLoader.getSystemClassLoader(), true);
            Check.throwsEx("unknown class", ClassNotFoundException.class, () -> l1.loadClass("does.not.Exist"));

            Check.section("3. Hot reload: compile v2, load with a NEW loader");
            compile(dir, "Plugin", pluginSource("v2"));
            Supplier<String> v2 = (Supplier<String>) new MyClassLoader(dir, app, true).loadClass("Plugin").getDeclaredConstructor().newInstance();
            Check.eq("new loader sees v2", v2.get(), "plugin v2");
            Check.eq("old instance still runs v1 code", ((Supplier<String>) instance1).get(), "plugin v1");

            Check.section("4. Unloading: a class goes when its loader is unreachable");
            WeakReference<ClassLoader> loaderRef = loadAndForget(dir, app);
            for (int i = 0; i < 20 && loaderRef.get() != null; i++) { System.gc(); Thread.sleep(20); }
            Check.eq("loader (and its Plugin class) collected", loaderRef.get(), null);

            Check.section("5. Class.forName initialises, loadClass doesn't");
            compile(dir, "Noisy", "public class Noisy { public static boolean INIT; static { INIT = true; System.out.println(\"    Noisy <clinit> ran\"); } }");
            MyClassLoader l3 = new MyClassLoader(dir, app, false);
            Class<?> noisy = l3.loadClass("Noisy");
            System.out.println("    loadClass done (no <clinit> yet)");
            Class.forName("Noisy", true, l3);
            Check.eq("initialised by Class.forName", noisy.getField("INIT").getBoolean(null), true);
        } finally {
            try (Stream<Path> s = Files.walk(dir)) { s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        }
        Check.summary();
    }

    private static WeakReference<ClassLoader> loadAndForget(Path dir, ClassLoader parent) throws Exception {
        MyClassLoader temp = new MyClassLoader(dir, parent, false);
        temp.loadClass("Plugin").getDeclaredConstructor().newInstance();
        return new WeakReference<>(temp);
    }
}
