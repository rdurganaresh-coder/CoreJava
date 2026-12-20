package com.javaprep.wrappersnumbers;

import com.javaprep.common.Check;

import java.math.BigInteger;
import java.util.Arrays;

/**
 * An immutable arbitrary-precision non-negative-or-negative integer, stored like java.math.BigInteger:
 * sign + magnitude, magnitude as int "digits" in base 10^9 (BigInteger uses base 2^32; base 10^9 keeps toString simple).
 * Implements add, subtract, multiply (schoolbook O(n·m)), compare, equals/hashCode, toString.
 */
public final class MyBigInteger implements Comparable<MyBigInteger> {
    private static final int BASE = 1_000_000_000;
    public static final MyBigInteger ZERO = new MyBigInteger(0, new int[0]);

    private final int signum;          // -1, 0, 1
    private final int[] mag;           // little-endian base-10^9 digits, no leading zeros

    private MyBigInteger(int signum, int[] mag) {
        int len = mag.length;
        while (len > 0 && mag[len - 1] == 0) len--;
        this.mag = len == mag.length ? mag : Arrays.copyOf(mag, len);
        this.signum = len == 0 ? 0 : signum;
    }

    public static MyBigInteger of(String s) {
        int sign = 1, start = 0;
        if (s.startsWith("-")) { sign = -1; start = 1; }
        int digits = s.length() - start;
        int[] mag = new int[(digits + 8) / 9];
        for (int i = 0, end = s.length(); i < mag.length; i++, end -= 9) {
            mag[i] = Integer.parseInt(s.substring(Math.max(start, end - 9), end));
        }
        return new MyBigInteger(sign, mag);
    }

    public static MyBigInteger of(long v) { return of(Long.toString(v)); }

    private static int compareMag(int[] a, int[] b) {
        if (a.length != b.length) return Integer.compare(a.length, b.length);
        for (int i = a.length - 1; i >= 0; i--) if (a[i] != b[i]) return Integer.compare(a[i], b[i]);
        return 0;
    }

    private static int[] addMag(int[] a, int[] b) {
        int[] r = new int[Math.max(a.length, b.length) + 1];
        long carry = 0;
        for (int i = 0; i < r.length; i++) {
            long sum = carry + (i < a.length ? a[i] : 0) + (i < b.length ? b[i] : 0);
            r[i] = (int) (sum % BASE);
            carry = sum / BASE;
        }
        return r;
    }

    /** a - b where |a| >= |b|. */
    private static int[] subMag(int[] a, int[] b) {
        int[] r = new int[a.length];
        long borrow = 0;
        for (int i = 0; i < a.length; i++) {
            long diff = a[i] - borrow - (i < b.length ? b[i] : 0);
            borrow = diff < 0 ? 1 : 0;
            r[i] = (int) (diff < 0 ? diff + BASE : diff);
        }
        return r;
    }

    public MyBigInteger add(MyBigInteger o) {
        if (o.signum == 0) return this;
        if (signum == 0) return o;
        if (signum == o.signum) return new MyBigInteger(signum, addMag(mag, o.mag));
        int cmp = compareMag(mag, o.mag);
        if (cmp == 0) return ZERO;
        return cmp > 0 ? new MyBigInteger(signum, subMag(mag, o.mag)) : new MyBigInteger(o.signum, subMag(o.mag, mag));
    }

    public MyBigInteger negate() { return new MyBigInteger(-signum, mag); }

    public MyBigInteger subtract(MyBigInteger o) { return add(o.negate()); }

    public MyBigInteger multiply(MyBigInteger o) {
        if (signum == 0 || o.signum == 0) return ZERO;
        long[] acc = new long[mag.length + o.mag.length + 1];
        for (int i = 0; i < mag.length; i++) {
            long carry = 0;
            for (int j = 0; j < o.mag.length || carry != 0; j++) {
                long cur = acc[i + j] + carry + (j < o.mag.length ? (long) mag[i] * o.mag[j] : 0);
                acc[i + j] = cur % BASE;
                carry = cur / BASE;
            }
        }
        int[] r = new int[acc.length];
        for (int i = 0; i < acc.length; i++) r[i] = (int) acc[i];
        return new MyBigInteger(signum * o.signum, r);
    }

    @Override public int compareTo(MyBigInteger o) {
        if (signum != o.signum) return Integer.compare(signum, o.signum);
        return signum * compareMag(mag, o.mag);
    }

    @Override public boolean equals(Object o) {
        return o instanceof MyBigInteger b && b.signum == signum && Arrays.equals(b.mag, mag);
    }

    @Override public int hashCode() { return 31 * Arrays.hashCode(mag) + signum; }

    @Override public String toString() {
        if (signum == 0) return "0";
        StringBuilder sb = new StringBuilder(signum < 0 ? "-" : "");
        sb.append(mag[mag.length - 1]);
        for (int i = mag.length - 2; i >= 0; i--) sb.append(String.format("%09d", mag[i]));
        return sb.toString();
    }

    public static void main(String[] args) {
        Check.section("MyBigInteger vs java.math.BigInteger");
        MyBigInteger fact = MyBigInteger.of(1);
        BigInteger ref = BigInteger.ONE;
        for (int i = 2; i <= 50; i++) { fact = fact.multiply(MyBigInteger.of(i)); ref = ref.multiply(BigInteger.valueOf(i)); }
        Check.eq("50! matches", fact.toString(), ref.toString());
        Check.eq("add with carry across base-10^9 limbs", MyBigInteger.of("999999999999999999").add(MyBigInteger.of(1)).toString(), "1000000000000000000");
        Check.eq("subtract to negative", MyBigInteger.of("100").subtract(MyBigInteger.of("1000000000005")).toString(), "-999999999905");
        Check.eq("x - x = 0", MyBigInteger.of("123456789123").subtract(MyBigInteger.of("123456789123")), MyBigInteger.ZERO);
        Check.eq("negative × negative", MyBigInteger.of(-12).multiply(MyBigInteger.of(-12)).toString(), "144");
        Check.eq("compareTo", MyBigInteger.of(-5).compareTo(MyBigInteger.of(3)) < 0, true);
        Check.eq("immutable: original unchanged after add", MyBigInteger.of(7).add(MyBigInteger.of(1)).toString() + " / " + MyBigInteger.of(7), "8 / 7");
        Check.summary();
    }
}
