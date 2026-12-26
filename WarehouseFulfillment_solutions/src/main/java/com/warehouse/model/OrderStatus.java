package com.warehouse.model;

import java.util.EnumSet;
import java.util.Set;

/**
 * Order lifecycle.
 *
 *   CREATED -> ALLOCATED | BACKORDERED
 *   BACKORDERED -> ALLOCATED
 *   ALLOCATED -> PICKED -> PACKED -> SHIPPED
 *   CREATED, BACKORDERED, ALLOCATED -> CANCELLED
 */
public enum OrderStatus {
    CREATED, BACKORDERED, ALLOCATED, PICKED, PACKED, SHIPPED, CANCELLED;

    public Set<OrderStatus> next() {
        return switch (this) {
            case CREATED -> EnumSet.of(ALLOCATED, BACKORDERED, CANCELLED);
            case BACKORDERED -> EnumSet.of(ALLOCATED, CANCELLED);
            case ALLOCATED -> EnumSet.of(PICKED, CANCELLED);
            case PICKED -> EnumSet.of(PACKED);
            case PACKED -> EnumSet.of(SHIPPED);
            case SHIPPED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canMoveTo(OrderStatus target) {
        return next().contains(target);
    }
}
