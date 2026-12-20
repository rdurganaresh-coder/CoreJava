package com.javaprep.ionioserialization;

import com.javaprep.common.Check;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Externalizable;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.InvalidObjectException;
import java.io.NotSerializableException;
import java.io.ObjectInput;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutput;
import java.io.ObjectOutputStream;
import java.io.ObjectStreamClass;
import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** transient/static, constructors on read, shared references and cycles, custom hooks, singletons, Externalizable, records, filters. */
public class SerializationDemo {

    static final List<String> LOG = new ArrayList<>();

    static class Base {                                   // NOT serializable
        String baseField = "set-by-base-ctor";
        Base() { LOG.add("Base() no-arg constructor ran"); }
    }

    static class User extends Base implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        static int instances = 0;
        String name;
        transient String password = "init";
        transient int counter = 5;
        User(String name, String password) { this.name = name; this.password = password; instances++; LOG.add("User() constructor ran"); }
    }

    static class Node implements Serializable {
        String id; Node next; Node(String id) { this.id = id; }
    }

    static class Secret implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        String user;
        transient String pin;
        Secret(String user, String pin) { this.user = user; this.pin = pin; }
        @Serial private void writeObject(ObjectOutputStream out) throws IOException {
            out.defaultWriteObject();
            out.writeUTF(new StringBuilder(pin).reverse().toString());    // "encrypt"
        }
        @Serial private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
            in.defaultReadObject();
            pin = new StringBuilder(in.readUTF()).reverse().toString();
            if (user == null || user.isBlank()) throw new InvalidObjectException("user required");   // re-validate
        }
    }

    static final class Config implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        static final Config INSTANCE = new Config();
        private Config() { }
        @Serial private Object readResolve() { return INSTANCE; }
    }

    static final class NaiveSingleton implements Serializable {
        @Serial private static final long serialVersionUID = 1L;
        static final NaiveSingleton INSTANCE = new NaiveSingleton();
        private NaiveSingleton() { }
    }

    public static class Point3D implements Externalizable {
        int x, y, z;
        public Point3D() { LOG.add("Point3D public no-arg constructor ran"); }   // required, and IS called
        Point3D(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
        @Override public void writeExternal(ObjectOutput out) throws IOException { out.writeInt(x); out.writeInt(y); out.writeInt(z); }
        @Override public void readExternal(ObjectInput in) throws IOException { x = in.readInt(); y = in.readInt(); z = in.readInt(); }
    }

    record Range(int lo, int hi) implements Serializable {
        Range { if (lo > hi) throw new IllegalArgumentException("lo > hi"); LOG.add("Range canonical constructor ran"); }
    }

    static class HasThread implements Serializable { Thread t = new Thread(); }

    static byte[] write(Object o) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(b)) { out.writeObject(o); }
        return b.toByteArray();
    }

    @SuppressWarnings("unchecked")
    static <T> T read(byte[] bytes) throws IOException, ClassNotFoundException {
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes))) { return (T) in.readObject(); }
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. transient, static, and which constructor runs");
        User u = new User("ravi", "s3cret");
        u.baseField = "changed-before-write";
        byte[] bytes = write(u);
        LOG.clear();
        User back = read(bytes);
        Check.eq("name restored", back.name, "ravi");
        Check.eq("transient String → null (not \"init\")", back.password, null);
        Check.eq("transient int → 0 (not 5)", back.counter, 0);
        Check.eq("constructors run on read", LOG, List.of("Base() no-arg constructor ran"));
        Check.eq("non-serializable superclass field re-initialised by its constructor", back.baseField, "set-by-base-ctor");
        Check.eq("static field untouched by serialization", User.instances, 1);

        Check.section("2. Shared references and cycles");
        Node a = new Node("a"), b = new Node("b");
        a.next = b;
        b.next = a;                                             // cycle
        Node a2 = read(write(a));
        Check.eq("cycle restored: a2.next.next == a2", a2.next.next == a2, true);
        List<Node> pair = List.of(b, b);
        List<Node> pair2 = read(write(new ArrayList<>(pair)));
        Check.eq("shared reference stays shared", pair2.get(0) == pair2.get(1), true);

        Check.section("3. Custom writeObject/readObject");
        Secret s2 = read(write(new Secret("anu", "1234")));
        Check.eq("transient pin restored by custom hooks", s2.pin, "1234");
        Check.throwsEx("readObject re-validates invariants", InvalidObjectException.class, () -> read(write(new Secret(" ", "0"))));

        Check.section("4. Singletons");
        Check.eq("with readResolve: same instance", read(write(Config.INSTANCE)) == Config.INSTANCE, true);
        Check.eq("without readResolve: a SECOND instance", read(write(NaiveSingleton.INSTANCE)) == NaiveSingleton.INSTANCE, false);

        Check.section("5. Externalizable and records");
        LOG.clear();
        Point3D p = read(write(new Point3D(1, 2, 3)));
        Check.eq("Externalizable fields", p.x + "," + p.y + "," + p.z, "1,2,3");
        Check.eq("its public no-arg constructor IS called", LOG, List.of("Point3D public no-arg constructor ran"));
        byte[] rangeBytes = write(new Range(1, 5));
        LOG.clear();
        Range r = read(rangeBytes);
        Check.eq("record deserialized through the canonical constructor", LOG, List.of("Range canonical constructor ran"));
        Check.eq("record value", r, new Range(1, 5));

        Check.section("6. Failures");
        Check.throwsEx("field of a non-serializable type", NotSerializableException.class, () -> write(new HasThread()));
        Check.eq("computed serialVersionUID exists even when not declared", ObjectStreamClass.lookup(Node.class).getSerialVersionUID() != 0, true);

        Check.section("7. Deserialization filters (JEP 290)");
        byte[] setBytes = write(new HashSet<>(Set.of("x")));
        ObjectInputFilter onlyStrings = ObjectInputFilter.Config.createFilter("java.lang.String;!*");
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(setBytes))) {
            in.setObjectInputFilter(onlyStrings);
            Check.throwsEx("filter rejects HashSet", InvalidClassException.class, in::readObject);
        }
        ObjectInputFilter depthLimit = ObjectInputFilter.Config.createFilter("maxdepth=3");
        Node chain = new Node("0");
        Node cur = chain;
        for (int i = 1; i < 10; i++) { cur.next = new Node("" + i); cur = cur.next; }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(write(chain)))) {
            in.setObjectInputFilter(depthLimit);
            Check.throwsEx("maxdepth=3 rejects a 10-deep chain", InvalidClassException.class, in::readObject);
        }
        Check.summary();
    }
}
