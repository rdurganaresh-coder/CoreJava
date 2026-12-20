package com.javaprep.enumsannotationsreflection;

import com.javaprep.common.Check;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A mini Spring-style IoC container built on reflection:
 * <ul>
 *   <li>{@code @Component} classes registered (explicitly here; Spring scans the class path)</li>
 *   <li>constructor injection (the single constructor, or the one annotated {@code @Inject})</li>
 *   <li>field injection with {@code @Inject}</li>
 *   <li>interface → implementation resolution, with an error on ambiguity</li>
 *   <li>singleton and prototype scopes</li>
 *   <li>{@code @PostConstruct}-style init callbacks</li>
 *   <li>circular dependency detection with the dependency path in the message</li>
 * </ul>
 */
public final class MyDIContainer {

    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE)
    public @interface Component { boolean prototype() default false; }

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD, ElementType.CONSTRUCTOR})
    public @interface Inject { }

    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
    public @interface Init { }

    private final Set<Class<?>> components = new LinkedHashSet<>();
    private final Map<Class<?>, Object> singletons = new HashMap<>();
    private final Deque<Class<?>> creating = new ArrayDeque<>();

    public MyDIContainer register(Class<?>... types) {
        for (Class<?> t : types) {
            if (!t.isAnnotationPresent(Component.class)) throw new IllegalArgumentException(t.getSimpleName() + " is not a @Component");
            components.add(t);
        }
        return this;
    }

    public <T> T get(Class<T> type) {
        Class<?> impl = resolve(type);
        boolean prototype = impl.getAnnotation(Component.class).prototype();
        if (!prototype && singletons.containsKey(impl)) return type.cast(singletons.get(impl));
        if (creating.contains(impl)) {
            List<String> path = new ArrayList<>();
            creating.descendingIterator().forEachRemaining(k -> path.add(k.getSimpleName()));
            path.add(impl.getSimpleName());
            throw new IllegalStateException("circular dependency: " + String.join(" -> ", path));
        }
        creating.push(impl);
        try {
            Object instance = construct(impl);
            if (!prototype) singletons.put(impl, instance);   // register before field injection (allows field cycles, like Spring)
            injectFields(instance);
            runInit(instance);
            return type.cast(instance);
        } finally {
            creating.pop();
        }
    }

    private Class<?> resolve(Class<?> type) {
        List<Class<?>> candidates = components.stream().filter(type::isAssignableFrom).toList();
        if (candidates.isEmpty()) throw new IllegalStateException("no component for " + type.getSimpleName());
        if (candidates.size() > 1) throw new IllegalStateException("ambiguous: " + type.getSimpleName() + " has "
                + candidates.stream().map(Class::getSimpleName).toList());
        return candidates.get(0);
    }

    private Object construct(Class<?> impl) {
        Constructor<?>[] ctors = impl.getDeclaredConstructors();
        Constructor<?> ctor = ctors.length == 1 ? ctors[0] : java.util.Arrays.stream(ctors)
                .filter(c -> c.isAnnotationPresent(Inject.class)).findFirst()
                .orElseThrow(() -> new IllegalStateException(impl.getSimpleName() + ": several constructors, none marked @Inject"));
        Object[] args = java.util.Arrays.stream(ctor.getParameterTypes()).map(this::get).toArray();
        try {
            ctor.setAccessible(true);
            return ctor.newInstance(args);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot create " + impl.getSimpleName(), e);
        }
    }

    private void injectFields(Object instance) {
        for (Class<?> k = instance.getClass(); k != Object.class; k = k.getSuperclass()) {
            for (Field f : k.getDeclaredFields()) {
                if (!f.isAnnotationPresent(Inject.class)) continue;
                try { f.setAccessible(true); f.set(instance, get(f.getType())); }
                catch (IllegalAccessException e) { throw new IllegalStateException(e); }
            }
        }
    }

    private void runInit(Object instance) {
        for (Method m : instance.getClass().getDeclaredMethods()) {
            if (!m.isAnnotationPresent(Init.class)) continue;
            try { m.setAccessible(true); m.invoke(instance); }
            catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        }
    }

    // ------------------------------------------------------------------ sample application
    interface Repository { String find(int id); }
    interface Notifier { String send(String msg); }

    @Component static class InMemoryRepository implements Repository {
        public String find(int id) { return "user" + id; }
    }
    @Component static class EmailNotifier implements Notifier {
        public String send(String msg) { return "email:" + msg; }
    }
    @Component static class UserService {
        private final Repository repo;                         // constructor injection (preferred: final, testable)
        @Inject private Notifier notifier;                     // field injection
        boolean initialised;
        UserService(Repository repo) { this.repo = repo; }
        @Init void init() { initialised = true; }
        String welcome(int id) { return notifier.send("welcome " + repo.find(id)); }
    }
    @Component(prototype = true) static class RequestContext { }

    @Component static class A { A(B b) { } }
    @Component static class B { B(C c) { } }
    @Component static class C { C(A a) { } }

    @Component static class SmsNotifier implements Notifier { public String send(String m) { return "sms:" + m; } }

    public static void main(String[] args) {
        Check.section("Mini DI container");
        MyDIContainer ctx = new MyDIContainer().register(InMemoryRepository.class, EmailNotifier.class, UserService.class, RequestContext.class);
        UserService svc = ctx.get(UserService.class);
        Check.eq("constructor + field injection", svc.welcome(7), "email:welcome user7");
        Check.eq("@Init callback ran", svc.initialised, true);
        Check.eq("singleton scope: same instance", ctx.get(UserService.class) == svc, true);
        Check.eq("interface resolves to its single implementation", ctx.get(Repository.class) == ctx.get(InMemoryRepository.class), true);
        Check.eq("prototype scope: new instance each time", ctx.get(RequestContext.class) != ctx.get(RequestContext.class), true);

        MyDIContainer cyclic = new MyDIContainer().register(A.class, B.class, C.class);
        try { cyclic.get(A.class); } catch (IllegalStateException e) {
            Check.eq("circular constructor dependency detected", e.getMessage(), "circular dependency: A -> B -> C -> A");
        }
        MyDIContainer ambiguous = new MyDIContainer().register(EmailNotifier.class, SmsNotifier.class);
        Check.throwsEx("two implementations of Notifier → ambiguous", IllegalStateException.class, () -> ambiguous.get(Notifier.class));
        Check.throwsEx("registering a non-@Component", IllegalArgumentException.class, () -> new MyDIContainer().register(String.class));
        Check.summary();
    }
}
