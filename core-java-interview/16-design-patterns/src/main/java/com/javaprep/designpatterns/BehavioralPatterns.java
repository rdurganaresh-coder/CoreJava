package com.javaprep.designpatterns;

import com.javaprep.common.Check;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/** Strategy, Observer, Command (with undo), Template Method, Iterator, State, Chain of Responsibility, Visitor vs pattern switch, Mediator, Memento. */
public class BehavioralPatterns {

    // ===================================== Strategy: classic interface vs plain functions
    interface DiscountStrategy { double apply(double amount); }
    static final class FestiveDiscount implements DiscountStrategy { public double apply(double a) { return a * 0.8; } }
    static final Map<String, UnaryOperator<Double>> DISCOUNTS = Map.of(
            "none", a -> a, "festive", a -> a * 0.8, "flat100", a -> Math.max(0, a - 100));

    // ===================================== Observer
    static final class StockTicker {
        private final List<Consumer<Double>> subscribers = new ArrayList<>();
        Runnable subscribe(Consumer<Double> s) { subscribers.add(s); return () -> subscribers.remove(s); }   // returns an unsubscribe handle
        void publish(double price) { subscribers.forEach(s -> s.accept(price)); }
    }

    // ===================================== Command with undo
    static final class TextEditor {
        final StringBuilder text = new StringBuilder();
        private final Deque<Runnable> undoStack = new ArrayDeque<>();
        void type(String s) { text.append(s); undoStack.push(() -> text.setLength(text.length() - s.length())); }
        void delete(int n) {
            String removed = text.substring(text.length() - n);
            text.setLength(text.length() - n);
            undoStack.push(() -> text.append(removed));
        }
        void undo() { if (!undoStack.isEmpty()) undoStack.pop().run(); }
    }

    // ===================================== Template Method
    abstract static class DataImporter {
        final List<String> log = new ArrayList<>();
        public final int importData(String raw) {                          // the invariant skeleton
            List<String> rows = parse(raw);
            rows.removeIf(r -> !validate(r));
            rows.forEach(this::save);
            log.add("imported " + rows.size());
            return rows.size();
        }
        protected abstract List<String> parse(String raw);                 // required steps
        protected boolean validate(String row) { return !row.isBlank(); }  // optional hook
        protected void save(String row) { log.add("save " + row); }
    }
    static final class CsvImporter extends DataImporter {
        protected List<String> parse(String raw) { return new ArrayList<>(List.of(raw.split(","))); }
        @Override protected boolean validate(String row) { return super.validate(row) && !row.startsWith("#"); }
    }

    // ===================================== Iterator (a custom range with a step)
    record Range(int from, int to, int step) implements Iterable<Integer> {
        public Iterator<Integer> iterator() {
            return new Iterator<>() {
                int next = from;
                public boolean hasNext() { return next < to; }
                public Integer next() { if (!hasNext()) throw new NoSuchElementException(); int v = next; next += step; return v; }
            };
        }
    }

    // ===================================== State: an order lifecycle as an enum state machine
    enum OrderState {
        CREATED { OrderState pay() { return PAID; } OrderState cancel() { return CANCELLED; } },
        PAID { OrderState ship() { return SHIPPED; } OrderState cancel() { return REFUNDED; } },
        SHIPPED { OrderState deliver() { return DELIVERED; } },
        DELIVERED, CANCELLED, REFUNDED;
        OrderState pay() { throw illegal("pay"); }
        OrderState ship() { throw illegal("ship"); }
        OrderState deliver() { throw illegal("deliver"); }
        OrderState cancel() { throw illegal("cancel"); }
        IllegalStateException illegal(String action) { return new IllegalStateException("cannot " + action + " when " + this); }
    }

    // ===================================== Chain of Responsibility: request filters
    record Request(String user, String path, int sizeKb) { }
    interface Handler { Optional<String> handle(Request r); }            // empty = pass along
    static String process(Request r, List<Handler> chain) {
        for (Handler h : chain) { Optional<String> rejected = h.handle(r); if (rejected.isPresent()) return rejected.get(); }
        return "200 OK";
    }

    // ===================================== Visitor vs sealed + pattern switch
    interface ShapeVisitor<R> { R visitCircle(VCircle c); R visitSquare(VSquare s); }
    interface VShape { <R> R accept(ShapeVisitor<R> v); }
    record VCircle(double r) implements VShape { public <R> R accept(ShapeVisitor<R> v) { return v.visitCircle(this); } }
    record VSquare(double s) implements VShape { public <R> R accept(ShapeVisitor<R> v) { return v.visitSquare(this); } }
    static final class AreaVisitor implements ShapeVisitor<Double> {
        public Double visitCircle(VCircle c) { return Math.PI * c.r() * c.r(); }
        public Double visitSquare(VSquare s) { return s.s() * s.s(); }
    }
    sealed interface PShape permits PCircle, PSquare { }
    record PCircle(double r) implements PShape { }
    record PSquare(double s) implements PShape { }
    static double area(PShape s) { return switch (s) { case PCircle c -> Math.PI * c.r() * c.r(); case PSquare q -> q.s() * q.s(); }; }

    // ===================================== Mediator: chat room
    static final class ChatRoom {
        private final Map<String, List<String>> inboxes = new java.util.LinkedHashMap<>();
        void join(String user) { inboxes.put(user, new ArrayList<>()); }
        void send(String from, String msg) {                              // users never reference each other
            inboxes.forEach((user, inbox) -> { if (!user.equals(from)) inbox.add(from + ": " + msg); });
        }
        List<String> inbox(String user) { return inboxes.get(user); }
    }

    // ===================================== Memento: immutable snapshots
    static final class Game {
        private int level = 1, score = 0;
        record Snapshot(int level, int score) { }                          // the memento: opaque to outsiders, immutable
        Snapshot save() { return new Snapshot(level, score); }
        void restore(Snapshot s) { level = s.level(); score = s.score(); }
        void play() { level++; score += 100; }
        String status() { return "L" + level + "/" + score; }
    }

    public static void main(String[] args) {
        Check.section("Strategy");
        Check.eq("class-based strategy", new FestiveDiscount().apply(1000), 800.0);
        Check.eq("lambda strategies from a map", DISCOUNTS.get("flat100").apply(250.0) + "," + DISCOUNTS.get("festive").apply(250.0), "150.0,200.0");

        Check.section("Observer");
        StockTicker ticker = new StockTicker();
        List<String> alerts = new ArrayList<>();
        Runnable unsubscribe = ticker.subscribe(p -> { if (p > 100) alerts.add("high " + p); });
        ticker.subscribe(p -> alerts.add("log " + p));
        ticker.publish(120);
        unsubscribe.run();
        ticker.publish(130);
        Check.eq("notifications (first subscriber removed after one event)", alerts, List.of("high 120.0", "log 120.0", "log 130.0"));

        Check.section("Command with undo");
        TextEditor ed = new TextEditor();
        ed.type("Hello");
        ed.type(", World");
        ed.delete(5);
        Check.eq("after type, type, delete(5)", ed.text.toString(), "Hello, ");
        ed.undo();
        Check.eq("undo delete", ed.text.toString(), "Hello, World");
        ed.undo();
        ed.undo();
        Check.eq("undo both types", ed.text.toString(), "");

        Check.section("Template method");
        CsvImporter importer = new CsvImporter();
        Check.eq("rows imported (blank and #comment skipped)", importer.importData("a,#skip,,b"), 2);
        Check.eq("steps ran in the fixed order", importer.log, List.of("save a", "save b", "imported 2"));

        Check.section("Iterator");
        List<Integer> seen = new ArrayList<>();
        for (int v : new Range(0, 10, 3)) seen.add(v);
        Check.eq("custom Iterable in a for-each", seen, List.of(0, 3, 6, 9));

        Check.section("State");
        OrderState s = OrderState.CREATED.pay().ship().deliver();
        Check.eq("CREATED → pay → ship → deliver", s, OrderState.DELIVERED);
        Check.eq("cancel after pay → REFUNDED", OrderState.CREATED.pay().cancel(), OrderState.REFUNDED);
        Check.throwsEx("illegal transition: ship a CREATED order", IllegalStateException.class, () -> OrderState.CREATED.ship());

        Check.section("Chain of responsibility");
        List<Handler> chain = List.of(
                r -> r.user() == null ? Optional.of("401 Unauthorized") : Optional.empty(),
                r -> r.path().startsWith("/admin") && !r.user().equals("root") ? Optional.of("403 Forbidden") : Optional.empty(),
                r -> r.sizeKb() > 1024 ? Optional.of("413 Payload Too Large") : Optional.empty());
        Check.eq("anonymous", process(new Request(null, "/", 1), chain), "401 Unauthorized");
        Check.eq("non-root on /admin", process(new Request("ravi", "/admin/users", 1), chain), "403 Forbidden");
        Check.eq("too large", process(new Request("ravi", "/upload", 4096), chain), "413 Payload Too Large");
        Check.eq("passes all handlers", process(new Request("root", "/admin", 10), chain), "200 OK");

        Check.section("Visitor vs pattern matching (same result, less code)");
        double visitorTotal = List.<VShape>of(new VCircle(1), new VSquare(2)).stream().mapToDouble(sh -> sh.accept(new AreaVisitor())).sum();
        double switchTotal = List.<PShape>of(new PCircle(1), new PSquare(2)).stream().mapToDouble(BehavioralPatterns::area).sum();
        Check.eq("visitor total == pattern-switch total", visitorTotal == switchTotal, true);

        Check.section("Mediator");
        ChatRoom room = new ChatRoom();
        room.join("anu");
        room.join("ravi");
        room.join("dev");
        room.send("anu", "standup in 5");
        Check.eq("ravi's inbox", room.inbox("ravi"), List.of("anu: standup in 5"));
        Check.eq("sender gets nothing", room.inbox("anu"), List.of());

        Check.section("Memento");
        Game g = new Game();
        g.play();
        Game.Snapshot checkpoint = g.save();
        g.play();
        g.play();
        Check.eq("before restore", g.status(), "L4/300");
        g.restore(checkpoint);
        Check.eq("after restoring the checkpoint", g.status(), "L2/100");
        Function<Integer, Integer> sq = x -> x * x;
        Check.eq("bonus: Function composition is a pipeline of commands", sq.andThen(x -> x + 1).apply(3), 10);
        Check.summary();
    }
}
