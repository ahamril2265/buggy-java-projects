package com.warehouse.grader;

import com.warehouse.shipping.ShipDateCalculator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Ship date")
class ShipDateTest extends GraderTest {

    private final ShipDateCalculator calc = new ShipDateCalculator();

    @Test
    @Points(3)
    @DisplayName("before the 14:00 cutoff ships today, at the cutoff ships tomorrow")
    void cutoff() {
        assertEquals(MONDAY, calc.shipDate(MONDAY.atTime(13, 59)), "Monday 13:59");
        assertEquals(MONDAY.plusDays(1), calc.shipDate(MONDAY.atTime(14, 0)), "Monday 14:00");
    }

    @Test
    @Points(4)
    @DisplayName("Friday after the cutoff ships on Monday")
    void fridayAfterCutoff() {
        assertEquals(MONDAY.plusDays(7), calc.shipDate(MONDAY.plusDays(4).atTime(15, 0)), "Friday 15:00");
    }

    @Test
    @Points(3)
    @DisplayName("weekend orders ship on Monday")
    void weekend() {
        assertEquals(MONDAY.plusDays(7), calc.shipDate(MONDAY.plusDays(5).atTime(10, 0)), "Saturday 10:00");
        assertEquals(MONDAY.plusDays(7), calc.shipDate(MONDAY.plusDays(6).atTime(18, 0)), "Sunday 18:00");
    }
}
