package com.javaprep.languagebasics;

import com.javaprep.common.Check;

import java.math.BigDecimal;
import java.util.ArrayList;

/** Every claim in notes/02-Data-Types-Operators.md, executed. */
public class PrimitivesOperatorsDemo {

    static void reassign(StringBuilder sb) { sb.append("!"); sb = new StringBuilder("new"); }

    public static void main(String[] args) {
        Check.section("1. Ranges and literals");
        Check.eq("Byte.MIN/MAX", Byte.MIN_VALUE + ".." + Byte.MAX_VALUE, "-128..127");
        Check.eq("Character.MAX_VALUE as int", (int) Character.MAX_VALUE, 65535);
        Check.eq("octal 010", 010, 8);
        Check.eq("binary 0b1010 + hex 0x1F", 0b1010 + 0x1F, 41);
        Check.eq("underscores 1_000_000", 1_000_000, 1000000);
        Check.eq("Double.MIN_VALUE is the smallest POSITIVE double", Double.MIN_VALUE > 0, true);

        Check.section("2. Pass-by-value (of references)");
        StringBuilder s = new StringBuilder("hi");
        reassign(s);
        Check.eq("mutation visible, reassignment not", s.toString(), "hi!");

        Check.section("3. Conversions");
        Check.eq("(float) 16_777_217 loses precision", (float) 16_777_217, 1.6777216E7f);
        Check.eq("(byte) 200", (byte) 200, (byte) -56);
        Check.eq("(int) 3.99", (int) 3.99, 3);
        Check.eq("(int) -3.99 truncates toward zero", (int) -3.99, -3);
        Check.eq("(int) Double.NaN", (int) Double.NaN, 0);
        Check.eq("(int) 1e20 saturates", (int) 1e20, Integer.MAX_VALUE);
        byte b = 10;
        b += 300;                                          // implicit cast: b = (byte)(b + 300)
        Check.eq("byte b=10; b += 300 (compound assignment casts)", b, (byte) 54);
        char c = 'A' + 1;
        Check.eq("char c = 'A' + 1 (constant expression)", c, 'B');
        Check.eq("'a' + 'b' is int", 'a' + 'b', 195);
        Check.eq("\"\" + 'a' + 'b'", "" + 'a' + 'b', "ab");
        Check.eq("1 + 2 + \"3\" + 4 + 5", 1 + 2 + "3" + 4 + 5, "3345");

        Check.section("4. Overflow and integer arithmetic");
        Check.eq("Integer.MAX_VALUE + 1", Integer.MAX_VALUE + 1, Integer.MIN_VALUE);
        Check.throwsEx("Math.addExact overflow", ArithmeticException.class, () -> Math.addExact(Integer.MAX_VALUE, 1));
        Check.eq("Math.abs(Integer.MIN_VALUE)", Math.abs(Integer.MIN_VALUE), Integer.MIN_VALUE);
        Check.eq("-7 / 2", -7 / 2, -3);
        Check.eq("-7 % 2 (sign of dividend)", -7 % 2, -1);
        Check.eq("Math.floorDiv(-7, 2)", Math.floorDiv(-7, 2), -4);
        Check.eq("Math.floorMod(-7, 2)", Math.floorMod(-7, 2), 1);
        Check.throwsEx("1 / 0", ArithmeticException.class, () -> { int zero = 0; return 1 / zero; });
        Check.eq("1.0 / 0", 1.0 / 0, Double.POSITIVE_INFINITY);
        Check.that("0.0 / 0 is NaN", Double.isNaN(0.0 / 0));
        long wrong = 24 * 60 * 60 * 1000 * 1000;
        long right = 24L * 60 * 60 * 1000 * 1000;
        Check.eq("24*60*60*1000*1000 (int overflow)", wrong, 500654080L);
        Check.eq("24L*60*60*1000*1000", right, 86_400_000_000L);
        int lo = 2_000_000_000, hi = 2_100_000_000;
        Check.eq("(lo + hi) / 2 overflows", (lo + hi) / 2, -97_483_648);
        Check.eq("(lo + hi) >>> 1 is correct", (lo + hi) >>> 1, 2_050_000_000);

        Check.section("5. Floating point");
        Check.eq("0.1 + 0.2", 0.1 + 0.2, 0.30000000000000004);
        Check.eq("0.1 + 0.2 == 0.3", 0.1 + 0.2 == 0.3, false);
        Check.eq("BigDecimal(\"0.1\") + (\"0.2\")", new BigDecimal("0.1").add(new BigDecimal("0.2")), new BigDecimal("0.3"));
        Check.that("new BigDecimal(0.1) is NOT 0.1", !new BigDecimal(0.1).toString().equals("0.1"));
        Check.eq("NaN == NaN", Double.NaN == Double.NaN, false);
        Check.eq("Double.valueOf(NaN).equals(NaN)", Double.valueOf(Double.NaN).equals(Double.NaN), true);
        Check.eq("0.0 == -0.0", 0.0 == -0.0, true);
        Check.eq("Double.valueOf(0.0).equals(-0.0)", Double.valueOf(0.0).equals(-0.0), false);
        Check.eq("Math.round(-2.5)", Math.round(-2.5), -2L);
        Check.eq("Math.round(2.5)", Math.round(2.5), 3L);
        Check.eq("Math.rint(2.5) (half-even)", Math.rint(2.5), 2.0);
        Check.eq("0.1f == 0.1", 0.1f == 0.1, false);

        Check.section("6. Evaluation order");
        int i = 1;
        i = i++ + ++i;
        Check.eq("i = 1; i = i++ + ++i", i, 4);
        int j = 5;
        j = j++;
        Check.eq("j = 5; j = j++", j, 5);
        int[] arr = {0, 0};
        int k = 0;
        arr[k] = k = 1;
        Check.eq("arr[k] = k = 1 (index evaluated first)", arr, new int[]{1, 0});
        Check.eq("10 >> 1 + 1 (+ binds tighter)", 10 >> 1 + 1, 2);

        Check.section("7. Bitwise and shifts");
        Check.eq("5 & 3, 5 | 3, 5 ^ 3, ~5", (5 & 3) + "," + (5 | 3) + "," + (5 ^ 3) + "," + (~5), "1,7,6,-6");
        Check.eq("-16 >> 2", -16 >> 2, -4);
        Check.eq("-16 >>> 2", -16 >>> 2, 1073741820);
        Check.eq("1 << 33 (distance masked to 33 & 31)", 1 << 33, 2);
        Check.eq("1L << 33", 1L << 33, 8589934592L);
        int n = 64;
        Check.eq("power of two test: n & (n - 1)", n > 0 && (n & (n - 1)) == 0, true);
        Check.eq("12 & -12 isolates lowest set bit", 12 & -12, 4);
        int[] nums = {4, 7, 2, 7, 4};
        int unique = 0;
        for (int x : nums) unique ^= x;
        Check.eq("XOR finds the unique element", unique, 2);
        Check.eq("Integer.bitCount(255)", Integer.bitCount(255), 8);

        Check.section("8. Short-circuit");
        String str = null;
        Check.eq("str != null && str.length() > 0", str != null && str.length() > 0, false);
        Check.throwsEx("str != null & str.length() > 0 (no short-circuit)", NullPointerException.class,
                () -> str != null & str.length() > 0);

        Check.section("9. var");
        var list = new ArrayList<String>();
        var diamond = new ArrayList<>();
        list.add("x");
        diamond.add(42);                                    // ArrayList<Object>
        Check.eq("var list type", list.getClass().getSimpleName(), "ArrayList");
        int var = 5;                                        // 'var' is not a keyword
        Check.eq("int var = 5 compiles", var, 5);

        Check.section("10. Arrays");
        Object[] objects = new String[2];
        Check.throwsEx("covariant arrays: Object[] o = new String[2]; o[0] = 1", ArrayStoreException.class, () -> objects[0] = 1);
        int[] a1, a2;                                       // both arrays
        int a3[], a4;                                       // array and int
        a4 = 7;
        Check.eq("int a3[], a4 → a4 is an int", a4, 7);
        int[][] jagged = new int[3][];
        jagged[0] = new int[]{1};
        jagged[1] = new int[]{1, 2};
        Check.eq("jagged row lengths", jagged[0].length + "," + jagged[1].length + "," + jagged[2], "1,2,null");
        Check.summary();
    }
}
