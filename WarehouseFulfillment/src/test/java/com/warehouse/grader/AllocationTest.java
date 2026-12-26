package com.warehouse.grader;

import com.warehouse.model.Order;
import com.warehouse.model.OrderStatus;
import com.warehouse.model.Point;
import com.warehouse.model.Priority;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Allocation")
class AllocationTest extends GraderTest {

    @Test
    @Points(4)
    @DisplayName("the nearest warehouse that has everything ships the order")
    void nearestCompleteWarehouse() {
        TestWorld w = world().stock("W1", "A", 10).stock("W2", "A", 10);
        Order o = w.order(line("A", 3));
        assertEquals(List.of("W1:A:3"), describe(o.getAllocations()), "allocations");
    }

    @Test
    @Points(3)
    @DisplayName("one complete warehouse is preferred over splitting the order")
    void completeWarehouseBeatsSplit() {
        TestWorld w = world().stock("W1", "A", 5).stock("W2", "A", 5).stock("W2", "B", 5);
        Order o = w.order(line("A", 2), line("B", 2));
        assertEquals(List.of("W2:A:2", "W2:B:2"), describe(o.getAllocations()), "allocations");
    }

    @Test
    @Points(3)
    @DisplayName("equal distance: the lowest warehouse id wins")
    void tieGoesToLowestId() {
        TestWorld w = world().stock("W1", "A", 10).stock("W2", "A", 10);
        Order o = w.order(new Point(50, 0), Priority.STANDARD, line("A", 2));
        assertEquals(List.of("W1:A:2"), describe(o.getAllocations()), "allocations for a customer 50 km from W1 and W2");
    }

    @Test
    @Points(4)
    @DisplayName("a warehouse holding exactly the requested quantity is used")
    void exactStockIsEnough() {
        TestWorld w = world().stock("W1", "A", 5).stock("W2", "A", 50);
        Order o = w.order(line("A", 5));
        assertEquals(List.of("W1:A:5"), describe(o.getAllocations()), "allocations (W1 is nearest and has exactly 5)");
    }

    @Test
    @Points(3)
    @DisplayName("an order no single warehouse can cover is split, nearest first")
    void splitNearestFirst() {
        TestWorld w = world().stock("W1", "A", 3).stock("W2", "A", 4).stock("W3", "A", 2);
        Order o = w.order(line("A", 6));
        assertEquals(OrderStatus.ALLOCATED, o.status(), "status");
        assertEquals(List.of("W1:A:3", "W2:A:3"), describe(o.getAllocations()), "allocations");
    }

    @Test
    @Points(3)
    @DisplayName("an order that cannot be covered is backordered and reserves nothing")
    void uncoverableIsBackordered() {
        TestWorld w = world().stock("W1", "A", 2).stock("W2", "A", 2);
        Order o = w.order(line("A", 5));
        assertEquals(OrderStatus.BACKORDERED, o.status(), "status");
        assertEquals(List.of(), describe(o.getAllocations()), "allocations");
        assertEquals(2, w.inventory().available("W1", "A"), "W1 available");
        assertEquals(2, w.inventory().available("W2", "A"), "W2 available");
    }

    @Test
    @Points(3)
    @DisplayName("large orders (200 units) are allocated")
    void largeOrders() {
        TestWorld w = world().stock("W1", "A", 500);
        Order o = w.order(line("A", 200));
        assertEquals(OrderStatus.ALLOCATED, o.status(), "status of a 200-unit order with 500 in stock");
        assertEquals(200, w.inventory().reserved("W1", "A"), "reserved");
    }

    @Test
    @Points(2)
    @DisplayName("lines with the same SKU are combined")
    void sameSkuLinesCombined() {
        TestWorld w = world().stock("W1", "A", 10);
        Order o = w.order(line("A", 2), line("A", 3));
        assertEquals(List.of("W1:A:5"), describe(o.getAllocations()), "allocations");
    }
}
