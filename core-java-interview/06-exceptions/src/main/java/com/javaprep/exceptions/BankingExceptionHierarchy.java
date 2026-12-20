package com.javaprep.exceptions;

import com.javaprep.common.Check;

import java.io.Serial;
import java.util.HashMap;
import java.util.Map;

/**
 * Interview task: "Design the exception hierarchy for a banking service and map it to HTTP responses."
 * Shows: a base unchecked domain exception, subclasses carrying data, exception translation at the
 * repository boundary, and a single central handler (like Spring's @ControllerAdvice).
 */
public class BankingExceptionHierarchy {

    /** Base of all domain errors: unchecked, carries a stable error code. */
    public abstract static class BankException extends RuntimeException {
        @Serial private static final long serialVersionUID = 1L;
        private final String code;
        protected BankException(String code, String message) { super(message); this.code = code; }
        protected BankException(String code, String message, Throwable cause) { super(message, cause); this.code = code; }
        public String code() { return code; }
        public abstract int httpStatus();
    }

    public static class AccountNotFoundException extends BankException {
        public AccountNotFoundException(String id) { super("ACCOUNT_NOT_FOUND", "account " + id + " not found"); }
        @Override public int httpStatus() { return 404; }
    }

    public static class InsufficientFundsException extends BankException {
        private final long shortfall;
        public InsufficientFundsException(String id, long shortfall) {
            super("INSUFFICIENT_FUNDS", "account " + id + " short by " + shortfall);
            this.shortfall = shortfall;
        }
        public long shortfall() { return shortfall; }
        @Override public int httpStatus() { return 409; }
    }

    public static class InvalidAmountException extends BankException {
        public InvalidAmountException(long amount) { super("INVALID_AMOUNT", "amount must be positive, was " + amount); }
        @Override public int httpStatus() { return 400; }
    }

    public static class RepositoryException extends BankException {
        public RepositoryException(String message, Throwable cause) { super("STORAGE_ERROR", message, cause); }
        @Override public int httpStatus() { return 503; }
    }

    /** A checked low-level exception, as a JDBC driver would throw. */
    static class FakeSqlException extends Exception {
        FakeSqlException(String m) { super(m); }
    }

    /** Repository: translates the checked low-level exception into a domain exception, keeping the cause. */
    static final class AccountRepository {
        private final Map<String, Long> balances = new HashMap<>(Map.of("A1", 500L, "A2", 50L));
        boolean dbDown;
        long balance(String id) {
            try {
                if (dbDown) throw new FakeSqlException("connection refused");
                Long b = balances.get(id);
                if (b == null) throw new AccountNotFoundException(id);
                return b;
            } catch (FakeSqlException e) {
                throw new RepositoryException("could not read account " + id, e);   // translation + chaining
            }
        }
        void set(String id, long v) { balances.put(id, v); }
    }

    static final class TransferService {
        final AccountRepository repo = new AccountRepository();
        void transfer(String from, String to, long amount) {
            if (amount <= 0) throw new InvalidAmountException(amount);              // fail fast
            long fromBalance = repo.balance(from);
            long toBalance = repo.balance(to);
            if (fromBalance < amount) throw new InsufficientFundsException(from, amount - fromBalance);
            repo.set(from, fromBalance - amount);
            repo.set(to, toBalance + amount);
        }
    }

    /** One central place turns exceptions into responses (log once, here). */
    record Response(int status, String body) { }

    static Response handle(Runnable action) {
        try {
            action.run();
            return new Response(200, "OK");
        } catch (BankException e) {
            return new Response(e.httpStatus(), e.code() + ": " + e.getMessage());
        } catch (RuntimeException e) {                                              // unexpected bug: generic 500, details only in logs
            return new Response(500, "INTERNAL_ERROR");
        }
    }

    public static void main(String[] args) {
        Check.section("Domain exceptions mapped to HTTP responses");
        TransferService svc = new TransferService();
        Check.eq("happy path", handle(() -> svc.transfer("A1", "A2", 100)), new Response(200, "OK"));
        Check.eq("invalid amount", handle(() -> svc.transfer("A1", "A2", -5)), new Response(400, "INVALID_AMOUNT: amount must be positive, was -5"));
        Check.eq("unknown account", handle(() -> svc.transfer("A1", "ZZ", 1)), new Response(404, "ACCOUNT_NOT_FOUND: account ZZ not found"));
        Check.eq("insufficient funds", handle(() -> svc.transfer("A2", "A1", 1000)), new Response(409, "INSUFFICIENT_FUNDS: account A2 short by 850"));
        svc.repo.dbDown = true;
        Check.eq("storage down", handle(() -> svc.transfer("A1", "A2", 1)), new Response(503, "STORAGE_ERROR: could not read account A1"));
        try { svc.transfer("A1", "A2", 1); } catch (RepositoryException e) {
            Check.eq("translated exception keeps the root cause", e.getCause().getMessage(), "connection refused");
        }
        Check.eq("unexpected bug → generic 500", handle(() -> { throw new NullPointerException(); }), new Response(500, "INTERNAL_ERROR"));
        try { svc.repo.dbDown = false; svc.transfer("A2", "A1", 10_000); } catch (InsufficientFundsException e) {
            Check.eq("exception carries data for the handler", e.shortfall(), 9850L);
        }
        Check.summary();
    }
}
