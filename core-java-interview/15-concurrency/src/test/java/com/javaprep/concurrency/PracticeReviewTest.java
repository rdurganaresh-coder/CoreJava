package com.javaprep.concurrency;

import com.javaprep.common.Check;
import com.javaprep.concurrency.practice.PhilosophersReview;
import com.javaprep.concurrency.practice.ProducerConsumerReview;
import com.javaprep.concurrency.practice.ThreadStatesWalkthrough;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the concurrency-in-practice review programs and fails if any check printed ✘. */
class PracticeReviewTest {

    private static void assertNoFailures(Class<?> program) throws Exception {
        String out = Check.captureMain(program);
        assertTrue(out.contains("checks passed:"), program.getSimpleName() + " did not finish");
        String failures = out.lines().filter(l -> l.contains("✘")).reduce("", (a, b) -> a + b + "\n");
        assertFalse(!failures.isEmpty(), program.getSimpleName() + " failed:\n" + failures);
    }

    @Test
    void threadStatesWalkthrough() throws Exception { assertNoFailures(ThreadStatesWalkthrough.class); }

    @Test
    void philosophersReview() throws Exception { assertNoFailures(PhilosophersReview.class); }

    @Test
    void producerConsumerReview() throws Exception { assertNoFailures(ProducerConsumerReview.class); }
}
