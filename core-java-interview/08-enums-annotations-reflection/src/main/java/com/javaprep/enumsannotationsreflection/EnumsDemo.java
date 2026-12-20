package com.javaprep.enumsannotationsreflection;

import com.javaprep.common.Check;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.Constructor;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Enum internals, constant-specific bodies, lookup maps, EnumSet/EnumMap, strategy enum, enum singleton. */
public class EnumsDemo {

    enum Planet {
        MERCURY(3.303e+23, 2.4397e6), EARTH(5.976e+24, 6.37814e6), JUPITER(1.9e+27, 7.1492e7);
        private static final double G = 6.67300E-11;
        private final double mass, radius;
        Planet(double mass, double radius) { this.mass = mass; this.radius = radius; }
        double surfaceGravity() { return G * mass / (radius * radius); }
    }

    enum Operation {
        PLUS("+") { int apply(int a, int b) { return a + b; } },
        MINUS("-") { int apply(int a, int b) { return a - b; } },
        TIMES("*") { int apply(int a, int b) { return a * b; } };
        private final String symbol;
        Operation(String symbol) { this.symbol = symbol; }
        abstract int apply(int a, int b);
        private static final Map<String, Operation> BY_SYMBOL =
                Arrays.stream(values()).collect(Collectors.toUnmodifiableMap(o -> o.symbol, o -> o));
        static Optional<Operation> fromSymbol(String s) { return Optional.ofNullable(BY_SYMBOL.get(s)); }
        @Override public String toString() { return symbol; }
    }

    /** Strategy enum (Effective Java item 34): pay policy is chosen per constant, no switch. */
    enum PayrollDay {
        MONDAY(PayType.WEEKDAY), TUESDAY(PayType.WEEKDAY), SATURDAY(PayType.WEEKEND), SUNDAY(PayType.WEEKEND);
        private final PayType payType;
        PayrollDay(PayType p) { payType = p; }
        int pay(int minutes, int ratePerMinute) { return payType.pay(minutes, ratePerMinute); }
        private enum PayType {
            WEEKDAY { int overtime(int mins, int rate) { return mins <= 480 ? 0 : (mins - 480) * rate / 2; } },
            WEEKEND { int overtime(int mins, int rate) { return mins * rate / 2; } };
            abstract int overtime(int mins, int rate);
            int pay(int mins, int rate) { return mins * rate + overtime(mins, rate); }
        }
    }

    enum Style { BOLD, ITALIC, UNDERLINE, STRIKETHROUGH }

    enum Registry {
        INSTANCE;
        private int hits;
        int hit() { return ++hits; }
    }

    @SuppressWarnings("unchecked")
    static <T> T roundTrip(T o) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(b)) { out.writeObject(o); }
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(b.toByteArray()))) { return (T) in.readObject(); }
    }

    public static void main(String[] args) throws Exception {
        Check.section("1. Enum basics");
        Check.eq("name() / ordinal()", Planet.EARTH.name() + "/" + Planet.EARTH.ordinal(), "EARTH/1");
        Check.eq("compareTo uses ordinal", Planet.MERCURY.compareTo(Planet.JUPITER), -2);
        Check.eq("valueOf(\"EARTH\") == EARTH", Planet.valueOf("EARTH") == Planet.EARTH, true);
        Check.throwsEx("valueOf(\"PLUTO\")", IllegalArgumentException.class, () -> Planet.valueOf("PLUTO"));
        Check.throwsEx("valueOf(null)", NullPointerException.class, () -> Planet.valueOf(null));
        Check.eq("values() returns a NEW array each time", Planet.values() != Planet.values(), true);
        Check.eq("Earth gravity ≈ 9.8", Math.round(Planet.EARTH.surfaceGravity() * 10) / 10.0, 9.8);
        Check.eq("Planet's superclass", Planet.class.getSuperclass().getSimpleName(), "Enum");

        Check.section("2. Constant-specific bodies are anonymous subclasses");
        Check.eq("PLUS.apply(2, 3)", Operation.PLUS.apply(2, 3), 5);
        Check.eq("fromSymbol(\"*\")", Operation.fromSymbol("*").map(o -> o.apply(4, 5)).orElse(-1), 20);
        Check.eq("fromSymbol(\"%\")", Operation.fromSymbol("%"), Optional.empty());
        Check.eq("PLUS.getClass() == Operation.class?", Operation.PLUS.getClass() == Operation.class, false);
        Check.eq("PLUS.getDeclaringClass() == Operation.class", Operation.PLUS.getDeclaringClass() == Operation.class, true);
        Check.eq("toString overridden, name() is not", Operation.MINUS + " vs " + Operation.MINUS.name(), "- vs MINUS");

        Check.section("3. Strategy enum");
        Check.eq("MONDAY 540 min @ 2", PayrollDay.MONDAY.pay(540, 2), 1140);
        Check.eq("SUNDAY 100 min @ 2", PayrollDay.SUNDAY.pay(100, 2), 300);

        Check.section("4. EnumSet (bit vector) and EnumMap (ordinal-indexed array)");
        EnumSet<Style> styles = EnumSet.of(Style.BOLD, Style.UNDERLINE);
        Check.eq("EnumSet.of(BOLD, UNDERLINE)", styles.toString(), "[BOLD, UNDERLINE]");
        Check.eq("complementOf", EnumSet.complementOf(styles).toString(), "[ITALIC, STRIKETHROUGH]");
        Check.eq("range(ITALIC, STRIKETHROUGH)", EnumSet.range(Style.ITALIC, Style.STRIKETHROUGH).size(), 3);
        Check.eq("implementation class for ≤ 64 constants", styles.getClass().getSimpleName(), "RegularEnumSet");
        EnumMap<Planet, String> notes = new EnumMap<>(Planet.class);
        notes.put(Planet.JUPITER, "big");
        notes.put(Planet.MERCURY, "hot");
        Check.eq("EnumMap iterates in declaration order", notes.keySet().toString(), "[MERCURY, JUPITER]");
        Check.throwsEx("EnumMap rejects null keys", NullPointerException.class, () -> notes.put(null, "x"));

        Check.section("5. Switch on enum");
        String kind = switch (Planet.JUPITER) {
            case MERCURY, EARTH -> "rocky";
            case JUPITER -> "gas giant";
        };
        Check.eq("exhaustive switch expression", kind, "gas giant");

        Check.section("6. Singleton guarantees");
        Check.eq("Registry.INSTANCE.hit() twice", Registry.INSTANCE.hit() + Registry.INSTANCE.hit(), 3);
        Check.eq("serialization keeps identity", roundTrip(Registry.INSTANCE) == Registry.INSTANCE, true);
        Constructor<?> ctor = Registry.class.getDeclaredConstructors()[0];
        ctor.setAccessible(true);
        Check.throwsEx("reflection can't create enum instances", IllegalArgumentException.class, () -> ctor.newInstance("X", 1));
        Check.summary();
    }
}
