package com.warehouse.fulfillment;

import com.warehouse.packing.Box;

import java.time.LocalDate;
import java.util.List;

/** Everything one warehouse sends for one order. */
public record Shipment(String orderId, String warehouseId, int zone, List<Box> boxes, long costCents, LocalDate shipDate) {
    public Shipment {
        boxes = List.copyOf(boxes);
    }
}
