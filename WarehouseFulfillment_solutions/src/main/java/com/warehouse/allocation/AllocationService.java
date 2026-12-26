package com.warehouse.allocation;

import com.warehouse.inventory.InventoryService;
import com.warehouse.model.Allocation;
import com.warehouse.model.Order;
import com.warehouse.model.Warehouse;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Decides which warehouses ship an order. It only PLANS; the caller reserves the stock.
 *
 * 1. Prefer ONE warehouse that can supply every line in full. If several can, take the nearest
 *    to the customer (ties: lowest warehouse id). One warehouse means one shipment.
 * 2. Otherwise split: for each SKU, take what the nearest warehouse has available, then the next
 *    nearest, and so on until the quantity is covered.
 * 3. If some SKU cannot be covered by all warehouses together, there is no plan (Optional.empty).
 */
public class AllocationService {

    private final InventoryService inventory;
    private final List<Warehouse> warehouses;

    public AllocationService(InventoryService inventory, List<Warehouse> warehouses) {
        this.inventory = inventory;
        this.warehouses = List.copyOf(warehouses);
    }

    /** Warehouses ordered nearest first; equal distance is broken by id. */
    public List<Warehouse> byDistanceFrom(Order order) {
        return warehouses.stream()
                .sorted(Comparator.comparingInt((Warehouse w) -> w.location().distanceTo(order.customerLocation()))
                        .thenComparing(Warehouse::id))
                .toList();
    }

    public Optional<List<Allocation>> plan(Order order) {
        Map<String, Integer> requested = AllocationVerifier.requestedBySku(order.lines());
        List<Warehouse> candidates = byDistanceFrom(order);

        for (Warehouse warehouse : candidates) {
            if (canSupplyEverything(warehouse, requested)) {
                List<Allocation> single = new ArrayList<>();
                requested.forEach((sku, qty) -> single.add(new Allocation(warehouse.id(), sku, qty)));
                return Optional.of(single);
            }
        }

        List<Allocation> split = new ArrayList<>();
        for (Map.Entry<String, Integer> line : requested.entrySet()) {
            int remaining = line.getValue();
            for (Warehouse warehouse : candidates) {
                if (remaining == 0) break;
                int take = Math.min(inventory.available(warehouse.id(), line.getKey()), remaining);
                if (take > 0) {
                    split.add(new Allocation(warehouse.id(), line.getKey(), take));
                    remaining -= take;
                }
            }
            if (remaining > 0) return Optional.empty();
        }
        return Optional.of(split);
    }

    private boolean canSupplyEverything(Warehouse warehouse, Map<String, Integer> requested) {
        for (Map.Entry<String, Integer> line : requested.entrySet()) {
            int available = inventory.available(warehouse.id(), line.getKey());
            if (available < line.getValue()) return false;
        }
        return true;
    }
}
