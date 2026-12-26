package com.warehouse.model;

import java.util.Objects;

public record Warehouse(String id, String name, Point location) {
    public Warehouse {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(location, "location");
    }
}
