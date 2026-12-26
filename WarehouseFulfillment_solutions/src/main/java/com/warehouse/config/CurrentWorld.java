package com.warehouse.config;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/** The world the API works on. "Reset data" replaces it with a fresh demo world. */
@Component
public class CurrentWorld {

    private final WorldFactory factory;
    private final ActivityLog activity;
    private volatile World world;

    public CurrentWorld(WorldFactory factory, ActivityLog activity) {
        this.factory = factory;
        this.activity = activity;
        reset();
    }

    public World get() {
        return world;
    }

    public synchronized World reset() {
        WorldSpec spec = factory.demoSpec();
        world = factory.create(spec);
        activity.clear();
        activity.add(LocalDateTime.now(world.clock()).toString(), "World reset: " + spec.warehouses().size() + " warehouses, "
                + spec.products().size() + " products, clock at " + spec.start());
        return world;
    }
}
