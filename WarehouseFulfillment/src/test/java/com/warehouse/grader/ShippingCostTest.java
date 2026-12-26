package com.warehouse.grader;

import com.warehouse.fulfillment.Shipment;
import com.warehouse.model.Order;
import com.warehouse.shipping.ShippingCalculator;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Shipping cost")
class ShippingCostTest extends GraderTest {

    private final ShippingCalculator calc = new ShippingCalculator();

    @Test
    @Points(3)
    @DisplayName("zones by distance: <=50 km zone 1, <=200 km zone 2, else zone 3")
    void zones() {
        assertEquals(List.of(1, 2, 2, 3), List.of(calc.zoneFor(50), calc.zoneFor(51), calc.zoneFor(200), calc.zoneFor(201)),
                "zones for 50/51/200/201 km");
    }

    @Test
    @Points(4)
    @DisplayName("partial kilograms are billed as whole kilograms")
    void partialKilograms() {
        assertEquals(700L, calc.boxCostCents(2_500, 1), "2.5 kg in zone 1 (bills 3 kg)");
        assertEquals(900L, calc.boxCostCents(1_001, 2), "1.001 kg in zone 2 (bills 2 kg)");
        assertEquals(500L, calc.boxCostCents(300, 1), "0.3 kg in zone 1 (bills the 1 kg minimum)");
    }

    @Test
    @Points(3)
    @DisplayName("a shipment costs the sum of its boxes")
    void shipmentCost() {
        TestWorld w = world().stock("W2", "C", 5).stock("W2", "D", 5);
        Order o = w.order(line("C", 2), line("D", 2));
        w.svc().pick(o.id());
        Shipment s = w.svc().pack(o.id()).get(0);
        assertEquals(2, s.zone(), "zone (W2 is 90 km away)");
        assertEquals(4_200L, s.costCents(), "cost of two 10 kg boxes in zone 2");
    }
}
