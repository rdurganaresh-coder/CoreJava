package com.javaprep.wrappersnumbers;

import org.junit.jupiter.api.Test;

import java.math.BigInteger;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MyBigIntegerTest {

    @Test
    void randomArithmeticMatchesJdk() {
        Random r = new Random(42);
        for (int i = 0; i < 3_000; i++) {
            BigInteger a = new BigInteger(r.nextInt(200) + 1, r).multiply(BigInteger.valueOf(r.nextBoolean() ? 1 : -1));
            BigInteger b = new BigInteger(r.nextInt(200) + 1, r).multiply(BigInteger.valueOf(r.nextBoolean() ? 1 : -1));
            MyBigInteger ma = MyBigInteger.of(a.toString()), mb = MyBigInteger.of(b.toString());
            assertEquals(a.add(b).toString(), ma.add(mb).toString());
            assertEquals(a.subtract(b).toString(), ma.subtract(mb).toString());
            assertEquals(a.multiply(b).toString(), ma.multiply(mb).toString());
            assertEquals(Integer.signum(a.compareTo(b)), Integer.signum(ma.compareTo(mb)));
        }
    }

    @Test
    void integerCacheBoundaries() {
        Integer a = 127, b = 127, c = 128, d = 128;
        assertEquals(true, a == b);
        assertEquals(false, c == d);
    }
}
