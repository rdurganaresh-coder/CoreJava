package com.javaprep.modernjava;

import com.javaprep.common.Check;

import java.util.Map;

/**
 * Data-oriented programming: an arithmetic expression language as a sealed hierarchy of records,
 * with a recursive-descent parser, evaluator, simplifier, pretty-printer and derivative — all written
 * with exhaustive pattern-matching switches instead of the Visitor pattern.
 */
public final class ExpressionEvaluator {
    private ExpressionEvaluator() { }

    public sealed interface Expr permits Num, Var, Add, Mul, Neg, Pow { }
    public record Num(double value) implements Expr { }
    public record Var(String name) implements Expr { }
    public record Add(Expr left, Expr right) implements Expr { }
    public record Mul(Expr left, Expr right) implements Expr { }
    public record Neg(Expr inner) implements Expr { }
    public record Pow(Expr base, int exponent) implements Expr { }

    public static double eval(Expr e, Map<String, Double> env) {
        return switch (e) {
            case Num n -> n.value();
            case Var v -> {
                Double val = env.get(v.name());
                if (val == null) throw new IllegalArgumentException("unbound variable " + v.name());
                yield val;
            }
            case Add(var l, var r) -> eval(l, env) + eval(r, env);
            case Mul(var l, var r) -> eval(l, env) * eval(r, env);
            case Neg(var inner) -> -eval(inner, env);
            case Pow(var b, var n) -> Math.pow(eval(b, env), n);
        };
    }

    public static Expr simplify(Expr e) {
        Expr s = switch (e) {
            case Add(var l, var r) -> new Add(simplify(l), simplify(r));
            case Mul(var l, var r) -> new Mul(simplify(l), simplify(r));
            case Neg(var i) -> new Neg(simplify(i));
            case Pow(var b, var n) -> new Pow(simplify(b), n);
            case Num n -> n;
            case Var v -> v;
        };
        return switch (s) {
            case Add(Num(var a), Num(var b)) -> new Num(a + b);
            case Mul(Num(var a), Num(var b)) -> new Num(a * b);
            case Add(Num(var z), var r) when z == 0 -> r;
            case Add(var l, Num(var z)) when z == 0 -> l;
            case Mul(Num(var z), var r) when z == 0 -> new Num(0);
            case Mul(var l, Num(var z)) when z == 0 -> new Num(0);
            case Mul(Num(var one), var r) when one == 1 -> r;
            case Mul(var l, Num(var one)) when one == 1 -> l;
            case Neg(Neg(var inner)) -> inner;
            case Neg(Num(var v)) -> new Num(-v);
            case Pow(var b, var n) when n == 0 -> new Num(1);
            case Pow(var b, var n) when n == 1 -> b;
            default -> s;
        };
    }

    /** d/dx of an expression. */
    public static Expr derive(Expr e, String x) {
        return switch (e) {
            case Num n -> new Num(0);
            case Var v -> new Num(v.name().equals(x) ? 1 : 0);
            case Add(var l, var r) -> new Add(derive(l, x), derive(r, x));
            case Mul(var l, var r) -> new Add(new Mul(derive(l, x), r), new Mul(l, derive(r, x)));   // product rule
            case Neg(var i) -> new Neg(derive(i, x));
            case Pow(var b, var n) -> new Mul(new Mul(new Num(n), new Pow(b, n - 1)), derive(b, x));  // power + chain rule
        };
    }

    public static String show(Expr e) {
        return switch (e) {
            case Num n -> n.value() == Math.floor(n.value()) ? String.valueOf((long) n.value()) : String.valueOf(n.value());
            case Var v -> v.name();
            case Add(var l, var r) -> "(" + show(l) + " + " + show(r) + ")";
            case Mul(var l, var r) -> show(l) + "*" + show(r);
            case Neg(var i) -> "-" + show(i);
            case Pow(var b, var n) -> show(b) + "^" + n;
        };
    }

    /** Recursive-descent parser: expr := term ('+' term | '-' term)* ; term := factor ('*' factor)* ; factor := unary ('^' int)? */
    public static Expr parse(String src) {
        return new Object() {
            int pos;
            final String s = src.replace(" ", "");
            Expr expr() {
                Expr left = term();
                while (pos < s.length() && (s.charAt(pos) == '+' || s.charAt(pos) == '-')) {
                    char op = s.charAt(pos++);
                    Expr right = term();
                    left = op == '+' ? new Add(left, right) : new Add(left, new Neg(right));
                }
                return left;
            }
            Expr term() {
                Expr left = factor();
                while (pos < s.length() && s.charAt(pos) == '*') { pos++; left = new Mul(left, factor()); }
                return left;
            }
            Expr factor() {
                Expr base = unary();
                if (pos < s.length() && s.charAt(pos) == '^') {
                    pos++;
                    int start = pos;
                    while (pos < s.length() && Character.isDigit(s.charAt(pos))) pos++;
                    return new Pow(base, Integer.parseInt(s.substring(start, pos)));
                }
                return base;
            }
            Expr unary() {
                char c = s.charAt(pos);
                if (c == '-') { pos++; return new Neg(unary()); }
                if (c == '(') { pos++; Expr e = expr(); expect(')'); return e; }
                if (Character.isLetter(c)) { int st = pos; while (pos < s.length() && Character.isLetter(s.charAt(pos))) pos++; return new Var(s.substring(st, pos)); }
                int st = pos;
                while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
                if (st == pos) throw new IllegalArgumentException("unexpected '" + c + "' at " + pos);
                return new Num(Double.parseDouble(s.substring(st, pos)));
            }
            void expect(char c) { if (pos >= s.length() || s.charAt(pos++) != c) throw new IllegalArgumentException("expected " + c); }
            Expr parseAll() { Expr e = expr(); if (pos != s.length()) throw new IllegalArgumentException("trailing input at " + pos); return e; }
        }.parseAll();
    }

    public static void main(String[] args) {
        Check.section("Sealed records + pattern matching: an expression language");
        Expr e = parse("2*x^2 + 3*x - 5");
        Check.eq("parsed structure (left-associative, minus becomes + Neg)", show(e), "((2*x^2 + 3*x) + -5)");
        Check.eq("eval at x=2", eval(e, Map.of("x", 2.0)), 9.0);
        Check.eq("eval (1+2)*(3+4)", eval(parse("(1+2)*(3+4)"), Map.of()), 21.0);
        Check.eq("simplify 0*y + 1*(x+0)", show(simplify(parse("0*y + 1*(x+0)"))), "x");
        Check.eq("simplify --x", show(simplify(parse("--x"))), "x");
        Expr d = simplify(derive(e, "x"));
        Check.eq("d/dx (2x² + 3x − 5) evaluated at x=2 → 4x+3 = 11", eval(d, Map.of("x", 2.0)), 11.0);
        Check.eq("derivative of a constant simplifies to 0", show(simplify(derive(parse("7*y"), "x"))), "0");
        Check.throwsEx("unbound variable", IllegalArgumentException.class, () -> eval(parse("x+z"), Map.of("x", 1.0)));
        Check.throwsEx("syntax error", IllegalArgumentException.class, () -> parse("2*(3+4"));
        Check.eq("records give structural equality for free", parse("x+1").equals(new Add(new Var("x"), new Num(1))), true);
        Check.summary();
    }
}
