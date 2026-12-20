package com.javaprep.interviewprep;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InterviewPrepTest {

    @Test
    void trickyAnswersAreStable() throws Exception {
        Map<Integer, String> a = TrickyOutputs.answers();
        assertEquals(50, a.size());
        assertEquals("true false true", a.get(1));
        assertEquals("ConcurrentModificationException", a.get(35));
        assertEquals("[1, 3]", a.get(36));
        assertEquals("computed x", a.get(50));
    }

    @Test
    void binarySearchMatchesJdkOnRandomArrays() {
        Random r = new Random(3);
        for (int round = 0; round < 1_000; round++) {
            int[] a = r.ints(r.nextInt(20), 0, 50).distinct().sorted().toArray();
            int key = r.nextInt(55);
            int jdk = Arrays.binarySearch(a, key), mine = CodingProblems.binarySearch(a, key);
            assertEquals(jdk >= 0, mine >= 0);
            if (jdk < 0) assertEquals(jdk, mine);
        }
    }

    @Test
    void kadaneAgainstBruteForce() {
        Random r = new Random(9);
        for (int round = 0; round < 300; round++) {
            int[] a = r.ints(1 + r.nextInt(15), -10, 10).toArray();
            int brute = Integer.MIN_VALUE;
            for (int i = 0; i < a.length; i++) { int s = 0; for (int j = i; j < a.length; j++) { s += a[j]; brute = Math.max(brute, s); } }
            assertEquals(brute, CodingProblems.maxSubarraySum(a));
        }
        assertTrue(CodingProblems.primesUpTo(100).contains(97));
    }
}
