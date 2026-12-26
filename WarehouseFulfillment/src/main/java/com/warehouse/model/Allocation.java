package com.warehouse.model;

/** `quantity` units of `sku` reserved for an order in warehouse `warehouseId`. */
public record Allocation(String warehouseId, String sku, int quantity) {
    public Allocation {
        if (quantity <= 0) throw new IllegalArgumentException("allocation quantity must be positive");
    }
}
