package com.javaprep.designpatterns;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DesignPatternsTest {

    @Test
    void singletonsAreUnique() {
        assertSame(CreationalPatterns.Holder.get(), CreationalPatterns.Holder.get());
        assertSame(CreationalPatterns.DoubleChecked.get(), CreationalPatterns.DoubleChecked.get());
    }

    @Test
    void stateMachineRejectsIllegalTransitions() {
        assertEquals(BehavioralPatterns.OrderState.SHIPPED, BehavioralPatterns.OrderState.CREATED.pay().ship());
        assertThrows(IllegalStateException.class, () -> BehavioralPatterns.OrderState.DELIVERED.cancel());
    }

    @Test
    void parkingLotPricesAndFrees() {
        var clock = new ParkingLotDesign.MutableClock();
        var lot = new ParkingLotDesign.ParkingLot(1, Map.of(ParkingLotDesign.SpotSize.MEDIUM, 1), new ParkingLotDesign.HourlyPricing(), clock);
        var t = lot.park(new ParkingLotDesign.Vehicle("A", ParkingLotDesign.VehicleType.CAR)).orElseThrow();
        assertTrue(lot.park(new ParkingLotDesign.Vehicle("B", ParkingLotDesign.VehicleType.CAR)).isEmpty());
        clock.advance(Duration.ofMinutes(61));
        assertEquals(80L, lot.exit(t.id()).amountRupees());
        assertEquals(1, lot.free(ParkingLotDesign.SpotSize.MEDIUM));
    }
}
