package com.warehouse.inventory;

import com.warehouse.model.BinLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Stock per (warehouse, SKU).
 *
 *   onHand    - units physically on the shelf
 *   reserved  - units promised to allocated orders that have not shipped yet
 *   available - onHand - reserved: what new orders may still take
 *
 * reserve() and release() move units between available and reserved; consume() removes shipped
 * units from both onHand and reserved; restock() adds to onHand.
 */
public class InventoryService {

    private record Key(String warehouseId, String sku) {}

    private static final class Stock {
        int onHand;
        int reserved;
        BinLocation bin;
    }

    private final Map<Key, Stock> stock = new HashMap<>();

    /** Register a SKU in a warehouse with its bin location and initial quantity. */
    public void addStock(String warehouseId, String sku, int quantity, BinLocation bin) {
        if (quantity < 0) throw new IllegalArgumentException("quantity cannot be negative");
        Stock s = stock.computeIfAbsent(new Key(warehouseId, sku), k -> new Stock());
        s.onHand += quantity;
        s.bin = bin;
    }

    public void restock(String warehouseId, String sku, int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException("restock quantity must be positive");
        Stock s = stock.get(new Key(warehouseId, sku));
        if (s == null) throw new IllegalArgumentException(sku + " is not stocked in " + warehouseId);
        s.onHand += quantity;
    }

    public int onHand(String warehouseId, String sku) {
        Stock s = stock.get(new Key(warehouseId, sku));
        return s == null ? 0 : s.onHand;
    }

    public int reserved(String warehouseId, String sku) {
        Stock s = stock.get(new Key(warehouseId, sku));
        return s == null ? 0 : s.reserved;
    }

    public int available(String warehouseId, String sku) {
        Stock s = stock.get(new Key(warehouseId, sku));
        return s == null ? 0 : s.onHand - s.reserved;
    }

    public BinLocation binOf(String warehouseId, String sku) {
        Stock s = stock.get(new Key(warehouseId, sku));
        if (s == null) throw new IllegalArgumentException(sku + " is not stocked in " + warehouseId);
        return s.bin;
    }

    public void reserve(String warehouseId, String sku, int quantity) {
        int available = available(warehouseId, sku);
        if (quantity > available) throw new InsufficientStockException(warehouseId, sku, quantity, available);
        stock.get(new Key(warehouseId, sku)).reserved += quantity;
    }

    public void release(String warehouseId, String sku, int quantity) {
        Stock s = stock.get(new Key(warehouseId, sku));
        if (s == null || quantity > s.reserved) {
            throw new IllegalStateException("Cannot release " + quantity + " of " + sku + " in " + warehouseId);
        }
        s.reserved -= quantity;
    }

    /** The units left the building: remove them from the shelf and from the reservation. */
    public void consume(String warehouseId, String sku, int quantity) {
        Stock s = stock.get(new Key(warehouseId, sku));
        if (s == null || quantity > s.reserved || quantity > s.onHand) {
            throw new IllegalStateException("Cannot ship " + quantity + " of " + sku + " from " + warehouseId);
        }
        s.reserved -= quantity;
        s.onHand -= quantity;
    }
}
