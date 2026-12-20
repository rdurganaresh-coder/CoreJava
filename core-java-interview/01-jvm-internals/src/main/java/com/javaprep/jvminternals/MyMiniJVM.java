package com.javaprep.jvminternals;

import com.javaprep.common.Check;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * A tiny stack-based virtual machine that works the way the JVM's interpreter does:
 * <ul>
 *   <li>every method call pushes a FRAME with its own local-variable array and operand stack</li>
 *   <li>instructions pop operands from the operand stack and push results</li>
 *   <li>a program counter (pc) per frame; branches change the pc</li>
 *   <li>INVOKE pops the arguments into the callee's locals; IRETURN pushes the result onto the caller's stack</li>
 * </ul>
 * The instruction names mirror real JVM bytecodes (iconst, iload, istore, iadd, if_icmpge, goto, invokestatic, ireturn).
 */
public class MyMiniJVM {

    public enum Op { ICONST, ILOAD, ISTORE, IADD, ISUB, IMUL, IINC, IF_ICMPGE, IF_ICMPGT, GOTO, INVOKE, IRETURN, PRINT }

    /** One instruction: an opcode plus up to two operands (like a constant-pool index or a local slot). */
    public record Insn(Op op, int a, int b) {
        static Insn of(Op op) { return new Insn(op, 0, 0); }
        static Insn of(Op op, int a) { return new Insn(op, a, 0); }
        static Insn of(Op op, int a, int b) { return new Insn(op, a, b); }
    }

    /** A "method": bytecode plus the size of its local-variable array (like max_locals in a Code attribute). */
    public record Method(String name, int argCount, int maxLocals, List<Insn> code) { }

    /** A stack frame: locals + operand stack + pc, exactly the JVM's per-call structure. */
    static final class Frame {
        final Method method;
        final int[] locals;
        final Deque<Integer> stack = new ArrayDeque<>();
        int pc;
        Frame(Method m) { method = m; locals = new int[m.maxLocals()]; }
    }

    private final List<Method> methods = new ArrayList<>();
    private final StringBuilder out = new StringBuilder();
    private long executed;
    private int maxDepth;

    public int define(Method m) { methods.add(m); return methods.size() - 1; }

    public String output() { return out.toString(); }

    public long instructionsExecuted() { return executed; }

    public int maxFrameDepth() { return maxDepth; }

    /** Runs method #index with the given arguments and returns its int result. */
    public int run(int index, int... args) {
        Deque<Frame> callStack = new ArrayDeque<>();           // the "JVM stack" of this thread
        Frame f = new Frame(methods.get(index));
        System.arraycopy(args, 0, f.locals, 0, args.length);
        callStack.push(f);
        while (true) {
            maxDepth = Math.max(maxDepth, callStack.size());
            Insn in = f.method.code().get(f.pc++);
            executed++;
            switch (in.op()) {
                case ICONST -> f.stack.push(in.a());
                case ILOAD -> f.stack.push(f.locals[in.a()]);
                case ISTORE -> f.locals[in.a()] = f.stack.pop();
                case IADD -> f.stack.push(f.stack.pop() + f.stack.pop());
                case IMUL -> f.stack.push(f.stack.pop() * f.stack.pop());
                case ISUB -> { int right = f.stack.pop(), left = f.stack.pop(); f.stack.push(left - right); }
                case IINC -> f.locals[in.a()] += in.b();
                case IF_ICMPGE -> { int r = f.stack.pop(), l = f.stack.pop(); if (l >= r) f.pc = in.a(); }
                case IF_ICMPGT -> { int r = f.stack.pop(), l = f.stack.pop(); if (l > r) f.pc = in.a(); }
                case GOTO -> f.pc = in.a();
                case PRINT -> out.append(f.stack.pop()).append(' ');
                case INVOKE -> {                                    // like invokestatic
                    Method callee = methods.get(in.a());
                    Frame nf = new Frame(callee);
                    for (int i = callee.argCount() - 1; i >= 0; i--) nf.locals[i] = f.stack.pop();
                    if (callStack.size() > 10_000) throw new StackOverflowError("mini-JVM stack overflow");
                    callStack.push(nf);
                    f = nf;
                }
                case IRETURN -> {
                    int result = f.stack.pop();
                    callStack.pop();
                    if (callStack.isEmpty()) return result;
                    f = callStack.peek();
                    f.stack.push(result);
                }
            }
        }
    }

    // ---------- sample programs, written the way javac would compile them ----------

    /** int factorial(int n) { int r = 1; for (int i = 2; i <= n; i++) r *= i; return r; } */
    public static Method factorialLoop() {
        return new Method("factorial", 1, 3, List.of(
                Insn.of(Op.ICONST, 1), Insn.of(Op.ISTORE, 1),        // 0,1: r = 1
                Insn.of(Op.ICONST, 2), Insn.of(Op.ISTORE, 2),        // 2,3: i = 2
                Insn.of(Op.ILOAD, 2), Insn.of(Op.ILOAD, 0),          // 4,5: push i, n
                Insn.of(Op.IF_ICMPGT, 14),                           // 6:   if i > n goto 14
                Insn.of(Op.ILOAD, 1), Insn.of(Op.ILOAD, 2),          // 7,8
                Insn.of(Op.IMUL), Insn.of(Op.ISTORE, 1),             // 9,10: r = r * i
                Insn.of(Op.IINC, 2, 1),                              // 11:  i++
                Insn.of(Op.GOTO, 4),                                 // 12
                Insn.of(Op.GOTO, 4),                                 // 13 (unreachable padding)
                Insn.of(Op.ILOAD, 1), Insn.of(Op.IRETURN)));         // 14,15: return r
    }

    /** int fib(int n) { if (n < 2) return n; return fib(n - 1) + fib(n - 2); }  (selfIndex = this method's index) */
    public static Method fibRecursive(int selfIndex) {
        return new Method("fib", 1, 1, List.of(
                Insn.of(Op.ILOAD, 0), Insn.of(Op.ICONST, 2),         // 0,1
                Insn.of(Op.IF_ICMPGE, 5),                            // 2: if n >= 2 goto 5
                Insn.of(Op.ILOAD, 0), Insn.of(Op.IRETURN),           // 3,4: return n
                Insn.of(Op.ILOAD, 0), Insn.of(Op.ICONST, 1), Insn.of(Op.ISUB),
                Insn.of(Op.INVOKE, selfIndex),                       // fib(n-1)
                Insn.of(Op.ILOAD, 0), Insn.of(Op.ICONST, 2), Insn.of(Op.ISUB),
                Insn.of(Op.INVOKE, selfIndex),                       // fib(n-2)
                Insn.of(Op.IADD), Insn.of(Op.IRETURN)));
    }

    public static void main(String[] args) {
        Check.section("Mini JVM: stack frames, operand stack, bytecode");
        MyMiniJVM vm = new MyMiniJVM();
        int fact = vm.define(factorialLoop());
        Check.eq("factorial(5) via loop bytecode", vm.run(fact, 5), 120);
        Check.eq("factorial(10)", vm.run(fact, 10), 3_628_800);

        MyMiniJVM vm2 = new MyMiniJVM();
        int fib = vm2.define(fibRecursive(0));
        Check.eq("fib(20) via recursive INVOKE/IRETURN", vm2.run(fib, 20), 6765);
        Check.show("instructions executed for fib(20)", String.format("%,d", vm2.instructionsExecuted()));
        Check.eq("max frame depth for fib(20) = n frames", vm2.maxFrameDepth(), 20);

        MyMiniJVM vm3 = new MyMiniJVM();
        int print = vm3.define(new Method("main", 0, 0, List.of(
                Insn.of(Op.ICONST, 2), Insn.of(Op.ICONST, 3), Insn.of(Op.IADD), Insn.of(Op.PRINT),     // print 2+3
                Insn.of(Op.ICONST, 7), Insn.of(Op.ICONST, 4), Insn.of(Op.ISUB), Insn.of(Op.PRINT),     // print 7-4 (operand order!)
                Insn.of(Op.ICONST, 0), Insn.of(Op.IRETURN))));
        vm3.run(print);
        Check.eq("PRINT output (shows ISUB pops right operand first)", vm3.output().trim(), "5 3");

        MyMiniJVM vm4 = new MyMiniJVM();
        int inf = vm4.define(new Method("forever", 1, 1, List.of(Insn.of(Op.ILOAD, 0), Insn.of(Op.INVOKE, 0), Insn.of(Op.IRETURN))));
        Check.throwsEx("unbounded recursion overflows the frame stack", StackOverflowError.class, () -> vm4.run(inf, 1));
        Check.summary();
    }
}
