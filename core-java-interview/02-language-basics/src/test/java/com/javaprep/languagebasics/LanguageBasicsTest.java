package com.javaprep.languagebasics;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LanguageBasicsTest {

    @Test
    void classicSwitchFallsThrough() {
        assertEquals("23d", SwitchDemo.classic(2));
        assertEquals("d", SwitchDemo.classic(42));
    }

    @Test
    void patternSwitch() {
        assertEquals("big int 500", SwitchDemo.describe(500));
        assertEquals("point 1,2", SwitchDemo.describe(new SwitchDemo.Point(1, 2)));
        assertEquals(10.0, SwitchDemo.area(new SwitchDemo.Rect(2, 5)), 1e-9);
    }

    @Test
    void arithmeticTraps() {
        byte b = 10;
        b += 120;
        assertEquals(-126, b);
        assertEquals(-4, Math.floorDiv(-7, 2));
        assertEquals(2, 1 << 33);
    }
}
