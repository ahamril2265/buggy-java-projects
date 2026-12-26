package com.warehouse.inventory;

public class InsufficientStockException extends RuntimeException {
    public InsufficientStockException(String warehouseId, String sku, int requested, int available) {
        super("Warehouse " + warehouseId + " has " + available + " of " + sku + " available, " + requested + " requested");
    }
}
