package com.javaprep.oop;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OopTest {

    @Test
    void employeeIsReallyImmutable() {
        List<String> skills = new ArrayList<>(List.of("java"));
        Date joined = new Date(0);
        var e = new ImmutableClassDesign.Employee("Ravi", joined, skills, Map.of());
        skills.add("x");
        joined.setTime(5);
        e.joined().setTime(9);
        assertEquals(List.of("java"), e.skills());
        assertEquals(0L, e.joined().getTime());
        assertThrows(UnsupportedOperationException.class, () -> e.skills().add("y"));
    }

    @Test
    void recordCompactConstructorCopies() {
        List<String> skills = new ArrayList<>(List.of("a"));
        var r = new ImmutableClassDesign.EmployeeRecord("Anu", LocalDate.EPOCH, skills);
        skills.add("b");
        assertEquals(1, r.skills().size());
        assertThrows(IllegalArgumentException.class, () -> new ImmutableClassDesign.EmployeeRecord("", LocalDate.EPOCH, List.of()));
    }

    @Test
    void contractCheckerFindsViolations() {
        var p = new EqualsHashCodeContract.Point(1, 1);
        assertTrue(EqualsHashCodeContract.violations(p, new EqualsHashCodeContract.Point(1, 1), new EqualsHashCodeContract.Point(1, 1)).isEmpty());
        assertEquals(Set.of("transitive"), EqualsHashCodeContract.violations(
                new EqualsHashCodeContract.Fuzzy(1), new EqualsHashCodeContract.Fuzzy(2), new EqualsHashCodeContract.Fuzzy(3)));
    }

    @Test
    void sealedTollIsExhaustive() {
        assertEquals("car 5", InterfacesDemo.toll(new InterfacesDemo.Car(4)));
        assertEquals("bike 0", InterfacesDemo.toll(new InterfacesDemo.EBike()));
    }
}
