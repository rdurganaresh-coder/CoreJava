package com.javaprep.exceptions;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExceptionsTest {

    @Test
    void finallySemantics() {
        assertEquals(1, ExceptionsDemo.returnsOne());
        assertEquals(2, ExceptionsDemo.finallyWins());
        assertEquals(3, ExceptionsDemo.swallowed());
        assertEquals(List.of(9), ExceptionsDemo.mutableResult());
    }

    @Test
    void tryWithResourcesSuppressesCloseFailures() {
        Throwable t = TryWithResourcesDesugared.withTwr(true, true);
        assertEquals("body failed using B", t.getMessage());
        assertEquals(2, t.getSuppressed().length);
    }

    @Test
    void transferRules() {
        var svc = new BankingExceptionHierarchy.TransferService();
        var e = assertThrows(BankingExceptionHierarchy.InsufficientFundsException.class, () -> svc.transfer("A2", "A1", 60));
        assertEquals(10L, e.shortfall());
        assertThrows(BankingExceptionHierarchy.InvalidAmountException.class, () -> svc.transfer("A1", "A2", 0));
    }
}
