package com.javaprep.interviewprep;

import com.javaprep.common.Check;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The array / number / classic-algorithm problems asked across experience levels, each with its
 * optimal complexity noted. (String problems: module 03; stream problems: module 09; collection problems:
 * module 14; concurrency problems: module 15.)
 */
public final class CodingProblems {
    private CodingProblems() { }

    /** O(n) with a map of value → index. */
    public static int[] twoSum(int[] nums, int target) {
        Map<Integer, Integer> seen = new HashMap<>();
        for (int i = 0; i < nums.length; i++) {
            Integer j = seen.get(target - nums[i]);
            if (j != null) return new int[]{j, i};
            seen.put(nums[i], i);
        }
        return new int[0];
    }

    /** Kadane, O(n): best sum ending here = max(x, previous best + x). */
    public static int maxSubarraySum(int[] a) {
        int best = a[0], current = a[0];
        for (int i = 1; i < a.length; i++) { current = Math.max(a[i], current + a[i]); best = Math.max(best, current); }
        return best;
    }

    /** Sieve of Eratosthenes, O(n log log n). */
    public static List<Integer> primesUpTo(int n) {
        boolean[] composite = new boolean[n + 1];
        List<Integer> primes = new ArrayList<>();
        for (int i = 2; i <= n; i++) {
            if (composite[i]) continue;
            primes.add(i);
            for (long j = (long) i * i; j <= n; j += i) composite[(int) j] = true;
        }
        return primes;
    }

    /** Iterative Fibonacci, O(n) time, O(1) space. */
    public static long fib(int n) { long a = 0, b = 1; for (int i = 0; i < n; i++) { long t = a + b; a = b; b = t; } return a; }

    public static int reverseInt(int x) {
        long r = 0;
        while (x != 0) { r = r * 10 + x % 10; x /= 10; }
        return r > Integer.MAX_VALUE || r < Integer.MIN_VALUE ? 0 : (int) r;     // overflow → 0
    }

    public static boolean isArmstrong(int n) {
        String s = Integer.toString(n);
        return s.chars().map(c -> (int) Math.pow(c - '0', s.length())).sum() == n;
    }

    public static int gcd(int a, int b) { return b == 0 ? Math.abs(a) : gcd(b, a % b); }

    /** Binary search returning the insertion point as -(insertion) - 1, like Arrays.binarySearch. */
    public static int binarySearch(int[] a, int key) {
        int lo = 0, hi = a.length - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;                                             // overflow-safe midpoint
            if (a[mid] < key) lo = mid + 1; else if (a[mid] > key) hi = mid - 1; else return mid;
        }
        return -(lo + 1);
    }

    /** Merge overlapping intervals, O(n log n). */
    public static int[][] mergeIntervals(int[][] in) {
        int[][] a = in.clone();
        Arrays.sort(a, (x, y) -> Integer.compare(x[0], y[0]));
        List<int[]> out = new ArrayList<>();
        for (int[] cur : a) {
            if (!out.isEmpty() && out.get(out.size() - 1)[1] >= cur[0]) out.get(out.size() - 1)[1] = Math.max(out.get(out.size() - 1)[1], cur[1]);
            else out.add(cur.clone());
        }
        return out.toArray(new int[0][]);
    }

    /** Rotate right by k in place with three reversals, O(n), O(1) space. */
    public static void rotate(int[] a, int k) {
        k %= a.length;
        reverse(a, 0, a.length - 1); reverse(a, 0, k - 1); reverse(a, k, a.length - 1);
    }
    private static void reverse(int[] a, int i, int j) { while (i < j) { int t = a[i]; a[i++] = a[j]; a[j--] = t; } }

    /** Missing number in 0..n using XOR (no overflow, unlike the sum formula). */
    public static int missingNumber(int[] a) { int x = a.length; for (int i = 0; i < a.length; i++) x ^= i ^ a[i]; return x; }

    /** Boyer–Moore majority vote, O(n), O(1). */
    public static int majority(int[] a) {
        int candidate = 0, count = 0;
        for (int x : a) { if (count == 0) candidate = x; count += x == candidate ? 1 : -1; }
        return candidate;
    }

    /** Spiral order of a matrix. */
    public static List<Integer> spiral(int[][] m) {
        List<Integer> out = new ArrayList<>();
        int top = 0, bottom = m.length - 1, left = 0, right = m[0].length - 1;
        while (top <= bottom && left <= right) {
            for (int j = left; j <= right; j++) out.add(m[top][j]);
            top++;
            for (int i = top; i <= bottom; i++) out.add(m[i][right]);
            right--;
            if (top <= bottom) { for (int j = right; j >= left; j--) out.add(m[bottom][j]); bottom--; }
            if (left <= right) { for (int i = bottom; i >= top; i--) out.add(m[i][left]); left++; }
        }
        return out;
    }

    /** Move zeros to the end keeping order, in place. */
    public static void moveZeros(int[] a) {
        int w = 0;
        for (int x : a) if (x != 0) a[w++] = x;
        while (w < a.length) a[w++] = 0;
    }

    /** Next greater element with a monotonic stack, O(n). */
    public static int[] nextGreater(int[] a) {
        int[] res = new int[a.length];
        Arrays.fill(res, -1);
        Deque<Integer> stack = new ArrayDeque<>();
        for (int i = 0; i < a.length; i++) {
            while (!stack.isEmpty() && a[stack.peek()] < a[i]) res[stack.pop()] = a[i];
            stack.push(i);
        }
        return res;
    }

    /** Longest increasing subsequence length, O(n log n) patience sorting. */
    public static int lis(int[] a) {
        int[] tails = new int[a.length];
        int size = 0;
        for (int x : a) {
            int i = Arrays.binarySearch(tails, 0, size, x);
            if (i < 0) i = -(i + 1);
            tails[i] = x;
            if (i == size) size++;
        }
        return size;
    }

    /** Coin change: fewest coins, bottom-up DP, O(amount × coins). */
    public static int coinChange(int[] coins, int amount) {
        int[] dp = new int[amount + 1];
        Arrays.fill(dp, amount + 1);
        dp[0] = 0;
        for (int v = 1; v <= amount; v++) for (int c : coins) if (c <= v) dp[v] = Math.min(dp[v], dp[v - c] + 1);
        return dp[amount] > amount ? -1 : dp[amount];
    }

    /** Trapping rain water, two pointers, O(n). */
    public static int trap(int[] h) {
        int l = 0, r = h.length - 1, leftMax = 0, rightMax = 0, water = 0;
        while (l < r) {
            if (h[l] < h[r]) { leftMax = Math.max(leftMax, h[l]); water += leftMax - h[l++]; }
            else { rightMax = Math.max(rightMax, h[r]); water += rightMax - h[r--]; }
        }
        return water;
    }

    /** Swap two ints without a temporary (classic trick; not better in real code). */
    public static int[] swapNoTemp(int a, int b) { a ^= b; b ^= a; a ^= b; return new int[]{a, b}; }

    public static void main(String[] args) {
        Check.section("Arrays");
        Check.eq("twoSum([2,7,11,15], 9)", twoSum(new int[]{2, 7, 11, 15}, 9), new int[]{0, 1});
        Check.eq("Kadane max subarray", maxSubarraySum(new int[]{-2, 1, -3, 4, -1, 2, 1, -5, 4}), 6);
        Check.eq("Kadane all negative", maxSubarraySum(new int[]{-3, -1, -2}), -1);
        Check.eq("binarySearch hit", binarySearch(new int[]{1, 3, 5, 7}, 5), 2);
        Check.eq("binarySearch miss = Arrays.binarySearch", binarySearch(new int[]{1, 3, 5, 7}, 4), Arrays.binarySearch(new int[]{1, 3, 5, 7}, 4));
        Check.eq("merge intervals", Arrays.deepToString(mergeIntervals(new int[][]{{8, 10}, {1, 3}, {2, 6}, {15, 18}})), "[[1, 6], [8, 10], [15, 18]]");
        int[] r = {1, 2, 3, 4, 5, 6, 7};
        rotate(r, 3);
        Check.eq("rotate right by 3", r, new int[]{5, 6, 7, 1, 2, 3, 4});
        Check.eq("missing number", missingNumber(new int[]{3, 0, 1}), 2);
        Check.eq("majority element", majority(new int[]{2, 2, 1, 1, 1, 2, 2}), 2);
        Check.eq("spiral", spiral(new int[][]{{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}), List.of(1, 2, 3, 6, 9, 8, 7, 4, 5));
        int[] z = {0, 1, 0, 3, 12};
        moveZeros(z);
        Check.eq("move zeros", z, new int[]{1, 3, 12, 0, 0});
        Check.eq("next greater element", nextGreater(new int[]{4, 5, 2, 25}), new int[]{5, 25, 25, -1});
        Check.eq("longest increasing subsequence", lis(new int[]{10, 9, 2, 5, 3, 7, 101, 18}), 4);
        Check.eq("trapping rain water", trap(new int[]{0, 1, 0, 2, 1, 0, 1, 3, 2, 1, 2, 1}), 6);
        Check.eq("coin change [1,2,5] → 11", coinChange(new int[]{1, 2, 5}, 11), 3);
        Check.eq("coin change impossible", coinChange(new int[]{2}, 3), -1);

        Check.section("Numbers");
        Check.eq("primes up to 30", primesUpTo(30), List.of(2, 3, 5, 7, 11, 13, 17, 19, 23, 29));
        Check.eq("count of primes below 1,000,000", primesUpTo(1_000_000).size(), 78498);
        Check.eq("fib(50)", fib(50), 12586269025L);
        Check.eq("reverseInt(-123)", reverseInt(-123), -321);
        Check.eq("reverseInt overflow → 0", reverseInt(1_534_236_469), 0);
        Check.eq("isArmstrong(153) / (154)", isArmstrong(153) + "/" + isArmstrong(154), "true/false");
        Check.eq("gcd(84, 36)", gcd(84, 36), 12);
        Check.eq("swap without temp", swapNoTemp(3, 9), new int[]{9, 3});
        Check.summary();
    }
}
