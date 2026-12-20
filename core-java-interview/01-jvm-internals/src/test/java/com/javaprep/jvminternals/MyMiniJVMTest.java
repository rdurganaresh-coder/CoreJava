package com.javaprep.jvminternals;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MyMiniJVMTest {

    @Test
    void factorialLoopMatchesJava() {
        MyMiniJVM vm = new MyMiniJVM();
        int m = vm.define(MyMiniJVM.factorialLoop());
        int expected = 1;
        for (int n = 1; n <= 12; n++) {
            expected *= n;
            assertEquals(expected, vm.run(m, n));
        }
    }

    @Test
    void recursiveFibonacciUsesOneFramePerLevel() {
        MyMiniJVM vm = new MyMiniJVM();
        int m = vm.define(MyMiniJVM.fibRecursive(0));
        assertEquals(55, vm.run(m, 10));
        assertEquals(10, vm.maxFrameDepth());
    }

    @Test
    void infiniteRecursionOverflows() {
        MyMiniJVM vm = new MyMiniJVM();
        int m = vm.define(new MyMiniJVM.Method("loop", 1, 1, java.util.List.of(
                new MyMiniJVM.Insn(MyMiniJVM.Op.ILOAD, 0, 0),
                new MyMiniJVM.Insn(MyMiniJVM.Op.INVOKE, 0, 0),
                new MyMiniJVM.Insn(MyMiniJVM.Op.IRETURN, 0, 0))));
        assertThrows(StackOverflowError.class, () -> vm.run(m, 0));
    }
}
