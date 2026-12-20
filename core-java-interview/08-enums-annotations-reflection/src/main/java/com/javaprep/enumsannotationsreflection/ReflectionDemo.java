package com.javaprep.enumsannotationsreflection;

import com.javaprep.common.Check;

import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;

/** Annotations (retention, inheritance, repeatable), the reflection API, private access, method handles, proxies. */
public class ReflectionDemo {

    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.TYPE) @Inherited
    @interface Audited { String value() default "all"; }

    @Retention(RetentionPolicy.CLASS) @Target(ElementType.TYPE)
    @interface ClassOnly { }

    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD) @Repeatable(Roles.class)
    @interface Role { String value(); }

    @Retention(RetentionPolicy.RUNTIME) @Target(ElementType.METHOD)
    @interface Roles { Role[] value(); }

    @Audited("payments") @ClassOnly
    static class BaseService {
        private String secret = "s3cr3t";
        private static int created;
        public BaseService() { created++; }
        private String hidden(int n) { return "hidden-" + n; }
        @Role("admin") @Role("auditor") public void approve() { }
        public void fail() { throw new IllegalStateException("boom"); }
    }

    static class PaymentService extends BaseService { public String pay(String to, int amount) { return to + ":" + amount; } }

    record Point(int x, int y) { }

    interface Greeter { String greet(String name); }

    public static void main(String[] args) throws Throwable {
        Check.section("1. Annotations at run time");
        Check.eq("@Audited on BaseService", BaseService.class.getAnnotation(Audited.class).value(), "payments");
        Check.eq("@Inherited makes it visible on the subclass", PaymentService.class.isAnnotationPresent(Audited.class), true);
        Check.eq("...but it's not DECLARED there", PaymentService.class.getDeclaredAnnotation(Audited.class), null);
        Check.eq("RetentionPolicy.CLASS is invisible to reflection", BaseService.class.getAnnotation(ClassOnly.class), null);
        Method approve = BaseService.class.getMethod("approve");
        Check.eq("@Repeatable: getAnnotationsByType", Arrays.stream(approve.getAnnotationsByType(Role.class)).map(Role::value).toList(), List.of("admin", "auditor"));
        Check.eq("...stored inside the container annotation", approve.getAnnotation(Roles.class).value().length, 2);
        Check.that("an annotation instance is a dynamic proxy", Proxy.isProxyClass(approve.getAnnotation(Roles.class).getClass()));

        Check.section("2. Inspecting a class");
        Class<?> c = Class.forName("com.javaprep.enumsannotationsreflection.ReflectionDemo$PaymentService");
        Check.eq("getSimpleName / getSuperclass", c.getSimpleName() + " extends " + c.getSuperclass().getSimpleName(), "PaymentService extends BaseService");
        Check.eq("getDeclaredMethods() — only this class", Arrays.stream(c.getDeclaredMethods()).map(Method::getName).toList(), List.of("pay"));
        Check.that("getMethods() — public incl. inherited (approve, fail, toString...)", Arrays.stream(c.getMethods()).anyMatch(m -> m.getName().equals("approve")));
        Check.eq("record components of Point", Arrays.stream(Point.class.getRecordComponents()).map(RecordComponent::getName).toList(), List.of("x", "y"));
        Check.eq("Point.isRecord()", Point.class.isRecord(), true);
        Check.eq("modifiers of BaseService.created", Modifier.toString(BaseService.class.getDeclaredField("created").getModifiers()), "private static");

        Check.section("3. Creating, reading private state, invoking");
        Constructor<PaymentService> ctor = PaymentService.class.getDeclaredConstructor();
        PaymentService svc = ctor.newInstance();
        Check.eq("invoke pay(\"anu\", 5)", c.getMethod("pay", String.class, int.class).invoke(svc, "anu", 5), "anu:5");
        Field secret = BaseService.class.getDeclaredField("secret");
        secret.setAccessible(true);
        Check.eq("read private field", secret.get(svc), "s3cr3t");
        secret.set(svc, "changed");
        Check.eq("write private field", secret.get(svc), "changed");
        Method hidden = BaseService.class.getDeclaredMethod("hidden", int.class);
        hidden.setAccessible(true);
        Check.eq("call private method", hidden.invoke(svc, 7), "hidden-7");
        try { BaseService.class.getMethod("fail").invoke(svc); }
        catch (InvocationTargetException e) { Check.eq("InvocationTargetException wraps the real exception", e.getCause().getMessage(), "boom"); }
        Field strValue = String.class.getDeclaredField("value");
        Check.throwsEx("setAccessible on java.lang.String internals (module not opened)", java.lang.reflect.InaccessibleObjectException.class, () -> { strValue.setAccessible(true); return null; });

        Check.section("4. Method handles");
        MethodHandle concat = MethodHandles.lookup().findVirtual(String.class, "concat", MethodType.methodType(String.class, String.class));
        Check.eq("invokeExact(\"a\", \"b\")", (String) concat.invokeExact("a", "b"), "ab");
        MethodHandle privateHidden = MethodHandles.privateLookupIn(BaseService.class, MethodHandles.lookup())
                .findVirtual(BaseService.class, "hidden", MethodType.methodType(String.class, int.class));
        Check.eq("private method via privateLookupIn", (String) privateHidden.invoke(svc, 3), "hidden-3");
        MethodHandle bound = concat.bindTo("Hello, ");
        Check.eq("bindTo (partial application)", (String) bound.invoke("World"), "Hello, World");

        Check.section("5. Dynamic proxy");
        Greeter real = name -> "Hi " + name;
        StringBuilder log = new StringBuilder();
        Greeter proxy = (Greeter) Proxy.newProxyInstance(Greeter.class.getClassLoader(), new Class<?>[]{Greeter.class},
                (p, method, a) -> {
                    log.append("before ").append(method.getName()).append(';');
                    Object r = method.invoke(real, a);
                    log.append("after;");
                    return r;
                });
        Check.eq("proxy.greet(\"Ravi\")", proxy.greet("Ravi"), "Hi Ravi");
        Check.eq("handler ran around the call", log.toString(), "before greet;after;");
        Check.that("proxy class name", proxy.getClass().getSimpleName().startsWith("$Proxy"));
        Check.summary();
    }
}
