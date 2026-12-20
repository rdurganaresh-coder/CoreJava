package com.javaprep.enumsannotationsreflection;

import com.javaprep.common.Check;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A mini Jackson: serialises any object graph to JSON with reflection.
 * Handles null, strings (with escaping), numbers, booleans, enums, arrays, collections, maps, Optional,
 * records (via record components), plain classes (via fields, skipping static/transient),
 * {@code @JsonIgnore}, {@code @JsonName}, and detects cycles instead of overflowing the stack.
 */
public final class MyJsonSerializer {

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
    public @interface JsonIgnore { }

    @Retention(RetentionPolicy.RUNTIME) @Target({ElementType.FIELD, ElementType.RECORD_COMPONENT})
    public @interface JsonName { String value(); }

    private final Map<Object, Boolean> inProgress = new IdentityHashMap<>();

    public static String toJson(Object o) { return new MyJsonSerializer().write(o); }

    private String write(Object o) {
        if (o == null) return "null";
        if (o instanceof String s) return quote(s);
        if (o instanceof Character c) return quote(c.toString());
        if (o instanceof Number || o instanceof Boolean) return o.toString();
        if (o instanceof Enum<?> e) return quote(e.name());
        if (o instanceof Optional<?> opt) return opt.map(this::write).orElse("null");
        if (inProgress.put(o, Boolean.TRUE) != null) throw new IllegalStateException("cycle detected at " + o.getClass().getSimpleName());
        try {
            if (o.getClass().isArray()) {
                List<String> parts = new ArrayList<>();
                for (int i = 0; i < java.lang.reflect.Array.getLength(o); i++) parts.add(write(java.lang.reflect.Array.get(o, i)));
                return "[" + String.join(",", parts) + "]";
            }
            if (o instanceof Collection<?> c) return "[" + String.join(",", c.stream().map(this::write).toList()) + "]";
            if (o instanceof Map<?, ?> m) {
                List<String> parts = new ArrayList<>();
                m.forEach((k, v) -> parts.add(quote(String.valueOf(k)) + ":" + write(v)));
                return "{" + String.join(",", parts) + "}";
            }
            return "{" + String.join(",", properties(o).entrySet().stream().map(e -> quote(e.getKey()) + ":" + write(e.getValue())).toList()) + "}";
        } finally {
            inProgress.remove(o);
        }
    }

    private static Map<String, Object> properties(Object o) {
        Map<String, Object> props = new LinkedHashMap<>();
        try {
            if (o.getClass().isRecord()) {
                for (RecordComponent rc : o.getClass().getRecordComponents()) {
                    if (rc.isAnnotationPresent(JsonIgnore.class)) continue;
                    JsonName n = rc.getAnnotation(JsonName.class);
                    rc.getAccessor().setAccessible(true);
                    props.put(n != null ? n.value() : rc.getName(), rc.getAccessor().invoke(o));
                }
                return props;
            }
            List<Class<?>> hierarchy = new ArrayList<>();
            for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass()) hierarchy.add(0, k);
            for (Class<?> k : hierarchy) {
                for (Field f : k.getDeclaredFields()) {
                    int mod = f.getModifiers();
                    if (Modifier.isStatic(mod) || Modifier.isTransient(mod) || f.isSynthetic() || f.isAnnotationPresent(JsonIgnore.class)) continue;
                    f.setAccessible(true);
                    JsonName n = f.getAnnotation(JsonName.class);
                    props.put(n != null ? n.value() : f.getName(), f.get(o));
                }
            }
            return props;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\t' -> sb.append("\\t");
                default -> { if (c < 0x20) sb.append(String.format("\\u%04x", (int) c)); else sb.append(c); }
            }
        }
        return sb.append('"').toString();
    }

    // ------------------------------------------------------------------ samples
    enum Status { ACTIVE, BLOCKED }
    record Address(String city, @JsonName("zip") String postalCode) { }
    static class Entity { long id = 1; }
    static class User extends Entity {
        String name = "Ravi \"RK\"";
        int[] scores = {90, 85};
        List<Address> addresses = List.of(new Address("Pune", "411001"));
        Map<String, Status> roles = new LinkedHashMap<>(Map.of("admin", Status.ACTIVE));
        Optional<String> nickname = Optional.empty();
        @JsonIgnore String password = "secret";
        transient String session = "tmp";
        static int instances = 99;
    }
    static class Node { String name; Node next; Node(String n) { name = n; } }

    public static void main(String[] args) {
        Check.section("Mini JSON serializer");
        Check.eq("primitives and null", toJson(List.of(1, 2.5, true, "x")) + toJson(null), "[1,2.5,true,\"x\"]null");
        Check.eq("record with @JsonName", toJson(new Address("Pune", "411001")), "{\"city\":\"Pune\",\"zip\":\"411001\"}");
        Check.eq("class hierarchy, escaping, arrays, maps, enums, Optional, @JsonIgnore, transient, static",
                toJson(new User()),
                "{\"id\":1,\"name\":\"Ravi \\\"RK\\\"\",\"scores\":[90,85],\"addresses\":[{\"city\":\"Pune\",\"zip\":\"411001\"}],"
                        + "\"roles\":{\"admin\":\"ACTIVE\"},\"nickname\":null}");
        Node a = new Node("a");
        a.next = new Node("b");
        Check.eq("linked nodes (no cycle)", toJson(a), "{\"name\":\"a\",\"next\":{\"name\":\"b\",\"next\":null}}");
        a.next.next = a;
        Check.throwsEx("cycle a → b → a detected", IllegalStateException.class, () -> toJson(a));
        Check.eq("control characters escaped", toJson("tab\there\nnew"), "\"tab\\there\\nnew\"");
        Check.summary();
    }
}
