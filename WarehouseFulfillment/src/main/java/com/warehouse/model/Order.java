package com.warehouse.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** A customer order and its current state. Status changes only through {@link #moveTo}. */
public final class Order {
    private final String id;
    private final Point customerLocation;
    private final Priority priority;
    private final List<OrderLine> lines;
    private final LocalDateTime createdAt;
    private final List<Allocation> allocations = new ArrayList<>();
    private OrderStatus status = OrderStatus.CREATED;
    private LocalDateTime allocatedAt;

    public Order(String id, Point customerLocation, Priority priority, List<OrderLine> lines, LocalDateTime createdAt) {
        if (lines == null || lines.isEmpty()) throw new IllegalArgumentException("an order needs at least one line");
        this.id = Objects.requireNonNull(id);
        this.customerLocation = Objects.requireNonNull(customerLocation);
        this.priority = Objects.requireNonNull(priority);
        this.lines = List.copyOf(lines);
        this.createdAt = Objects.requireNonNull(createdAt);
    }

    public String id() { return id; }
    public Point customerLocation() { return customerLocation; }
    public Priority priority() { return priority; }
    public List<OrderLine> lines() { return lines; }
    public LocalDateTime createdAt() { return createdAt; }
    public OrderStatus status() { return status; }
    public LocalDateTime allocatedAt() { return allocatedAt; }

    /** A snapshot of the current allocations. Changing the order later does not change the returned list. */
    public List<Allocation> getAllocations() {
        return Collections.unmodifiableList(allocations);
    }

    public void setAllocations(List<Allocation> newAllocations, LocalDateTime at) {
        allocations.clear();
        allocations.addAll(newAllocations);
        allocatedAt = at;
    }

    public void clearAllocations() {
        allocations.clear();
    }

    public void moveTo(OrderStatus target) {
        if (!status.canMoveTo(target)) {
            throw new IllegalStateException("Order " + id + " cannot move from " + status + " to " + target);
        }
        status = target;
    }

    @Override
    public String toString() {
        return "Order[" + id + ", " + status + ", " + priority + "]";
    }
}
