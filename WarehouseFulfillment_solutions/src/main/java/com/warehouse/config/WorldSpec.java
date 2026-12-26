package com.warehouse.config;

import com.warehouse.model.BinLocation;
import com.warehouse.model.Point;
import com.warehouse.model.Product;
import com.warehouse.model.Warehouse;

import java.time.LocalDateTime;
import java.util.List;

/** Everything needed to build a world: warehouses, products, initial stock and the start time. */
public record WorldSpec(List<Warehouse> warehouses, List<Product> products, List<Stock> stock, LocalDateTime start) {

    public record Stock(String warehouseId, String sku, int quantity, BinLocation bin) {}

    public WorldSpec {
        warehouses = List.copyOf(warehouses);
        products = List.copyOf(products);
        stock = List.copyOf(stock);
    }

    public static WorldSpec from(DemoWorldProperties p) {
        return new WorldSpec(
                p.warehouses().stream().map(w -> new Warehouse(w.id(), w.name(), new Point(w.x(), w.y()))).toList(),
                p.products().stream().map(x -> new Product(x.sku(), x.name(), x.weightGrams())).toList(),
                p.stock().stream().map(s -> new Stock(s.warehouse(), s.sku(), s.quantity(), new BinLocation(s.aisle(), s.shelf()))).toList(),
                p.start());
    }
}
