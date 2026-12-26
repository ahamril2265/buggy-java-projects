package com.warehouse.shipping;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * When a shipment leaves the warehouse.
 *
 * Warehouses ship Monday to Friday. An order allocated on a business day BEFORE the 14:00 cutoff
 * ships the same day. Otherwise (at or after 14:00, or on a weekend) it ships on the next
 * business day.
 */
public class ShipDateCalculator {
    public static final LocalTime CUTOFF = LocalTime.of(14, 0);

    public LocalDate shipDate(LocalDateTime allocatedAt) {
        LocalDate date = allocatedAt.toLocalDate();
        if (!allocatedAt.toLocalTime().isBefore(CUTOFF)) {
            date = date.plusDays(1);
        }
        while (isWeekend(date)) {
            date = date.plusDays(1);
        }
        return date;
    }

    private boolean isWeekend(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }
}
