package com.javaprep.designpatterns;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Adapter, Decorator, Proxy, Composite, Facade, Flyweight, Bridge — each with a small runnable example. */
public class StructuralPatterns {

    // ================================================== Adapter: legacy XML-ish payment API → our interface
    interface PaymentGateway { boolean pay(String account, long paise); }
    static final class LegacyBankApi {                                        // can't change this class
        String transfer(String xml) { return xml.contains("<amount>") ? "<status>OK</status>" : "<status>FAIL</status>"; }
    }
    static final class LegacyBankAdapter implements PaymentGateway {
        private final LegacyBankApi legacy;
        LegacyBankAdapter(LegacyBankApi legacy) { this.legacy = legacy; }
        @Override public boolean pay(String account, long paise) {
            String reply = legacy.transfer("<tx><to>" + account + "</to><amount>" + paise + "</amount></tx>");
            return reply.contains("OK");
        }
    }

    // ================================================== Decorator: stackable text processing
    interface TextSource { String read(); }
    record Plain(String text) implements TextSource { public String read() { return text; } }
    record Trimmed(TextSource inner) implements TextSource { public String read() { return inner.read().strip(); } }
    record Upper(TextSource inner) implements TextSource { public String read() { return inner.read().toUpperCase(); } }
    record Masked(TextSource inner) implements TextSource { public String read() { return inner.read().replaceAll("\\d(?=\\d{4})", "*"); } }

    // ================================================== Proxy: lazy loading + access control + caching
    interface Report { String content(); }
    static final class ExpensiveReport implements Report {
        static int loads;
        private final String data;
        ExpensiveReport(String id) { loads++; data = "report-" + id; }        // imagine a slow DB query
        public String content() { return data; }
    }
    static final class LazySecureReportProxy implements Report {
        private final String id;
        private final Supplier<String> currentRole;
        private Report real;                                                  // created on first use
        LazySecureReportProxy(String id, Supplier<String> currentRole) { this.id = id; this.currentRole = currentRole; }
        public String content() {
            if (!"ADMIN".equals(currentRole.get())) throw new SecurityException("admins only");
            if (real == null) real = new ExpensiveReport(id);
            return real.content();
        }
    }

    // ================================================== Composite: a file system tree
    sealed interface FsNode permits FileNode, Folder { long size(); String name(); }
    record FileNode(String name, long size) implements FsNode { }
    record Folder(String name, List<FsNode> children) implements FsNode {
        public long size() { return children.stream().mapToLong(FsNode::size).sum(); }   // same operation for leaf and group
    }

    // ================================================== Facade: one call over several subsystems
    static final class Inventory { boolean reserve(String sku) { return !sku.startsWith("X"); } }
    static final class Payments { boolean charge(String user, long amt) { return amt < 100_000; } }
    static final class Shipping { String ship(String user, String sku) { return "TRACK-" + Math.abs((user + sku).hashCode() % 1000); } }
    static final class CheckoutFacade {
        private final Inventory inventory = new Inventory();
        private final Payments payments = new Payments();
        private final Shipping shipping = new Shipping();
        String placeOrder(String user, String sku, long amount) {
            if (!inventory.reserve(sku)) return "out of stock";
            if (!payments.charge(user, amount)) return "payment declined";
            return "shipped " + shipping.ship(user, sku);
        }
    }

    // ================================================== Flyweight: shared intrinsic state
    record Glyph(char symbol, String font) { }                                // intrinsic, immutable, shared
    static final class GlyphFactory {
        private final Map<String, Glyph> cache = new ConcurrentHashMap<>();
        Glyph get(char c, String font) { return cache.computeIfAbsent(c + "|" + font, k -> new Glyph(c, font)); }
        int size() { return cache.size(); }
    }
    record PlacedGlyph(Glyph glyph, int x, int y) { }                         // extrinsic state stays outside

    // ================================================== Bridge: shape abstraction × renderer implementation
    interface Renderer { String circle(double r); String square(double s); }
    static final class SvgRenderer implements Renderer {
        public String circle(double r) { return "<circle r=" + r + "/>"; }
        public String square(double s) { return "<rect w=" + s + "/>"; }
    }
    static final class AsciiRenderer implements Renderer {
        public String circle(double r) { return "O(" + r + ")"; }
        public String square(double s) { return "[" + s + "]"; }
    }
    abstract static class Shape {
        protected final Renderer renderer;                                    // the bridge
        Shape(Renderer r) { renderer = r; }
        abstract String draw();
    }
    static final class Circle extends Shape { final double r; Circle(Renderer x, double r) { super(x); this.r = r; } String draw() { return renderer.circle(r); } }
    static final class Square extends Shape { final double s; Square(Renderer x, double s) { super(x); this.s = s; } String draw() { return renderer.square(s); } }

    public static void main(String[] args) {
        Check.section("Adapter");
        PaymentGateway gw = new LegacyBankAdapter(new LegacyBankApi());
        Check.eq("client calls our interface; adapter speaks legacy XML", gw.pay("ACC-1", 500), true);

        Check.section("Decorator");
        TextSource src = new Masked(new Upper(new Trimmed(new Plain("  card 1234567812345678  "))));
        Check.eq("Masked(Upper(Trimmed(Plain)))", src.read(), "CARD ************5678");
        Check.eq("order matters: Trimmed(Masked(Plain))", new Trimmed(new Masked(new Plain(" 99887766 "))).read(), "****7766");

        Check.section("Proxy");
        ExpensiveReport.loads = 0;
        String[] role = {"USER"};
        Report report = new LazySecureReportProxy("Q4", () -> role[0]);
        Check.eq("creating the proxy loads nothing", ExpensiveReport.loads, 0);
        Check.throwsEx("access control", SecurityException.class, report::content);
        role[0] = "ADMIN";
        Check.eq("first access loads", report.content() + " loads=" + ExpensiveReport.loads, "report-Q4 loads=1");
        report.content();
        Check.eq("second access reuses the real object", ExpensiveReport.loads, 1);

        Check.section("Composite");
        Folder root = new Folder("root", List.of(new FileNode("a.txt", 100),
                new Folder("src", List.of(new FileNode("Main.java", 400), new Folder("empty", List.of()))), new FileNode("b.txt", 50)));
        Check.eq("size() of the whole tree", root.size(), 550L);

        Check.section("Facade");
        CheckoutFacade checkout = new CheckoutFacade();
        Check.that("happy path: " + checkout.placeOrder("ravi", "BOOK-1", 499), checkout.placeOrder("ravi", "BOOK-1", 499).startsWith("shipped TRACK-"));
        Check.eq("out of stock", checkout.placeOrder("ravi", "X-1", 10), "out of stock");
        Check.eq("payment declined", checkout.placeOrder("ravi", "BOOK-2", 500_000), "payment declined");

        Check.section("Flyweight");
        GlyphFactory glyphs = new GlyphFactory();
        List<PlacedGlyph> page = new ArrayList<>();
        String text = "hello world hello flyweight";
        for (int i = 0; i < text.length(); i++) page.add(new PlacedGlyph(glyphs.get(text.charAt(i), "Mono"), i, 0));
        Check.eq("27 placed glyphs share 13 Glyph objects (one per distinct char)", glyphs.size(), 13);
        Check.eq("same glyph object reused for every 'l'", page.get(2).glyph() == page.get(3).glyph(), true);
        Integer i1 = 100, i2 = 100;
        Check.eq("JDK flyweight: Integer.valueOf cache", i1 == i2, true);

        Check.section("Bridge");
        Map<String, String> drawings = new HashMap<>();
        for (Renderer r : List.of(new SvgRenderer(), new AsciiRenderer()))
            drawings.put(r.getClass().getSimpleName(), new Circle(r, 2).draw() + new Square(r, 3).draw());
        Check.eq("2 shapes × 2 renderers without 4 subclasses", drawings.get("AsciiRenderer") + " | " + drawings.get("SvgRenderer"), "O(2.0)[3.0] | <circle r=2.0/><rect w=3.0/>");
        Check.summary();
    }
}
