package com.javaprep.strings;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A mutable character buffer with the same growth policy as java.lang.AbstractStringBuilder:
 * default capacity 16; when full, newCapacity = old * 2 + 2, or the required size if larger.
 * Also shows why building strings with += in a loop is O(n²).
 */
public final class MyStringBuilder implements CharSequence {
    private char[] value;
    private int count;
    private final List<Integer> growthTrace = new ArrayList<>();

    public MyStringBuilder() { this(16); }

    public MyStringBuilder(int capacity) { value = new char[capacity]; }

    public MyStringBuilder(String s) { this(s.length() + 16); append(s); }

    private void ensureCapacityInternal(int minimum) {
        if (minimum > value.length) {
            int newCapacity = Math.max(value.length * 2 + 2, minimum);
            value = Arrays.copyOf(value, newCapacity);
            growthTrace.add(newCapacity);
        }
    }

    public MyStringBuilder append(String s) {
        if (s == null) s = "null";                            // same as StringBuilder
        ensureCapacityInternal(count + s.length());
        s.getChars(0, s.length(), value, count);
        count += s.length();
        return this;                                          // fluent: return this
    }

    public MyStringBuilder append(char c) {
        ensureCapacityInternal(count + 1);
        value[count++] = c;
        return this;
    }

    public MyStringBuilder append(int i) { return append(Integer.toString(i)); }

    public MyStringBuilder append(Object o) { return append(String.valueOf(o)); }

    public MyStringBuilder insert(int offset, String s) {
        if (offset < 0 || offset > count) throw new StringIndexOutOfBoundsException(offset);
        ensureCapacityInternal(count + s.length());
        System.arraycopy(value, offset, value, offset + s.length(), count - offset);   // shift right
        s.getChars(0, s.length(), value, offset);
        count += s.length();
        return this;
    }

    public MyStringBuilder delete(int start, int end) {
        if (end > count) end = count;
        if (start < 0 || start > end) throw new StringIndexOutOfBoundsException(start);
        System.arraycopy(value, end, value, start, count - end);                       // shift left
        count -= end - start;
        return this;
    }

    public MyStringBuilder reverse() {
        for (int i = 0, j = count - 1; i < j; i++, j--) { char t = value[i]; value[i] = value[j]; value[j] = t; }
        // fix surrogate pairs that are now low-high instead of high-low (what StringBuilder.reverse does)
        for (int i = 0; i < count - 1; i++) {
            if (Character.isLowSurrogate(value[i]) && Character.isHighSurrogate(value[i + 1])) {
                char t = value[i]; value[i] = value[i + 1]; value[i + 1] = t; i++;
            }
        }
        return this;
    }

    public void setLength(int len) {
        ensureCapacityInternal(len);
        if (len > count) Arrays.fill(value, count, len, '\0');
        count = len;
    }

    public int capacity() { return value.length; }

    public List<Integer> growthTrace() { return growthTrace; }

    @Override public int length() { return count; }

    @Override public char charAt(int i) {
        if (i < 0 || i >= count) throw new StringIndexOutOfBoundsException(i);
        return value[i];
    }

    @Override public CharSequence subSequence(int s, int e) { return new String(value, s, e - s); }

    @Override public String toString() { return new String(value, 0, count); }      // copies

    public static void main(String[] args) {
        Check.section("MyStringBuilder: growth policy identical to StringBuilder");
        MyStringBuilder mine = new MyStringBuilder();
        StringBuilder jdk = new StringBuilder();
        List<Integer> jdkCaps = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            mine.append('x');
            int before = jdk.capacity();
            jdk.append('x');
            if (jdk.capacity() != before) jdkCaps.add(jdk.capacity());
        }
        Check.eq("capacity growth trace (16 → 34 → 70 → 142 → 286)", mine.growthTrace(), jdkCaps);

        MyStringBuilder ops = new MyStringBuilder("Hello");
        ops.append(' ').append(42).append((Object) null).insert(0, ">> ").delete(0, 3);
        StringBuilder ref = new StringBuilder("Hello").append(' ').append(42).append((Object) null).insert(0, ">> ").delete(0, 3);
        Check.eq("append/insert/delete match StringBuilder", ops.toString(), ref.toString());
        Check.eq("reverse with an emoji keeps the surrogate pair", new MyStringBuilder("a😀b").reverse().toString(), new StringBuilder("a😀b").reverse().toString());
        ops.setLength(5);
        Check.eq("setLength(5)", ops.toString(), "Hello");

        Check.section("Why += in a loop is slow: characters copied");
        int n = 2_000;
        long copiedByConcat = 0;
        String s = "";
        for (int i = 0; i < n; i++) { copiedByConcat += s.length() + 1; s += "x"; }   // each += copies the whole string
        MyStringBuilder fast = new MyStringBuilder();
        for (int i = 0; i < n; i++) fast.append('x');
        long copiedByBuilder = n + fast.growthTrace().stream().mapToLong(c -> (c - 2) / 2).sum();   // appends + regrowth copies
        Check.show("chars copied with += (≈ n²/2)", String.format("%,d", copiedByConcat));
        Check.show("chars copied with a builder (≈ 2n)", String.format("%,d", copiedByBuilder));
        Check.that("builder copies far fewer characters", copiedByBuilder * 100 < copiedByConcat);
        Check.summary();
    }
}
