package com.warehouse.grader;

import com.warehouse.model.Order;
import com.warehouse.model.OrderStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Order lifecycle")
class OrderLifecycleTest extends GraderTest {

    @Test
    @Points(3)
    @DisplayName("an order goes ALLOCATED -> PICKED -> PACKED -> SHIPPED")
    void happyPath() {
        TestWorld w = world().stock("W1", "A", 10);
        Order o = w.order(line("A", 1));
        assertEquals(OrderStatus.ALLOCATED, o.status(), "after placing");
        w.svc().pick(o.id());
        assertEquals(OrderStatus.PICKED, o.status(), "after picking");
        w.svc().pack(o.id());
        assertEquals(OrderStatus.PACKED, o.status(), "after packing");
        w.svc().ship(o.id());
        assertEquals(OrderStatus.SHIPPED, o.status(), "after shipping");
    }

    @Test
    @Points(2)
    @DisplayName("steps out of order are refused")
    void outOfOrderRefused() {
        TestWorld w = world().stock("W1", "A", 10);
        Order o = w.order(line("A", 1));
        assertThrows(IllegalStateException.class, () -> w.svc().pack(o.id()), "pack before pick");
        assertThrows(IllegalStateException.class, () -> w.svc().ship(o.id()), "ship before pack");
        assertEquals(OrderStatus.ALLOCATED, o.status(), "status after the refused steps");
    }

    @Test
    @Points(4)
    @DisplayName("cancelling an order gives its stock back")
    void cancelReleasesStock() {
        TestWorld w = world().stock("W1", "A", 10);
        Order o = w.order(line("A", 4));
        w.svc().cancel(o.id());
        assertEquals(OrderStatus.CANCELLED, o.status(), "status");
        assertEquals(10, w.inventory().available("W1", "A"), "available after cancelling");
        assertEquals(0, w.inventory().reserved("W1", "A"), "reserved after cancelling");
    }

    @Test
    @Points(3)
    @DisplayName("cancelling a split order gives the stock back in every warehouse")
    void cancelSplitReleasesEverywhere() {
        TestWorld w = world().stock("W1", "A", 3).stock("W2", "A", 4);
        Order o = w.order(line("A", 6));
        w.svc().cancel(o.id());
        assertEquals(3, w.inventory().available("W1", "A"), "W1 available after cancelling");
        assertEquals(4, w.inventory().available("W2", "A"), "W2 available after cancelling");
    }

    @Test
    @Points(2)
    @DisplayName("a picked order can no longer be cancelled")
    void pickedCannotBeCancelled() {
        TestWorld w = world().stock("W1", "A", 10);
        Order o = w.order(line("A", 1));
        w.svc().pick(o.id());
        assertThrows(IllegalStateException.class, () -> w.svc().cancel(o.id()), "cancel after picking");
        assertEquals(OrderStatus.PICKED, o.status(), "status");
    }
}
