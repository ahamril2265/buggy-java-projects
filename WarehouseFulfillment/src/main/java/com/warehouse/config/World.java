package com.warehouse.config;

import com.warehouse.common.ManualClock;
import com.warehouse.fulfillment.FulfillmentService;
import com.warehouse.inventory.InventoryService;
import com.warehouse.picking.PickTask;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One running instance of the system: the domain objects (built from src/main/java) plus what the
 * API remembers about them (the ids of the orders placed, and the pick lists handed out).
 */
public record World(
        WorldSpec spec,
        ManualClock clock,
        InventoryService inventory,
        FulfillmentService fulfillment,
        List<String> orderIds,
        Map<String, Map<String, List<PickTask>>> pickLists) {

    public World(WorldSpec spec, ManualClock clock, InventoryService inventory, FulfillmentService fulfillment) {
        this(spec, clock, inventory, fulfillment, new ArrayList<>(), new LinkedHashMap<>());
    }
}
