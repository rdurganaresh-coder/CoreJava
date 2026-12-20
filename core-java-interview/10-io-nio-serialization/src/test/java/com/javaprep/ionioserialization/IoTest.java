package com.javaprep.ionioserialization;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class IoTest {

    @Test
    void tailAndMerge() throws Exception {
        Path dir = Files.createTempDirectory("iotest");
        Path a = Files.write(dir.resolve("a"), List.of("1", "3", "5"));
        Path b = Files.write(dir.resolve("b"), List.of("2", "4"));
        Path out = dir.resolve("out");
        FileProblems.mergeSorted(List.of(a, b), out);
        assertEquals(List.of("1", "2", "3", "4", "5"), Files.readAllLines(out));
        assertEquals(List.of("4", "5"), FileProblems.tail(out, 2));
    }

    @Test
    void serializationRules() throws Exception {
        SerializationDemo.User u = SerializationDemo.read(SerializationDemo.write(new SerializationDemo.User("x", "pw")));
        assertNull(u.password);
        assertSame(SerializationDemo.Config.INSTANCE, SerializationDemo.read(SerializationDemo.write(SerializationDemo.Config.INSTANCE)));
    }

    @Test
    void csv() {
        assertEquals(List.of("a", "b,c"), FileProblems.parseCsvLine("a,\"b,c\""));
    }
}
