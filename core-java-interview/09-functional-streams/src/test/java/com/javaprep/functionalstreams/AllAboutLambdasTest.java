package com.javaprep.functionalstreams;

import com.javaprep.common.Check;
import com.javaprep.functionalstreams.allaboutlambdas.AdvancedCollectorsDemo;
import com.javaprep.functionalstreams.allaboutlambdas.DefaultMethodsDemo;
import com.javaprep.functionalstreams.allaboutlambdas.FunctionCatalogDemo;
import com.javaprep.functionalstreams.allaboutlambdas.LambdaBasicsDemo;
import com.javaprep.functionalstreams.allaboutlambdas.MethodReferencesDemo;
import com.javaprep.functionalstreams.allaboutlambdas.StreamOperationsDemo;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs every AllAboutLambdas demo and fails if any of its checks printed ✘. */
class AllAboutLambdasTest {

    @ParameterizedTest
    @ValueSource(classes = {LambdaBasicsDemo.class, DefaultMethodsDemo.class, FunctionCatalogDemo.class,
            MethodReferencesDemo.class, StreamOperationsDemo.class, AdvancedCollectorsDemo.class})
    void demoPrintsNoFailedChecks(Class<?> demo) throws Exception {
        String out = Check.captureMain(demo);
        assertTrue(out.contains("checks passed:"), demo.getSimpleName() + " did not finish");
        assertFalse(out.contains("✘"), () -> demo.getSimpleName() + " has failing checks:\n" + out);
    }
}
