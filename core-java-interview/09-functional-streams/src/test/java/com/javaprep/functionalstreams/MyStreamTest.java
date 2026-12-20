package com.javaprep.functionalstreams;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MyStreamTest {

    @Test
    void randomPipelinesMatchJdkStreams() {
        Random r = new Random(1);
        for (int round = 0; round < 500; round++) {
            List<Integer> data = new ArrayList<>();
            for (int i = 0; i < r.nextInt(30); i++) data.add(r.nextInt(20));
            int mod = r.nextInt(3) + 1, lim = r.nextInt(10);
            List<Integer> mine = MyStream.from(data).filter(x -> x % mod == 0).map(x -> x * 3).distinct().sorted(Comparator.reverseOrder()).limit(lim).toList();
            List<Integer> jdk = data.stream().filter(x -> x % mod == 0).map(x -> x * 3).distinct().sorted(Comparator.reverseOrder()).limit(lim).toList();
            assertEquals(jdk, mine);
        }
    }

    @Test
    void optionalMatchesJdk() {
        assertEquals(Optional.of(3).map(x -> x + 1).orElse(0), MyOptional.of(3).map(x -> x + 1).orElse(0));
        assertEquals(Optional.empty().isPresent(), MyOptional.empty().isPresent());
        assertThrows(java.util.NoSuchElementException.class, () -> MyOptional.empty().orElseThrow());
    }

    @Test
    void lambdaMetafactoryProducesWorkingFunction() throws Throwable {
        assertEquals(6, MyLambdaFactory.makeNonCapturing().apply("abc"));
        assertEquals(11, MyLambdaFactory.makeCapturing(10).apply(1));
    }
}
