package com.javaprep.concurrency;

import com.javaprep.common.Check;
import com.javaprep.concurrency.forkjoin.ForkJoinExamples;
import com.javaprep.concurrency.questions100.CacheAndFalseSharing;
import com.javaprep.concurrency.questions100.Questions100Demo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the programs ported from the CoreJava-Part1-main repositories (see PORTED-SOURCES.md at the
 * project root) and fails if any check printed ✘. Add each newly ported program here.
 */
class PortedExamplesTest {

    private static void assertNoFailures(Class<?> program) throws Exception {
        String out = Check.captureMain(program);
        assertTrue(out.contains("checks passed:"), program.getSimpleName() + " did not finish");
        String failures = out.lines().filter(l -> l.contains("✘")).reduce("", (a, b) -> a + b + "\n");
        assertFalse(!failures.isEmpty(), program.getSimpleName() + " failed:\n" + failures);
    }

    // ---- 100-Java-Concurrency-questions-master ----
    @Test void questions100Demo() throws Exception { assertNoFailures(Questions100Demo.class); }
    @Test void cacheAndFalseSharing() throws Exception { assertNoFailures(CacheAndFalseSharing.class); }

    // ---- fork-and-join-examples ----
    @Test void forkJoinExamples() throws Exception { assertNoFailures(ForkJoinExamples.class); }
}
