package com.javaprep.wrappersnumbers;

import com.javaprep.common.Check;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Autoboxing, caches and every boxing trap, plus BigInteger/BigDecimal behaviour. */
public class WrappersDemo {

    public static void main(String[] args) {
        Check.section("1. Caches");
        Integer a = 127, b = 127, c = 128, d = 128;
        Check.eq("Integer 127 == 127", a == b, true);
        Check.eq("Integer 128 == 128", c == d, false);
        Check.eq("128 equals 128", c.equals(d), true);
        Long l1 = 127L, l2 = 127L, l3 = 128L, l4 = 128L;
        Check.eq("Long 127 == 127 / 128 == 128", (l1 == l2) + " / " + (l3 == l4), "true / false");
        Character ch1 = 'a', ch2 = 'a';
        Check.eq("Character 'a' == 'a' (cached 0..127)", ch1 == ch2, true);
        Double d1 = 1.0, d2 = 1.0;
        Check.eq("Double 1.0 == 1.0 (no cache)", d1 == d2, false);
        Check.eq("Boolean.valueOf(true) == Boolean.TRUE", Boolean.valueOf(true) == Boolean.TRUE, true);

        Check.section("2. NPE on unboxing");
        Map<String, Integer> counts = new HashMap<>();
        Check.throwsEx("int c = map.get(\"missing\")", NullPointerException.class, () -> { int v = counts.get("missing"); return v; });
        Integer nothing = null;
        Check.throwsEx("nothing == 0", NullPointerException.class, () -> nothing == 0);
        Check.throwsEx("Integer r = true ? nothing : 0 (ternary unboxes)", NullPointerException.class, () -> {
            Integer r = true ? nothing : 0;
            return r;
        });
        Integer safe = true ? nothing : Integer.valueOf(0);
        Check.eq("Integer r = true ? nothing : Integer.valueOf(0)", safe, null);
        Check.eq("map.getOrDefault avoids it", counts.getOrDefault("missing", 0), 0);

        Check.section("3. == and equals across types");
        Integer big = 1000;
        int prim = 1000;
        Long bigL = 1000L;
        Check.eq("Integer 1000 == int 1000 (unboxed)", big == prim, true);
        Check.eq("Long.equals(1000) — 1000 boxes to Integer", bigL.equals(1000), false);
        Check.eq("Long.equals(1000L)", bigL.equals(1000L), true);
        Set<Long> longs = new HashSet<>(List.of(1L, 2L));
        Check.eq("Set<Long>.contains(1)", longs.contains(1), false);
        Check.eq("bigL == 1000 (unboxed + widened)", bigL == 1000, true);

        Check.section("4. Overloading and boxing: List.remove");
        List<Integer> list = new ArrayList<>(List.of(5, 6, 7));
        list.remove(1);
        Check.eq("remove(1) → index", list, List.of(5, 7));
        list.remove((Integer) 7);
        Check.eq("remove((Integer) 7) → value", list, List.of(5));

        Check.section("5. Comparator overflow");
        java.util.Comparator<Integer> broken = (x, y) -> x - y;
        Check.eq("(x, y) -> x - y on MIN_VALUE vs 1 says MIN > 1", broken.compare(Integer.MIN_VALUE, 1) > 0, true);
        Check.eq("Integer.compare(MIN_VALUE, 1)", Integer.compare(Integer.MIN_VALUE, 1), -1);

        Check.section("6. Boxing cost");
        long t0 = System.nanoTime();
        Long boxedSum = 0L;
        for (long i = 0; i < 2_000_000; i++) boxedSum += i;
        long boxed = System.nanoTime() - t0;
        t0 = System.nanoTime();
        long primSum = 0;
        for (long i = 0; i < 2_000_000; i++) primSum += i;
        long primitive = System.nanoTime() - t0;
        Check.eq("same result", boxedSum.longValue(), primSum);
        Check.show("Long sum vs long sum (µs)", boxed / 1000 + " vs " + primitive / 1000);

        Check.section("7. Parsing and utility methods");
        Check.eq("Integer.parseInt(\"ff\", 16)", Integer.parseInt("ff", 16), 255);
        Check.eq("Integer.decode(\"0x1F\")", Integer.decode("0x1F"), 31);
        Check.throwsEx("Integer.parseInt(\"12a\")", NumberFormatException.class, () -> Integer.parseInt("12a"));
        Check.eq("Integer.toBinaryString(10)", Integer.toBinaryString(10), "1010");
        Check.eq("Integer.toHexString(-1)", Integer.toHexString(-1), "ffffffff");
        Check.eq("Integer.toUnsignedLong(-1)", Integer.toUnsignedLong(-1), 4294967295L);
        Check.eq("Integer.reverse(1) == MIN_VALUE", Integer.reverse(1), Integer.MIN_VALUE);
        Check.eq("Long.hashCode(1L << 32)", Long.hashCode(1L << 32), 1);
        Check.eq("Boolean.hashCode(true) / (false)", Boolean.hashCode(true) + "/" + Boolean.hashCode(false), "1231/1237");
        Check.eq("Character.getNumericValue('7')", Character.getNumericValue('7'), 7);
        Check.eq("Character.isLetterOrDigit('_')", Character.isLetterOrDigit('_'), false);
        Check.eq("Double.compare(0.0, -0.0)", Double.compare(0.0, -0.0), 1);

        Check.section("8. BigDecimal");
        Check.eq("new BigDecimal(\"0.1\").add(\"0.2\")", new BigDecimal("0.1").add(new BigDecimal("0.2")).toString(), "0.3");
        Check.eq("BigDecimal.valueOf(0.1)", BigDecimal.valueOf(0.1).toString(), "0.1");
        Check.eq("new BigDecimal(0.1) (exact binary value)", new BigDecimal(0.1).toString().startsWith("0.1000000000000000055511"), true);
        Check.eq("2.0 equals 2.00 (scale differs)", new BigDecimal("2.0").equals(new BigDecimal("2.00")), false);
        Check.eq("2.0 compareTo 2.00", new BigDecimal("2.0").compareTo(new BigDecimal("2.00")), 0);
        Check.eq("TreeSet treats them as one", new TreeSet<>(List.of(new BigDecimal("2.0"), new BigDecimal("2.00"))).size(), 1);
        Check.throwsEx("1 / 3 without a scale", ArithmeticException.class, () -> BigDecimal.ONE.divide(BigDecimal.valueOf(3)));
        Check.eq("1 / 3 with scale 4, HALF_EVEN", BigDecimal.ONE.divide(BigDecimal.valueOf(3), 4, RoundingMode.HALF_EVEN).toString(), "0.3333");
        Check.eq("HALF_EVEN 2.5 → 2, 3.5 → 4", new BigDecimal("2.5").setScale(0, RoundingMode.HALF_EVEN) + "," + new BigDecimal("3.5").setScale(0, RoundingMode.HALF_EVEN), "2,4");
        Check.eq("HALF_UP 2.5 → 3", new BigDecimal("2.5").setScale(0, RoundingMode.HALF_UP).toString(), "3");
        Check.eq("MathContext(3) on 1234.5", new BigDecimal("1234.5").round(new MathContext(3)).toPlainString(), "1230");
        Check.eq("stripTrailingZeros", new BigDecimal("1.500").stripTrailingZeros().toPlainString(), "1.5");

        Check.section("9. BigInteger");
        BigInteger fact = BigInteger.ONE;
        for (int i = 2; i <= 30; i++) fact = fact.multiply(BigInteger.valueOf(i));
        Check.eq("30!", fact.toString(), "265252859812191058636308480000000");
        Check.eq("2^100 bit length", BigInteger.TWO.pow(100).bitLength(), 101);
        Check.eq("modPow(3, 200, 1000)", BigInteger.valueOf(3).modPow(BigInteger.valueOf(200), BigInteger.valueOf(1000)).intValue(), 1);
        Check.eq("isProbablePrime(97)", BigInteger.valueOf(97).isProbablePrime(20), true);
        Check.summary();
    }
}
