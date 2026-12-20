package com.javaprep.collections.custom;

import java.util.*;

/**
 * MyTreeMap — a sorted map on a Left-Leaning Red-Black BST (Sedgewick's LLRB).
 *
 * java.util.TreeMap uses a classic (CLR) red-black tree; LLRB is a simpler variant with the
 * same guarantees: height <= 2·log2(n), so get/put/remove/floor/ceiling are O(log n).
 *
 * LLRB invariants (equivalent to a 2-3 tree):
 *   1. red links lean LEFT          2. no node has two red links
 *   3. perfect black balance (every root→null path has the same number of black links)
 *
 * Three fix-up operations after insert:
 *   right-leaning red     → rotateLeft
 *   two reds in a row     → rotateRight
 *   both children red     → flipColors (splits a temporary 4-node)
 *
 * Run: java MyTreeMap.java  (self-test against java.util.TreeMap incl. deletes)
 */
public class MyTreeMap<K extends Comparable<K>, V> {
    private static final boolean RED = true, BLACK = false;

    private final class Node {
        K key; V val; Node left, right; boolean color; int size;
        Node(K key, V val, boolean color, int size) { this.key = key; this.val = val; this.color = color; this.size = size; }
    }

    private Node root;

    private boolean isRed(Node x) { return x != null && x.color == RED; }
    private int size(Node x) { return x == null ? 0 : x.size; }
    public int size() { return size(root); }
    public boolean isEmpty() { return root == null; }

    // ------------------------ search ------------------------
    public V get(K key) {
        Node x = root;
        while (x != null) {
            int c = key.compareTo(x.key);
            if (c < 0) x = x.left; else if (c > 0) x = x.right; else return x.val;
        }
        return null;
    }
    public boolean containsKey(K key) { return get(key) != null; }

    // ------------------------ insert ------------------------
    public void put(K key, V val) {
        Objects.requireNonNull(key, "null keys not allowed (like TreeMap with natural ordering)");
        root = put(root, key, val);
        root.color = BLACK;
    }
    private Node put(Node h, K key, V val) {
        if (h == null) return new Node(key, val, RED, 1);     // new nodes are always red
        int c = key.compareTo(h.key);
        if (c < 0) h.left = put(h.left, key, val);
        else if (c > 0) h.right = put(h.right, key, val);
        else h.val = val;
        return fixUp(h);
    }

    // ------------------------ delete ------------------------
    public void remove(K key) {
        if (!containsKey(key)) return;
        if (!isRed(root.left) && !isRed(root.right)) root.color = RED;
        root = delete(root, key);
        if (root != null) root.color = BLACK;
    }
    private Node delete(Node h, K key) {
        if (key.compareTo(h.key) < 0) {
            if (!isRed(h.left) && !isRed(h.left.left)) h = moveRedLeft(h);
            h.left = delete(h.left, key);
        } else {
            if (isRed(h.left)) h = rotateRight(h);
            if (key.compareTo(h.key) == 0 && h.right == null) return null;
            if (!isRed(h.right) && !isRed(h.right.left)) h = moveRedRight(h);
            if (key.compareTo(h.key) == 0) {
                Node m = min(h.right);           // replace with successor
                h.key = m.key; h.val = m.val;
                h.right = deleteMin(h.right);
            } else h.right = delete(h.right, key);
        }
        return fixUp(h);
    }
    private Node deleteMin(Node h) {
        if (h.left == null) return null;
        if (!isRed(h.left) && !isRed(h.left.left)) h = moveRedLeft(h);
        h.left = deleteMin(h.left);
        return fixUp(h);
    }

    // ------------------------ balancing primitives ------------------------
    private Node rotateLeft(Node h) {          //   h            x
        Node x = h.right;                      //    \    →     /
        h.right = x.left; x.left = h;          //     x        h
        x.color = h.color; h.color = RED;
        x.size = h.size; h.size = 1 + size(h.left) + size(h.right);
        return x;
    }
    private Node rotateRight(Node h) {         //     h        x
        Node x = h.left;                       //    /    →     \
        h.left = x.right; x.right = h;         //   x            h
        x.color = h.color; h.color = RED;
        x.size = h.size; h.size = 1 + size(h.left) + size(h.right);
        return x;
    }
    private void flipColors(Node h) {
        h.color = !h.color; h.left.color = !h.left.color; h.right.color = !h.right.color;
    }
    private Node moveRedLeft(Node h) {
        flipColors(h);
        if (isRed(h.right.left)) { h.right = rotateRight(h.right); h = rotateLeft(h); flipColors(h); }
        return h;
    }
    private Node moveRedRight(Node h) {
        flipColors(h);
        if (isRed(h.left.left)) { h = rotateRight(h); flipColors(h); }
        return h;
    }
    private Node fixUp(Node h) {
        if (isRed(h.right) && !isRed(h.left)) h = rotateLeft(h);
        if (isRed(h.left) && isRed(h.left.left)) h = rotateRight(h);
        if (isRed(h.left) && isRed(h.right)) flipColors(h);
        h.size = 1 + size(h.left) + size(h.right);
        return h;
    }

    // ------------------------ ordered operations ------------------------
    private Node min(Node x) { while (x.left != null) x = x.left; return x; }
    public K firstKey() { if (root == null) throw new NoSuchElementException(); return min(root).key; }
    public K lastKey() { if (root == null) throw new NoSuchElementException(); Node x = root; while (x.right != null) x = x.right; return x.key; }

    /** Greatest key <= key. */
    public K floorKey(K key) {
        Node x = root; K best = null;
        while (x != null) {
            int c = key.compareTo(x.key);
            if (c == 0) return x.key;
            if (c < 0) x = x.left; else { best = x.key; x = x.right; }
        }
        return best;
    }
    /** Smallest key >= key. */
    public K ceilingKey(K key) {
        Node x = root; K best = null;
        while (x != null) {
            int c = key.compareTo(x.key);
            if (c == 0) return x.key;
            if (c > 0) x = x.right; else { best = x.key; x = x.left; }
        }
        return best;
    }
    /** Number of keys < key — O(log n) thanks to subtree sizes (TreeMap can't do this!). */
    public int rank(K key) {
        int r = 0; Node x = root;
        while (x != null) {
            int c = key.compareTo(x.key);
            if (c < 0) x = x.left;
            else if (c > 0) { r += 1 + size(x.left); x = x.right; }
            else return r + size(x.left);
        }
        return r;
    }
    /** In-order traversal = sorted keys. */
    public List<K> keys() { List<K> out = new ArrayList<>(); inorder(root, out); return out; }
    private void inorder(Node x, List<K> out) { if (x == null) return; inorder(x.left, out); out.add(x.key); inorder(x.right, out); }

    public int height() { return height(root); }
    private int height(Node x) { return x == null ? 0 : 1 + Math.max(height(x.left), height(x.right)); }

    /** Verifies all red-black invariants. */
    boolean isValidRB() { return blackBalanced(root, -1, 0) && noRightRedOrDoubleRed(root); }
    private int blackHeight = -1;
    private boolean blackBalanced(Node x, int ignored, int blacks) {
        if (x == null) { if (blackHeight == -1) blackHeight = blacks; return blackHeight == blacks; }
        if (!isRed(x)) blacks++;
        return blackBalanced(x.left, 0, blacks) && blackBalanced(x.right, 0, blacks);
    }
    private boolean noRightRedOrDoubleRed(Node x) {
        if (x == null) return true;
        if (isRed(x.right)) return false;
        if (isRed(x) && isRed(x.left)) return false;
        return noRightRedOrDoubleRed(x.left) && noRightRedOrDoubleRed(x.right);
    }

    /** Sideways ASCII picture of the tree (root on the left, red nodes marked *). */
    String draw() { StringBuilder sb = new StringBuilder(); draw(root, "", sb); return sb.toString(); }
    private void draw(Node x, String indent, StringBuilder sb) {
        if (x == null) return;
        draw(x.right, indent + "      ", sb);
        sb.append(indent).append(x.key).append(isRed(x) ? "*" : "").append('\n');
        draw(x.left, indent + "      ", sb);
    }

    public static void main(String[] args) {
        MyTreeMap<Integer, String> t = new MyTreeMap<>();
        for (int k = 1; k <= 10; k++) t.put(k, "v" + k);      // sorted inserts would make a plain BST a linked list
        System.out.println("inserted 1..10 in order; height = " + t.height() + " (plain BST would be 10)");
        System.out.println("tree (rotate your head left; * = red):\n" + t.draw());
        System.out.println("keys        " + t.keys());
        System.out.println("floorKey(0) " + t.floorKey(0) + "  ceilingKey(11) " + t.ceilingKey(11) + "  rank(7) " + t.rank(7));

        MyTreeMap<Integer, Integer> a = new MyTreeMap<>();
        TreeMap<Integer, Integer> b = new TreeMap<>();
        Random r = new Random(9);
        for (int i = 0; i < 60_000; i++) {
            int k = r.nextInt(5_000);
            switch (r.nextInt(4)) {
                case 0, 1 -> { a.put(k, i); b.put(k, i); }
                case 2 -> { a.remove(k); b.remove(k); }
                case 3 -> {
                    check(Objects.equals(a.get(k), b.get(k)));
                    check(Objects.equals(a.floorKey(k), b.floorKey(k)));
                    check(Objects.equals(a.ceilingKey(k), b.ceilingKey(k)));
                }
            }
            check(a.size() == b.size());
        }
        check(a.keys().equals(new ArrayList<>(b.keySet())));
        a.blackHeight = -1;
        check(a.isValidRB());
        System.out.printf("60,000 random put/remove/get/floor/ceiling match java.util.TreeMap ✔ (n=%d, height=%d, 2·log2(n)=%.1f, RB-valid=%b)%n",
                a.size(), a.height(), 2 * Math.log(a.size()) / Math.log(2), true);
    }

    static void check(boolean ok) { if (!ok) throw new AssertionError("mismatch"); }
}
