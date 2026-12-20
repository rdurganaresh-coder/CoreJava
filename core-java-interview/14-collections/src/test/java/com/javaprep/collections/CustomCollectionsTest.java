package com.javaprep.collections;

import com.javaprep.common.Check;
import com.javaprep.collections.custom.CustomHashMap;
import com.javaprep.collections.custom.MyArrayDeque;
import com.javaprep.collections.custom.MyArrayDequeModern;
import com.javaprep.collections.custom.MyArrayList;
import com.javaprep.collections.custom.MyBlockingQueue;
import com.javaprep.collections.custom.MyConcurrentHashMap;
import com.javaprep.collections.custom.MyCopyOnWriteArrayList;
import com.javaprep.collections.custom.MyGatherers;
import com.javaprep.collections.custom.MyHashSet;
import com.javaprep.collections.custom.MyImmutableCollections;
import com.javaprep.collections.custom.MyLazyCollections;
import com.javaprep.collections.custom.MyLinkedHashMap;
import com.javaprep.collections.custom.MyLinkedList;
import com.javaprep.collections.custom.MyPriorityQueue;
import com.javaprep.collections.custom.MyStackAndQueue;
import com.javaprep.collections.custom.MyTreeMap;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs every from-scratch implementation's self-verifying main() and fails if any check printed ✘.
 * Lines marked (UNSAFE) demonstrate a deliberately broken baseline (plain HashMap under concurrency) and are ignored.
 */
class CustomCollectionsTest {

    private static void assertNoFailures(Class<?> program) throws Exception {
        String out = Check.captureMain(program);
        assertTrue(!out.isBlank(), program.getSimpleName() + " printed nothing");
        String failures = out.lines().filter(l -> l.contains("✘") && !l.contains("(UNSAFE)")).reduce("", (a, b) -> a + b + "\n");
        assertFalse(!failures.isEmpty(), program.getSimpleName() + " failed:\n" + failures);
    }

    @Test
    void customHashMapSelfChecksPass() throws Exception { assertNoFailures(CustomHashMap.class); }

    @Test
    void myArrayDequeSelfChecksPass() throws Exception { assertNoFailures(MyArrayDeque.class); }

    @Test
    void myArrayDequeModernSelfChecksPass() throws Exception { assertNoFailures(MyArrayDequeModern.class); }

    @Test
    void myArrayListSelfChecksPass() throws Exception { assertNoFailures(MyArrayList.class); }

    @Test
    void myBlockingQueueSelfChecksPass() throws Exception { assertNoFailures(MyBlockingQueue.class); }

    @Test
    void myConcurrentHashMapSelfChecksPass() throws Exception { assertNoFailures(MyConcurrentHashMap.class); }

    @Test
    void myCopyOnWriteArrayListSelfChecksPass() throws Exception { assertNoFailures(MyCopyOnWriteArrayList.class); }

    @Test
    void myGatherersSelfChecksPass() throws Exception { assertNoFailures(MyGatherers.class); }

    @Test
    void myHashSetSelfChecksPass() throws Exception { assertNoFailures(MyHashSet.class); }

    @Test
    void myImmutableCollectionsSelfChecksPass() throws Exception { assertNoFailures(MyImmutableCollections.class); }

    @Test
    void myLazyCollectionsSelfChecksPass() throws Exception { assertNoFailures(MyLazyCollections.class); }

    @Test
    void myLinkedHashMapSelfChecksPass() throws Exception { assertNoFailures(MyLinkedHashMap.class); }

    @Test
    void myLinkedListSelfChecksPass() throws Exception { assertNoFailures(MyLinkedList.class); }

    @Test
    void myPriorityQueueSelfChecksPass() throws Exception { assertNoFailures(MyPriorityQueue.class); }

    @Test
    void myStackAndQueueSelfChecksPass() throws Exception { assertNoFailures(MyStackAndQueue.class); }

    @Test
    void myTreeMapSelfChecksPass() throws Exception { assertNoFailures(MyTreeMap.class); }
}
