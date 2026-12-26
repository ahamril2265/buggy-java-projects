package com.warehouse.grader;

import com.warehouse.fulfillment.Shipment;
import com.warehouse.model.Order;
import com.warehouse.packing.Box;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Packing")
class PackingTest extends GraderTest {

    static List<Shipment> packOrder(TestWorld w, Order o) {
        w.svc().pick(o.id());
        return w.svc().pack(o.id());
    }

    static List<Integer> boxWeights(Shipment s) {
        return s.boxes().stream().map(Box::weightGrams).toList();
    }

    @Test
    @Points(4)
    @DisplayName("heaviest items first: two 6 kg + two 4 kg items fill two 10 kg boxes")
    void firstFitDecreasing() {
        TestWorld w = world().stock("W1", "C", 5).stock("W1", "D", 5);
        Order o = w.order(line("D", 2), line("C", 2));
        Shipment s = packOrder(w, o).get(0);
        assertEquals(List.of(10_000, 10_000), boxWeights(s), "box weights");
    }

    @Test
    @Points(3)
    @DisplayName("a box may be filled exactly to the 10 kg limit")
    void exactlyFull() {
        TestWorld w = world().stock("W1", "C", 5).stock("W1", "D", 5);
        Order o = w.order(line("C", 1), line("D", 1));
        assertEquals(List.of(10_000), boxWeights(packOrder(w, o).get(0)), "box weights");
    }

    @Test
    @Points(3)
    @DisplayName("an item over the limit travels in its own oversize box")
    void oversize() {
        TestWorld w = world().stock("W1", "E", 5).stock("W1", "A", 5);
        Order o = w.order(line("A", 1), line("E", 1));
        Shipment s = packOrder(w, o).get(0);
        assertEquals(2, s.boxes().size(), "number of boxes");
        assertEquals(List.of(true, false), s.boxes().stream().map(Box::oversize).toList(), "oversize flags");
    }
}
