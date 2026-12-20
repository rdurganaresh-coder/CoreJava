package com.javaprep.designpatterns;

import com.javaprep.common.Check;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serial;
import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Singleton (five variants + reflection/serialization attacks), Builder, Factory Method, Abstract Factory, Prototype. */
public class CreationalPatterns {

    // ======================================================== Singleton variants
    static final class Eager { static final Eager INSTANCE = new Eager(); private Eager() { } }

    static final class LazySynchronized {
        private static LazySynchronized instance;
        private LazySynchronized() { }
        static synchronized LazySynchronized get() { if (instance == null) instance = new LazySynchronized(); return instance; }
    }

    static final class DoubleChecked {
        private static volatile DoubleChecked instance;              // volatile is REQUIRED
        static int constructions;
        private DoubleChecked() { constructions++; }
        static DoubleChecked get() {
            DoubleChecked local = instance;                          // one volatile read on the fast path
            if (local == null) {
                synchronized (DoubleChecked.class) {
                    local = instance;
                    if (local == null) instance = local = new DoubleChecked();
                }
            }
            return local;
        }
    }

    static final class Holder {
        private Holder() { }
        private static final class Lazy { static final Holder INSTANCE = new Holder(); }
        static Holder get() { return Lazy.INSTANCE; }
    }

    enum EnumSingleton { INSTANCE; int value = 1; }

    /** A naive singleton broken by reflection and serialization... */
    static final class Naive implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        static final Naive INSTANCE = new Naive();
        private Naive() { }
    }

    /** ...and one defended against both. */
    static final class Defended implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        private static boolean created;
        static final Defended INSTANCE = new Defended();
        private Defended() {
            synchronized (Defended.class) {
                if (created) throw new IllegalStateException("singleton already created");
                created = true;
            }
        }
        @Serial private Object readResolve() { return INSTANCE; }
    }

    // ======================================================== Builder
    public static final class HttpCall {
        private final String url, method;
        private final Map<String, String> headers;
        private final int timeoutSeconds;
        private final String body;

        private HttpCall(Builder b) {
            this.url = b.url; this.method = b.method; this.headers = Map.copyOf(b.headers);
            this.timeoutSeconds = b.timeoutSeconds; this.body = b.body;
        }
        public static Builder to(String url) { return new Builder(url); }              // required parameter up front
        @Override public String toString() { return method + " " + url + " headers=" + new java.util.TreeMap<>(headers) + " timeout=" + timeoutSeconds + (body == null ? "" : " body=" + body); }

        public static final class Builder {
            private final String url;
            private String method = "GET";
            private final Map<String, String> headers = new java.util.HashMap<>();
            private int timeoutSeconds = 30;
            private String body;
            private Builder(String url) { this.url = java.util.Objects.requireNonNull(url); }
            public Builder post(String body) { this.method = "POST"; this.body = body; return this; }
            public Builder header(String k, String v) { headers.put(k, v); return this; }
            public Builder timeout(int seconds) { this.timeoutSeconds = seconds; return this; }
            public HttpCall build() {                                                   // validate the whole object once
                if (timeoutSeconds <= 0) throw new IllegalStateException("timeout must be positive");
                if (method.equals("POST") && body == null) throw new IllegalStateException("POST needs a body");
                return new HttpCall(this);
            }
        }
    }

    // ======================================================== Factory Method + registry
    sealed interface Notification permits Email, Sms, Push { String send(String msg); }
    record Email(String to) implements Notification { public String send(String m) { return "email to " + to + ": " + m; } }
    record Sms(String to) implements Notification { public String send(String m) { return "sms to " + to + ": " + m; } }
    record Push(String to) implements Notification { public String send(String m) { return "push to " + to + ": " + m; } }

    static final class NotificationFactory {
        private static final Map<String, java.util.function.Function<String, Notification>> REGISTRY = Map.of(
                "email", Email::new, "sms", Sms::new, "push", Push::new);                // open/closed: add an entry, not an if
        static Notification create(String channel, String to) {
            var ctor = REGISTRY.get(channel);
            if (ctor == null) throw new IllegalArgumentException("unknown channel " + channel);
            return ctor.apply(to);
        }
    }

    // ======================================================== Abstract Factory
    interface Button { String render(); }
    interface Checkbox { String render(); }
    interface UiFactory { Button button(); Checkbox checkbox(); }
    static final class LightTheme implements UiFactory {
        public Button button() { return () -> "[light button]"; }
        public Checkbox checkbox() { return () -> "[light checkbox]"; }
    }
    static final class DarkTheme implements UiFactory {
        public Button button() { return () -> "[dark button]"; }
        public Checkbox checkbox() { return () -> "[dark checkbox]"; }
    }
    static String renderScreen(UiFactory f) { return f.button().render() + f.checkbox().render(); }   // client never names a concrete class

    // ======================================================== Prototype (copy constructor)
    static final class Document {
        final String title;
        final List<String> pages;
        Document(String title, List<String> pages) { this.title = title; this.pages = new ArrayList<>(pages); }
        Document(Document prototype) { this(prototype.title, prototype.pages); }      // deep enough: Strings are immutable
    }

    @SuppressWarnings("unchecked")
    static <T> T roundTrip(T o) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(b)) { out.writeObject(o); }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(b.toByteArray()))) { return (T) in.readObject(); }
    }

    static <T> long distinctInstancesUnderRace(Supplier<T> getter) throws InterruptedException {
        Set<Object> seen = ConcurrentHashMap.newKeySet();
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch go = new CountDownLatch(1);
        for (int i = 0; i < 64; i++) pool.submit(() -> { go.await(); seen.add(getter.get()); return null; });
        go.countDown();
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);
        return seen.stream().map(System::identityHashCode).distinct().count();
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. Singleton variants under a 64-thread race");
        Check.eq("eager", distinctInstancesUnderRace(() -> Eager.INSTANCE), 1L);
        Check.eq("lazy synchronized", distinctInstancesUnderRace(LazySynchronized::get), 1L);
        Check.eq("double-checked locking (volatile)", distinctInstancesUnderRace(DoubleChecked::get), 1L);
        Check.eq("...constructed exactly once", DoubleChecked.constructions, 1);
        Check.eq("holder class", distinctInstancesUnderRace(Holder::get), 1L);
        Check.eq("enum", distinctInstancesUnderRace(() -> EnumSingleton.INSTANCE), 1L);

        Check.section("2. Attacks");
        Constructor<Naive> naiveCtor = Naive.class.getDeclaredConstructor();
        naiveCtor.setAccessible(true);
        Check.eq("reflection creates a second Naive", naiveCtor.newInstance() != Naive.INSTANCE, true);
        Check.eq("serialization creates a second Naive", roundTrip(Naive.INSTANCE) != Naive.INSTANCE, true);
        Constructor<Defended> defCtor = Defended.class.getDeclaredConstructor();
        defCtor.setAccessible(true);
        Check.throwsEx("reflection blocked by the constructor guard", InvocationTargetException.class, defCtor::newInstance);
        Check.eq("readResolve keeps the instance through serialization", roundTrip(Defended.INSTANCE) == Defended.INSTANCE, true);
        Check.eq("enum: serialization-safe by design", roundTrip(EnumSingleton.INSTANCE) == EnumSingleton.INSTANCE, true);

        Check.section("3. Builder");
        HttpCall call = HttpCall.to("https://api.example.com/orders").header("Accept", "json").post("{\"id\":1}").timeout(5).build();
        Check.eq("built object", call.toString(), "POST https://api.example.com/orders headers={Accept=json} timeout=5 body={\"id\":1}");
        Check.throwsEx("build() validates invariants", IllegalStateException.class, () -> HttpCall.to("x").timeout(0).build());
        Check.throwsEx("required parameter enforced", NullPointerException.class, () -> HttpCall.to(null));

        Check.section("4. Factory method with a registry");
        Check.eq("create(\"sms\")", NotificationFactory.create("sms", "+91-98").send("hi"), "sms to +91-98: hi");
        Check.throwsEx("unknown channel", IllegalArgumentException.class, () -> NotificationFactory.create("fax", "x"));

        Check.section("5. Abstract factory");
        Check.eq("light family", renderScreen(new LightTheme()), "[light button][light checkbox]");
        Check.eq("dark family", renderScreen(new DarkTheme()), "[dark button][dark checkbox]");

        Check.section("6. Prototype via copy constructor");
        Document original = new Document("spec", List.of("p1"));
        Document copy = new Document(original);
        copy.pages.add("p2");
        Check.eq("copy is independent", original.pages + " vs " + copy.pages, "[p1] vs [p1, p2]");
        Check.eq("JDK flyweight/static factory: List.of is shared when empty", List.of() == Collections.emptyList() || List.of() == List.of(), true);
        Check.summary();
    }
}
