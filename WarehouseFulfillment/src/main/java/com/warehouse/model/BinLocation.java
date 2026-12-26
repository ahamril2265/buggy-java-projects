package com.warehouse.model;

/** Where a SKU is stored inside a warehouse. Pickers walk aisles in ascending order, shelves bottom-up. */
public record BinLocation(int aisle, int shelf) implements Comparable<BinLocation> {
    @Override
    public int compareTo(BinLocation other) {
        int byAisle = Integer.compare(aisle, other.aisle);
        return byAisle != 0 ? byAisle : Integer.compare(shelf, other.shelf);
    }

    @Override
    public String toString() {
        return String.format("A%02d-S%d", aisle, shelf);
    }
}
