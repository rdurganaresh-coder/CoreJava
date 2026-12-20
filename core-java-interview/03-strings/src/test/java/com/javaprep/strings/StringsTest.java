package com.javaprep.strings;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StringsTest {

    @Test
    void myStringHashAndCompareMatchJdkOnRandomInput() {
        Random r = new Random(7);
        for (int i = 0; i < 2_000; i++) {
            String a = randomString(r), b = randomString(r);
            assertEquals(a.hashCode(), MyString.of(a).hashCode());
            assertEquals(Integer.signum(a.compareTo(b)), Integer.signum(MyString.of(a).compareTo(MyString.of(b))));
            assertEquals(a.equals(b), MyString.of(a).equals(MyString.of(b)));
            assertEquals(a, MyString.of(a).toString());
        }
    }

    @Test
    void internReturnsCanonicalInstance() {
        assertSame(MyString.of("canon").intern(), MyString.of("canon").intern());
    }

    @Test
    void builderMatchesJdkBuilder() {
        MyStringBuilder mine = new MyStringBuilder();
        StringBuilder jdk = new StringBuilder();
        for (int i = 0; i < 500; i++) { mine.append(i); jdk.append(i); }
        mine.insert(3, "--").delete(10, 20);
        jdk.insert(3, "--").delete(10, 20);
        assertEquals(jdk.toString(), mine.toString());
        assertEquals(jdk.capacity(), mine.capacity());
    }

    @Test
    void stringProblems() {
        assertTrue(StringProblems.isPalindrome("No 'x' in Nixon"));
        assertFalse(StringProblems.isAnagram("rat", "car"));
        assertEquals(2, StringProblems.atoi("+2"));
        assertEquals(24, StringProblems.permutations("abcd").size());
        assertThrows(StringIndexOutOfBoundsException.class, () -> MyString.of("ab").substring(1, 5));
    }

    private static String randomString(Random r) {
        int len = r.nextInt(8);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) sb.append((char) (r.nextBoolean() ? 'a' + r.nextInt(3) : 0x900 + r.nextInt(5)));
        return sb.toString();
    }
}
