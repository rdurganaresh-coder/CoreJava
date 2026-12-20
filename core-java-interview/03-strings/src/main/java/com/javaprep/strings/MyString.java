package com.javaprep.strings;

import com.javaprep.common.Check;

import java.util.Arrays;
import java.util.concurrent.ConcurrentHashMap;

/**
 * An immutable string built the way java.lang.String is:
 * <ul>
 *   <li>final class, private final array, defensive copies in and out</li>
 *   <li>COMPACT STRINGS: LATIN1 (1 byte/char) when every char &lt; 256, otherwise UTF16 (2 bytes/char)</li>
 *   <li>cached hash code using s[0]*31^(n-1) + ... + s[n-1], with a flag for "hash really is 0"</li>
 *   <li>an intern pool</li>
 *   <li>every "mutating" operation returns a NEW object</li>
 * </ul>
 */
public final class MyString implements Comparable<MyString>, CharSequence {
    static final byte LATIN1 = 0, UTF16 = 1;
    private static final ConcurrentHashMap<MyString, MyString> POOL = new ConcurrentHashMap<>();

    private final byte[] value;
    private final byte coder;
    private int hash;                 // 0 = not computed yet (benign data race, like String)
    private boolean hashIsZero;

    public MyString(char[] chars) {
        this(chars, 0, chars.length);
    }

    public MyString(char[] chars, int offset, int count) {
        boolean latin1 = true;
        for (int i = offset; i < offset + count; i++) if (chars[i] > 0xFF) { latin1 = false; break; }
        if (latin1) {
            value = new byte[count];
            for (int i = 0; i < count; i++) value[i] = (byte) chars[offset + i];
            coder = LATIN1;
        } else {
            value = new byte[count * 2];
            for (int i = 0; i < count; i++) {
                char c = chars[offset + i];
                value[2 * i] = (byte) (c >> 8);
                value[2 * i + 1] = (byte) c;
            }
            coder = UTF16;
        }
    }

    public static MyString of(String s) { return new MyString(s.toCharArray()); }

    @Override public int length() { return coder == LATIN1 ? value.length : value.length / 2; }

    @Override public char charAt(int i) {
        if (i < 0 || i >= length()) throw new StringIndexOutOfBoundsException("index " + i + ", length " + length());
        return coder == LATIN1 ? (char) (value[i] & 0xFF) : (char) (((value[2 * i] & 0xFF) << 8) | (value[2 * i + 1] & 0xFF));
    }

    public boolean isLatin1() { return coder == LATIN1; }

    public int storageBytes() { return value.length; }

    public char[] toCharArray() {                           // defensive copy OUT
        char[] out = new char[length()];
        for (int i = 0; i < out.length; i++) out[i] = charAt(i);
        return out;
    }

    @Override public MyString subSequence(int start, int end) { return substring(start, end); }

    public MyString substring(int begin, int end) {
        if (begin < 0 || end > length() || begin > end) throw new StringIndexOutOfBoundsException(begin + ".." + end);
        if (begin == 0 && end == length()) return this;     // no copy needed: immutable
        return new MyString(toCharArray(), begin, end - begin);  // copies (since JDK 7u6, no shared array)
    }

    public MyString concat(MyString other) {
        if (other.length() == 0) return this;
        char[] all = Arrays.copyOf(toCharArray(), length() + other.length());
        System.arraycopy(other.toCharArray(), 0, all, length(), other.length());
        return new MyString(all);
    }

    public MyString toUpperCase() {
        char[] c = toCharArray();
        boolean changed = false;
        for (int i = 0; i < c.length; i++) {
            char u = Character.toUpperCase(c[i]);
            if (u != c[i]) { c[i] = u; changed = true; }
        }
        return changed ? new MyString(c) : this;             // returns this when nothing changes, like String
    }

    public int indexOf(char ch) {
        for (int i = 0; i < length(); i++) if (charAt(i) == ch) return i;
        return -1;
    }

    public MyString intern() {
        MyString existing = POOL.putIfAbsent(this, this);
        return existing == null ? this : existing;
    }

    @Override public int hashCode() {
        int h = hash;
        if (h == 0 && !hashIsZero) {
            for (int i = 0; i < length(); i++) h = 31 * h + charAt(i);
            if (h == 0) hashIsZero = true; else hash = h;
        }
        return h;
    }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof MyString other) || other.length() != length()) return false;
        for (int i = 0; i < length(); i++) if (charAt(i) != other.charAt(i)) return false;
        return true;
    }

    @Override public int compareTo(MyString o) {
        int lim = Math.min(length(), o.length());
        for (int i = 0; i < lim; i++) {
            char a = charAt(i), b = o.charAt(i);
            if (a != b) return a - b;
        }
        return length() - o.length();
    }

    @Override public String toString() { return new String(toCharArray()); }

    public static void main(String[] args) {
        Check.section("MyString: immutable, compact, cached hash, interned");
        char[] source = {'j', 'a', 'v', 'a'};
        MyString s = new MyString(source);
        source[0] = 'X';                                      // mutate the input array
        Check.eq("defensive copy IN: mutating the source array has no effect", s.toString(), "java");
        s.toCharArray()[0] = 'Y';
        Check.eq("defensive copy OUT", s.toString(), "java");
        Check.eq("Latin-1 string uses 1 byte per char", s.storageBytes() + " bytes, latin1=" + s.isLatin1(), "4 bytes, latin1=true");
        MyString hindi = MyString.of("नमस्ते");
        Check.eq("non-Latin-1 string uses 2 bytes per char", hindi.storageBytes() + " bytes, latin1=" + hindi.isLatin1(), "12 bytes, latin1=false");
        Check.eq("round trip of UTF16 content", hindi.toString(), "नमस्ते");

        Check.eq("hashCode identical to String.hashCode", s.hashCode(), "java".hashCode());
        Check.eq("hashCode for \"Aa\" vs \"BB\" (collision)", MyString.of("Aa").hashCode() == MyString.of("BB").hashCode(), true);
        Check.eq("compareTo like String", MyString.of("apple").compareTo(MyString.of("banana")), "apple".compareTo("banana"));
        Check.eq("substring(1,3)", s.substring(1, 3).toString(), "av");
        Check.eq("substring(0, length) returns the same object", s.substring(0, 4) == s, true);
        Check.eq("concat returns a new object", s.concat(MyString.of("!")).toString() + " / original " + s, "java! / original java");
        Check.eq("two separate MyString objects are never ==", MyString.of("ABC") == MyString.of("ABC"), false);
        MyString upper = MyString.of("ABC");
        Check.eq("...same instance when nothing changes", upper.toUpperCase() == upper, true);

        MyString a = MyString.of("pool"), b = MyString.of("pool");
        Check.eq("two instances are not ==", a == b, false);
        Check.eq("a.intern() == b.intern()", a.intern() == b.intern(), true);
        Check.throwsEx("charAt out of range", StringIndexOutOfBoundsException.class, () -> s.charAt(10));
        Check.summary();
    }
}
