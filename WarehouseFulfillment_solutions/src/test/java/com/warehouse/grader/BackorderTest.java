package com.warehouse.grader;

import com.warehouse.model.Order;
import com.warehouse.model.OrderStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Backorders")
class BackorderTest extends GraderTest {

    @Test
    @Points(3)
    @DisplayName("a restock allocates a waiting order")
    void restockAllocates() {
        TestWorld w = world().stock("W1", "A", 2);
        Order o = w.order(line("A", 5));
        w.svc().restock("W1", "A", 3);
        assertEquals(OrderStatus.ALLOCATED, o.status(), "status after the restock");
        assertEquals(List.of(), w.svc().backorders(), "backorders");
    }

    @Test
    @Points(3)
    @DisplayName("backorders are served oldest first")
    void oldestFirst() {
        TestWorld w = world().stock("W1", "A", 0);
        Order first = w.order(line("A", 4));
        w.clock().advanceMinutes(5);
        Order second = w.order(line("A", 4));
        w.svc().restock("W1", "A", 4);
        assertEquals(OrderStatus.ALLOCATED, first.status(), "older order");
        assertEquals(OrderStatus.BACKORDERED, second.status(), "younger order");
    }

    @Test
    @Points(3)
    @DisplayName("a large backorder does not block a smaller, younger one")
    void bigDoesNotBlockSmall() {
        TestWorld w = world().stock("W1", "A", 0);
        Order big = w.order(line("A", 10));
        Order small = w.order(line("A", 3));
        w.svc().restock("W1", "A", 5);
        assertEquals(OrderStatus.BACKORDERED, big.status(), "10-unit order with 5 in stock");
        assertEquals(OrderStatus.ALLOCATED, small.status(), "3-unit order with 5 in stock");
    }

    @Test
    @Points(2)
    @DisplayName("a cancelled backorder is not allocated later")
    void cancelledBackorderStaysCancelled() {
        TestWorld w = world().stock("W1", "A", 0);
        Order o = w.order(line("A", 2));
        w.svc().cancel(o.id());
        w.svc().restock("W1", "A", 5);
        assertEquals(OrderStatus.CANCELLED, o.status(), "status");
        assertEquals(5, w.inventory().available("W1", "A"), "available");
    }
}
