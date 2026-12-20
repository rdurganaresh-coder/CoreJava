package com.javaprep.generics;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GenericsTest {

    @Test
    void stackIsLifo() {
        var stack = new TypeSafeContainers.GenericStack<String>();
        for (int i = 0; i < 100; i++) stack.push("s" + i);
        assertEquals("s99", stack.pop());
        List<Object> rest = new ArrayList<>();
        stack.popAll(rest);
        assertEquals(99, rest.size());
        assertTrue(stack.isEmpty());
    }

    @Test
    void pecsCopyAndMax() {
        List<Number> dest = new ArrayList<>();
        GenericsDemo.copy(dest, List.of(1, 2));
        assertEquals(List.of(1, 2), dest);
        assertEquals("c", GenericsDemo.max(List.of("a", "c", "b")));
    }
}
