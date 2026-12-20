package com.javaprep.enumsannotationsreflection;

import com.javaprep.common.Check;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mini Spring AOP with JDK dynamic proxies: {@code @Timed}, {@code @Retry(times)}, {@code @Cached}.
 * Also demonstrates the famous SELF-INVOCATION pitfall: a call from inside the target object bypasses the proxy,
 * exactly why {@code @Transactional} on a method called via {@code this.method()} does nothing in Spring.
 */
public final class MyAopProxy {

    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) public @interface Timed { }
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) public @interface Retry { int times() default 3; }
    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) public @interface Cached { }

    public static final List<String> EVENTS = new ArrayList<>();

    @SuppressWarnings("unchecked")
    public static <T> T wrap(T target, Class<T> iface) {
        Map<String, Object> cache = new ConcurrentHashMap<>();
        InvocationHandler handler = (proxy, method, args) -> {
            // annotations live on the implementation's method, not the interface's
            Method impl = target.getClass().getMethod(method.getName(), method.getParameterTypes());
            if (impl.isAnnotationPresent(Cached.class)) {
                String key = method.getName() + Arrays.deepToString(args);
                if (cache.containsKey(key)) { EVENTS.add("cache hit " + key); return cache.get(key); }
                Object r = invokeWithAdvice(target, impl, args);
                cache.put(key, r);
                return r;
            }
            return invokeWithAdvice(target, impl, args);
        };
        return (T) Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface}, handler);
    }

    private static Object invokeWithAdvice(Object target, Method m, Object[] args) throws Throwable {
        int attempts = m.isAnnotationPresent(Retry.class) ? m.getAnnotation(Retry.class).times() : 1;
        long t0 = System.nanoTime();
        try {
            for (int attempt = 1; ; attempt++) {
                try {
                    return m.invoke(target, args);
                } catch (InvocationTargetException e) {           // unwrap to the real exception
                    if (attempt >= attempts) throw e.getCause();
                    EVENTS.add("retry " + m.getName() + " after: " + e.getCause().getMessage());
                }
            }
        } finally {
            if (m.isAnnotationPresent(Timed.class)) EVENTS.add("timed " + m.getName() + " " + ((System.nanoTime() - t0) >= 0 ? "ok" : ""));
        }
    }

    // ---------------------------------------------------------------- sample service
    public interface PriceService {
        int price(String sku);
        int flakyStock(String sku);
        int report();
        int expensive(int n);
    }

    public static final class PriceServiceImpl implements PriceService {
        int failuresLeft = 2;
        int expensiveCalls;
        @Timed public int price(String sku) { return sku.length() * 10; }
        @Retry(times = 3) public int flakyStock(String sku) {
            if (failuresLeft-- > 0) throw new IllegalStateException("timeout #" + (2 - failuresLeft));
            return 42;
        }
        public int report() { return price("abc") + 1; }                    // SELF-INVOCATION: this.price(), not proxy.price()
        @Cached public int expensive(int n) { expensiveCalls++; return n * n; }
    }

    public static void main(String[] args) {
        Check.section("Mini AOP with dynamic proxies");
        PriceServiceImpl target = new PriceServiceImpl();
        PriceService svc = wrap(target, PriceService.class);

        EVENTS.clear();
        Check.eq("@Timed price(\"abcd\")", svc.price("abcd"), 40);
        Check.eq("timing advice ran", EVENTS, List.of("timed price ok"));

        EVENTS.clear();
        Check.eq("@Retry(times=3) succeeds on attempt 3", svc.flakyStock("x"), 42);
        Check.eq("two retries recorded", EVENTS, List.of("retry flakyStock after: timeout #1", "retry flakyStock after: timeout #2"));
        PriceServiceImpl alwaysFails = new PriceServiceImpl();
        alwaysFails.failuresLeft = 10;
        Check.throwsEx("retries exhausted → real exception, unwrapped", IllegalStateException.class, () -> wrap(alwaysFails, PriceService.class).flakyStock("x"));

        EVENTS.clear();
        svc.expensive(9);
        svc.expensive(9);
        svc.expensive(3);
        Check.eq("@Cached: target called once per distinct argument", target.expensiveCalls, 2);
        Check.eq("cache hit event", EVENTS, List.of("cache hit expensive[9]"));

        EVENTS.clear();
        svc.report();
        Check.eq("self-invocation: report() calls this.price() → NO timing advice", EVENTS, List.of());
        Check.summary();
    }
}
