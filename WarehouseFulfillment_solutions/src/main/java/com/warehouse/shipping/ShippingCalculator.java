package com.warehouse.shipping;

import com.warehouse.packing.Box;

import java.util.List;

/**
 * Carrier cost of a shipment, in cents.
 *
 *   zone 1: distance up to 50 km      base 400 + 100 per kg
 *   zone 2: distance up to 200 km     base 600 + 150 per kg
 *   zone 3: further than 200 km       base 900 + 250 per kg
 *
 * Each box is charged separately. The carrier bills whole kilograms, rounded UP
 * (1001 g bills as 2 kg), and at least 1 kg.
 */
public class ShippingCalculator {

    public int zoneFor(int distanceKm) {
        if (distanceKm < 0) throw new IllegalArgumentException("distance cannot be negative");
        if (distanceKm <= 50) return 1;
        if (distanceKm <= 200) return 2;
        return 3;
    }

    public long billableKg(int weightGrams) {
        if (weightGrams <= 0) throw new IllegalArgumentException("weight must be positive");
        return Math.max(1, (weightGrams + 999) / 1000);
    }

    public long boxCostCents(int weightGrams, int zone) {
        long kg = billableKg(weightGrams);
        return switch (zone) {
            case 1 -> 400 + 100 * kg;
            case 2 -> 600 + 150 * kg;
            case 3 -> 900 + 250 * kg;
            default -> throw new IllegalArgumentException("unknown zone " + zone);
        };
    }

    public long shipmentCostCents(List<Box> boxes, int zone) {
        long total = 0;
        for (Box box : boxes) total += boxCostCents(box.weightGrams(), zone);
        return total;
    }
}
