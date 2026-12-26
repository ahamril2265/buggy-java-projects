package com.warehouse.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.LocalDateTime;
import java.util.List;

/** The demo world from application.yml (warehouse.demo.*). */
@ConfigurationProperties(prefix = "warehouse.demo")
public record DemoWorldProperties(
        LocalDateTime start,
        List<WarehouseEntry> warehouses,
        List<ProductEntry> products,
        List<StockEntry> stock) {

    public record WarehouseEntry(String id, String name, int x, int y) {}

    public record ProductEntry(String sku, String name, int weightGrams) {}

    public record StockEntry(String warehouse, String sku, int quantity, int aisle, int shelf) {}
}
