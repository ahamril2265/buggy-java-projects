package com.warehouse.config;

import com.warehouse.common.ManualClock;
import com.warehouse.fulfillment.FulfillmentService;
import com.warehouse.inventory.InventoryService;
import org.springframework.stereotype.Component;

/**
 * Builds the domain object graph for a world. The domain classes stay framework-free; this is the
 * only place that constructs them, for the running app (CurrentWorld) and for the grader alike.
 */
@Component
public class WorldFactory {

    private final DemoWorldProperties demo;

    public WorldFactory(DemoWorldProperties demo) {
        this.demo = demo;
    }

    public WorldSpec demoSpec() {
        return WorldSpec.from(demo);
    }

    public World create(WorldSpec spec) {
        ManualClock clock = new ManualClock(spec.start());
        InventoryService inventory = new InventoryService();
        for (WorldSpec.Stock s : spec.stock()) {
            inventory.addStock(s.warehouseId(), s.sku(), s.quantity(), s.bin());
        }
        FulfillmentService fulfillment = new FulfillmentService(spec.warehouses(), spec.products(), inventory, clock);
        return new World(spec, clock, inventory, fulfillment);
    }
}
