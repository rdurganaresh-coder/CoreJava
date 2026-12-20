package com.javaprep.modernjava;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExpressionEvaluatorTest {

    @Test
    void evaluatesWithPrecedence() {
        assertEquals(14.0, ExpressionEvaluator.eval(ExpressionEvaluator.parse("2+3*4"), Map.of()), 1e-9);
        assertEquals(20.0, ExpressionEvaluator.eval(ExpressionEvaluator.parse("(2+3)*4"), Map.of()), 1e-9);
        assertEquals(-8.0, ExpressionEvaluator.eval(ExpressionEvaluator.parse("-2^3"), Map.of()), 1e-9);
    }

    @Test
    void derivativeOfPolynomial() {
        var d = ExpressionEvaluator.derive(ExpressionEvaluator.parse("x^3"), "x");
        assertEquals(12.0, ExpressionEvaluator.eval(d, Map.of("x", 2.0)), 1e-9);
    }

    @Test
    void moneyValidates() {
        assertThrows(IllegalArgumentException.class, () -> new RecordsSealedPatternsDemo.Money("1", "INR").plus(new RecordsSealedPatternsDemo.Money("1", "EUR")));
    }
}
