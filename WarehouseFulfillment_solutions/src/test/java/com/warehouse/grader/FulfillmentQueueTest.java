package com.warehouse.grader;

import com.warehouse.model.Order;
import com.warehouse.model.Priority;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Fulfillment queue")
class FulfillmentQueueTest extends GraderTest {

    @Test
    @Points(3)
    @DisplayName("PRIME orders are picked first, then the oldest")
    void primeFirstThenOldest() {
        TestWorld w = world().stock("W1", "A", 10);
        Order oldStandard = w.order(NEAR_W1, Priority.STANDARD, line("A", 1));
        w.clock().advanceMinutes(1);
        Order prime = w.order(NEAR_W1, Priority.PRIME, line("A", 1));
        assertEquals(prime.id(), w.svc().nextOrderToPick().map(Order::id).orElse(null), "next order (PRIME placed later)");
        w.svc().pick(prime.id());
        assertEquals(oldStandard.id(), w.svc().nextOrderToPick().map(Order::id).orElse(null), "next order after the PRIME one");
    }

    @Test
    @Points(2)
    @DisplayName("picked and cancelled orders leave the queue")
    void pickedAndCancelledLeave() {
        TestWorld w = world().stock("W1", "A", 10);
        Order a = w.order(line("A", 1));
        Order b = w.order(line("A", 1));
        w.svc().pick(a.id());
        w.svc().cancel(b.id());
        assertEquals(null, w.svc().nextOrderToPick().map(Order::id).orElse(null), "next order");
    }
}
