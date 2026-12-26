package com.warehouse.api;

import com.warehouse.api.ApiViews.ClockRequest;
import com.warehouse.api.ApiViews.ClockView;
import com.warehouse.api.ApiViews.InventoryRow;
import com.warehouse.api.ApiViews.WorldView;
import com.warehouse.config.ActivityLog;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** The world: warehouses, products, inventory, the simulated clock, the activity log, reset. */
@RestController
@RequestMapping("/api")
public class WorldController {

    private final FulfillmentFacade facade;

    public WorldController(FulfillmentFacade facade) {
        this.facade = facade;
    }

    @GetMapping("/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }

    @GetMapping("/world")
    public WorldView world() {
        return facade.world();
    }

    @PostMapping("/reset")
    public WorldView reset() {
        return facade.reset();
    }

    @GetMapping("/inventory")
    public List<InventoryRow> inventory() {
        return facade.inventory();
    }

    @GetMapping("/clock")
    public ClockView clock() {
        return facade.clock();
    }

    @PostMapping("/clock")
    public ClockView setClock(@RequestBody ClockRequest request) {
        return facade.setClock(request == null ? null : request.time());
    }

    @GetMapping("/events")
    public List<ActivityLog.Event> events() {
        return facade.events();
    }
}
