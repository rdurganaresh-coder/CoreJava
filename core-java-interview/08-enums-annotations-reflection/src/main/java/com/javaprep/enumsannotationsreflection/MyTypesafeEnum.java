package com.javaprep.enumsannotationsreflection;

import com.javaprep.common.Check;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamException;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * How enums were hand-written before Java 5 (the "typesafe enum pattern"), and everything the
 * {@code enum} keyword now does for you: private constructor, fixed instances, ordinal, name, values(),
 * valueOf(), compareTo, and readResolve() to keep singletons through serialization.
 * The version without readResolve shows the bug it prevents.
 */
public final class MyTypesafeEnum implements Comparable<MyTypesafeEnum>, Serializable {
    @Serial private static final long serialVersionUID = 1L;
    private static final List<MyTypesafeEnum> VALUES = new ArrayList<>();
    private static int nextOrdinal;

    public static final MyTypesafeEnum RED = new MyTypesafeEnum("RED");
    public static final MyTypesafeEnum GREEN = new MyTypesafeEnum("GREEN");
    public static final MyTypesafeEnum BLUE = new MyTypesafeEnum("BLUE");

    private final String name;
    private final int ordinal;

    private MyTypesafeEnum(String name) {              // private: no other instances can exist
        this.name = name;
        this.ordinal = nextOrdinal++;
        VALUES.add(this);
    }

    public String name() { return name; }
    public int ordinal() { return ordinal; }
    public static List<MyTypesafeEnum> values() { return Collections.unmodifiableList(VALUES); }

    public static MyTypesafeEnum valueOf(String name) {
        for (MyTypesafeEnum e : VALUES) if (e.name.equals(name)) return e;
        throw new IllegalArgumentException("No constant " + name);
    }

    @Override public int compareTo(MyTypesafeEnum o) { return Integer.compare(ordinal, o.ordinal); }
    @Override public String toString() { return name; }
    // equals/hashCode deliberately NOT overridden: identity is correct because instances are unique

    /** Without this, deserialization would create a SECOND "RED". */
    @Serial private Object readResolve() throws ObjectStreamException { return VALUES.get(ordinal); }

    /** The same pattern WITHOUT readResolve, to show the bug. */
    static final class BrokenColor implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        static final BrokenColor RED = new BrokenColor("RED");
        final String name;
        private BrokenColor(String n) { name = n; }
    }

    @SuppressWarnings("unchecked")
    static <T> T roundTrip(T o) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(b)) { out.writeObject(o); }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(b.toByteArray()))) { return (T) in.readObject(); }
    }

    public static void main(String[] args) throws Exception {
        Check.section("Typesafe enum pattern (pre-Java 5)");
        Check.eq("values()", values().toString(), "[RED, GREEN, BLUE]");
        Check.eq("GREEN.ordinal()", GREEN.ordinal(), 1);
        Check.eq("valueOf(\"BLUE\") == BLUE", valueOf("BLUE") == BLUE, true);
        Check.eq("compareTo by ordinal", RED.compareTo(BLUE) < 0, true);
        Check.throwsEx("valueOf(\"PINK\")", IllegalArgumentException.class, () -> valueOf("PINK"));
        Check.eq("with readResolve: deserialized RED == RED", roundTrip(RED) == RED, true);
        Check.eq("without readResolve: deserialized RED == RED", roundTrip(BrokenColor.RED) == BrokenColor.RED, false);
        System.out.println("    → the enum keyword gives all of this (and reflection protection) automatically.");
        Check.summary();
    }
}
