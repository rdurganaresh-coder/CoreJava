package com.javaprep.oop;

import com.javaprep.common.Check;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/** Shallow vs deep copy, compared across: assignment, clone(), copy constructor, serialization round trip. */
public class DeepCopyStrategies {

    static class Address implements Serializable, Cloneable {
        String city;
        Address(String city) { this.city = city; }
        Address(Address other) { this(other.city); }                 // copy constructor
        @Override protected Address clone() throws CloneNotSupportedException { return (Address) super.clone(); }
    }

    static class Person implements Serializable, Cloneable {
        String name;
        Address address;
        List<String> phones = new ArrayList<>();
        Person(String name, Address address) { this.name = name; this.address = address; }

        Person(Person other) {                                        // DEEP copy constructor
            this.name = other.name;                                   // String is immutable: sharing is fine
            this.address = new Address(other.address);
            this.phones = new ArrayList<>(other.phones);
        }

        Person shallowClone() throws CloneNotSupportedException { return (Person) super.clone(); }

        Person deepClone() throws CloneNotSupportedException {
            Person p = (Person) super.clone();
            p.address = address.clone();
            p.phones = new ArrayList<>(phones);
            return p;
        }

        @SuppressWarnings("unchecked")
        static <T extends Serializable> T serialCopy(T obj) throws Exception {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(obj); }
            try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) { return (T) in.readObject(); }
        }
    }

    static String mutateAndReport(Person original, Person copy) {
        copy.address.city = "CHANGED";
        copy.phones.add("999");
        boolean addressShared = original.address.city.equals("CHANGED");
        boolean phonesShared = original.phones.contains("999");
        original.address.city = "Pune";                               // reset for the next strategy
        original.phones.remove("999");
        return "address shared=" + addressShared + ", phones shared=" + phonesShared;
    }

    public static void main(String[] args) throws Exception {
        Person ravi = new Person("Ravi", new Address("Pune"));
        ravi.phones.add("111");

        Check.section("Which strategies share nested objects?");
        Check.eq("assignment (same object)", mutateAndReport(ravi, ravi), "address shared=true, phones shared=true");
        Check.eq("shallow clone()", mutateAndReport(ravi, ravi.shallowClone()), "address shared=true, phones shared=true");
        Check.eq("deep clone()", mutateAndReport(ravi, ravi.deepClone()), "address shared=false, phones shared=false");
        Check.eq("copy constructor (preferred)", mutateAndReport(ravi, new Person(ravi)), "address shared=false, phones shared=false");
        Check.eq("serialization round trip", mutateAndReport(ravi, Person.serialCopy(ravi)), "address shared=false, phones shared=false");

        Check.section("Cost: serialization is far slower");
        long t0 = System.nanoTime();
        for (int i = 0; i < 2_000; i++) new Person(ravi);
        long ctor = System.nanoTime() - t0;
        t0 = System.nanoTime();
        for (int i = 0; i < 2_000; i++) Person.serialCopy(ravi);
        long serial = System.nanoTime() - t0;
        Check.show("2,000 copies: copy constructor vs serialization (µs)", ctor / 1000 + " vs " + serial / 1000);
        Check.that("serialization copy is slower", serial > ctor);
        Check.summary();
    }
}
