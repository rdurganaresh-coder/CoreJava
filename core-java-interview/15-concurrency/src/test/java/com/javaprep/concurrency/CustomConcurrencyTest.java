package com.javaprep.concurrency;

import com.javaprep.common.Check;
import com.javaprep.concurrency.custom.MyAQS;
import com.javaprep.concurrency.custom.MyCyclicBarrier;
import com.javaprep.concurrency.custom.MyDeadlockDetector;
import com.javaprep.concurrency.custom.MyForkJoinPool;
import com.javaprep.concurrency.custom.MyFutures;
import com.javaprep.concurrency.custom.MyLockFree;
import com.javaprep.concurrency.custom.MySpinLocks;
import com.javaprep.concurrency.custom.MyStructuredConcurrency;
import com.javaprep.concurrency.custom.MyThreadLocal;
import com.javaprep.concurrency.custom.MyThreadPoolExecutor;
import com.javaprep.concurrency.custom.MyVirtualThreads;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs every from-scratch implementation's self-verifying main() and fails if any check printed ✘.
 * MyVirtualThreads needs --add-exports java.base/jdk.internal.vm=ALL-UNNAMED (configured in this module's surefire argLine).
 */
class CustomConcurrencyTest {

    private static void assertNoFailures(Class<?> program) throws Exception {
        String out = Check.captureMain(program);
        assertTrue(!out.isBlank(), program.getSimpleName() + " printed nothing");
        String failures = out.lines().filter(l -> l.contains("✘") && !l.contains("(UNSAFE)")).reduce("", (a, b) -> a + b + "\n");
        assertFalse(!failures.isEmpty(), program.getSimpleName() + " failed:\n" + failures);
    }

    @Test
    void myAQSSelfChecksPass() throws Exception { assertNoFailures(MyAQS.class); }

    @Test
    void myCyclicBarrierSelfChecksPass() throws Exception { assertNoFailures(MyCyclicBarrier.class); }

    @Test
    void myDeadlockDetectorSelfChecksPass() throws Exception { assertNoFailures(MyDeadlockDetector.class); }

    @Test
    void myForkJoinPoolSelfChecksPass() throws Exception { assertNoFailures(MyForkJoinPool.class); }

    @Test
    void myFuturesSelfChecksPass() throws Exception { assertNoFailures(MyFutures.class); }

    @Test
    void myLockFreeSelfChecksPass() throws Exception { assertNoFailures(MyLockFree.class); }

    @Test
    void mySpinLocksSelfChecksPass() throws Exception { assertNoFailures(MySpinLocks.class); }

    @Test
    void myStructuredConcurrencySelfChecksPass() throws Exception { assertNoFailures(MyStructuredConcurrency.class); }

    @Test
    void myThreadLocalSelfChecksPass() throws Exception { assertNoFailures(MyThreadLocal.class); }

    @Test
    void myThreadPoolExecutorSelfChecksPass() throws Exception { assertNoFailures(MyThreadPoolExecutor.class); }

    @Test
    void myVirtualThreadsSelfChecksPass() throws Exception { assertNoFailures(MyVirtualThreads.class); }
}
