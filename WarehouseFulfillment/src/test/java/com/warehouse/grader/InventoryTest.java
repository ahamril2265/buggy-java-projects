package com.warehouse.grader;

import com.warehouse.inventory.InsufficientStockException;
import com.warehouse.model.Order;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@DisplayName("Inventory")
class InventoryTest extends GraderTest {

    @Test
    @Points(2)
    @DisplayName("available stock is on-hand minus reserved")
    void availableIsOnHandMinusReserved() {
        TestWorld w = world().stock("W1", "A", 10);
        w.order(line("A", 4));
        assertEquals(10, w.inventory().onHand("W1", "A"), "on hand");
        assertEquals(4, w.inventory().reserved("W1", "A"), "reserved");
        assertEquals(6, w.inventory().available("W1", "A"), "available");
    }

    @Test
    @Points(3)
    @DisplayName("reserving more than is available is refused")
    void reservingTooMuchIsRefused() {
        TestWorld w = world().stock("W1", "A", 10);
        assertThrows(InsufficientStockException.class, () -> w.inventory().reserve("W1", "A", 11), "reserve 11 of 10");
        assertEquals(0, w.inventory().reserved("W1", "A"), "reserved after the refused reservation");
    }

    @Test
    @Points(3)
    @DisplayName("shipping removes the units from the shelf and from the reservation")
    void shippingConsumesStock() {
        TestWorld w = world().stock("W1", "A", 10);
        Order o = w.order(line("A", 4));
        w.svc().pick(o.id());
        w.svc().pack(o.id());
        w.svc().ship(o.id());
        assertEquals(6, w.inventory().onHand("W1", "A"), "on hand after shipping");
        assertEquals(0, w.inventory().reserved("W1", "A"), "reserved after shipping");
    }
}
