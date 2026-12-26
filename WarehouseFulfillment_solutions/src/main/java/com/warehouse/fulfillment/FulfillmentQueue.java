package com.warehouse.fulfillment;

import com.warehouse.model.Order;
import com.warehouse.model.Priority;

import java.util.Comparator;
import java.util.Optional;
import java.util.PriorityQueue;

/**
 * Allocated orders waiting to be picked. The next order is:
 *   PRIME before STANDARD, then the one allocated earliest, then the lowest order id.
 */
public class FulfillmentQueue {
    private static final Comparator<Order> NEXT_FIRST = Comparator
            .comparing((Order o) -> o.priority() == Priority.PRIME ? 0 : 1)
            .thenComparing(Order::allocatedAt)
            .thenComparing(Order::id);

    private final PriorityQueue<Order> queue = new PriorityQueue<>(NEXT_FIRST);

    public void add(Order order) {
        queue.add(order);
    }

    public boolean remove(Order order) {
        return queue.remove(order);
    }

    public Optional<Order> peek() {
        return Optional.ofNullable(queue.peek());
    }

    public int size() {
        return queue.size();
    }
}
