package com.javaprep.exceptions;

import com.javaprep.common.Check;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Shows what try-with-resources compiles to, and why it beats a hand-written finally:
 * close() failures are SUPPRESSED instead of replacing the real exception, and resources close in reverse order.
 */
public class TryWithResourcesDesugared {

    static final List<String> LOG = new ArrayList<>();

    static final class Resource implements AutoCloseable {
        private final String name;
        private final boolean failOnClose;
        Resource(String name, boolean failOnClose) { this.name = name; this.failOnClose = failOnClose; LOG.add("open " + name); }
        void use(boolean fail) { LOG.add("use " + name); if (fail) throw new IllegalStateException("body failed using " + name); }
        @Override public void close() {
            LOG.add("close " + name);
            if (failOnClose) throw new IllegalArgumentException("close failed for " + name);
        }
    }

    /** The real thing. */
    static Throwable withTwr(boolean bodyFails, boolean closeFails) {
        try (Resource a = new Resource("A", closeFails); Resource b = new Resource("B", closeFails)) {
            a.use(false);
            b.use(bodyFails);
            return null;
        } catch (RuntimeException e) {
            return e;
        }
    }

    /** What javac generates for ONE resource (JLS 14.20.3.1), written out by hand. */
    static Throwable desugaredByHand(boolean bodyFails, boolean closeFails) {
        try {
            final Resource r = new Resource("R", closeFails);
            Throwable primary = null;
            try {
                r.use(bodyFails);
            } catch (Throwable t) {
                primary = t;
                throw t;
            } finally {
                if (r != null) {
                    if (primary != null) {
                        try { r.close(); } catch (Throwable suppressed) { primary.addSuppressed(suppressed); }
                    } else {
                        r.close();
                    }
                }
            }
            return null;
        } catch (RuntimeException e) {
            return e;
        }
    }

    /** The old, buggy way: the close() exception REPLACES the body's exception. */
    static Throwable naiveFinally(boolean bodyFails, boolean closeFails) {
        Resource r = new Resource("N", closeFails);
        try {
            try { r.use(bodyFails); } finally { r.close(); }
            return null;
        } catch (RuntimeException e) {
            return e;
        }
    }

    public static void main(String[] args) {
        Check.section("1. Close order: reverse of opening");
        LOG.clear();
        withTwr(false, false);
        Check.eq("log", LOG, List.of("open A", "open B", "use A", "use B", "close B", "close A"));

        Check.section("2. Body fails AND close fails");
        Throwable t = withTwr(true, true);
        Check.eq("primary exception kept", t.getMessage(), "body failed using B");
        Check.eq("both close failures attached as suppressed",
                Arrays.stream(t.getSuppressed()).map(Throwable::getMessage).toList(), List.of("close failed for B", "close failed for A"));

        Throwable d = desugaredByHand(true, true);
        Check.eq("hand-desugared: same primary", d.getMessage(), "body failed using R");
        Check.eq("hand-desugared: same suppressed", d.getSuppressed()[0].getMessage(), "close failed for R");

        Throwable n = naiveFinally(true, true);
        Check.eq("naive finally: the REAL error is lost", n.getMessage(), "close failed for N");
        Check.eq("naive finally: nothing suppressed", n.getSuppressed().length, 0);

        Check.section("3. Only close fails");
        Throwable c = withTwr(false, true);
        Check.eq("close exception becomes primary", c.getMessage(), "close failed for B");
        Check.eq("...and A's close failure is suppressed into it", c.getSuppressed()[0].getMessage(), "close failed for A");

        Check.section("4. Java 9: effectively final resource variables; null resources skipped");
        LOG.clear();
        Resource pre = new Resource("P", false);
        Resource none = null;
        try (pre; none) { pre.use(false); }
        Check.eq("log", LOG, List.of("open P", "use P", "close P"));
        Check.summary();
    }
}
