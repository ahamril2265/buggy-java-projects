package com.warehouse.allocation;

import com.warehouse.model.Allocation;
import com.warehouse.model.OrderLine;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Helpers to compare what an order asks for with what a plan provides. */
public final class AllocationVerifier {
    private AllocationVerifier() {}

    /** Quantity requested per SKU, lines with the same SKU added together, in first-seen order. */
    public static Map<String, Integer> requestedBySku(List<OrderLine> lines) {
        Map<String, Integer> requested = new LinkedHashMap<>();
        for (OrderLine line : lines) requested.merge(line.sku(), line.quantity(), Integer::sum);
        return requested;
    }

    /** True when the allocations provide exactly the requested quantity of every SKU, and nothing else. */
    public static boolean coversExactly(Map<String, Integer> requested, List<Allocation> allocations) {
        Map<String, Integer> allocated = new HashMap<>();
        for (Allocation a : allocations) allocated.merge(a.sku(), a.quantity(), Integer::sum);
        if (!allocated.keySet().equals(requested.keySet())) return false;
        for (Map.Entry<String, Integer> entry : requested.entrySet()) {
            Integer got = allocated.get(entry.getKey());
            if (got == null || !got.equals(entry.getValue())) return false;
        }
        return true;
    }
}
