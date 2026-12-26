package com.warehouse.picking;

import com.warehouse.inventory.InventoryService;
import com.warehouse.model.Allocation;
import com.warehouse.model.Order;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * One pick list per warehouse. Allocations of the same SKU in the same warehouse become one task.
 * Tasks are in walking order: by bin (aisle, then shelf), then by SKU.
 */
public class PickListGenerator {
    private final InventoryService inventory;

    public PickListGenerator(InventoryService inventory) {
        this.inventory = inventory;
    }

    /** warehouse id -> its pick tasks; warehouses in id order. */
    public Map<String, List<PickTask>> generate(Order order) {
        Map<String, Map<String, Integer>> quantities = new TreeMap<>();
        for (Allocation a : order.getAllocations()) {
            quantities.computeIfAbsent(a.warehouseId(), w -> new LinkedHashMap<>())
                    .merge(a.sku(), a.quantity(), Integer::sum);
        }
        Map<String, List<PickTask>> lists = new LinkedHashMap<>();
        quantities.forEach((warehouseId, bySku) -> {
            List<PickTask> tasks = new ArrayList<>();
            bySku.forEach((sku, qty) -> tasks.add(new PickTask(warehouseId, inventory.binOf(warehouseId, sku), sku, qty)));
            tasks.sort(Comparator.comparing(PickTask::bin).thenComparing(PickTask::sku));
            lists.put(warehouseId, List.copyOf(tasks));
        });
        return lists;
    }
}
