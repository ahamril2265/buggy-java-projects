package com.warehouse.model;

/** A sellable item. Weight is per unit, in grams. */
public record Product(String sku, String name, int weightGrams) {
    public Product {
        if (sku == null || sku.isBlank()) throw new IllegalArgumentException("sku is required");
        if (weightGrams <= 0) throw new IllegalArgumentException("weight must be positive");
    }
}
