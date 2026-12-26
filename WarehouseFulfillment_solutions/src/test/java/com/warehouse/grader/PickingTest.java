package com.warehouse.grader;

import com.warehouse.model.BinLocation;
import com.warehouse.model.Order;
import com.warehouse.picking.PickTask;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Picking")
class PickingTest extends GraderTest {

    @Test
    @Points(4)
    @DisplayName("pick tasks are in walking order (aisle, then shelf)")
    void walkingOrder() {
        TestWorld w = world()
                .stock("W1", "A", 10, new BinLocation(5, 2))
                .stock("W1", "B", 10, new BinLocation(2, 3))
                .stock("W1", "C", 10, new BinLocation(2, 1));
        Order o = w.order(line("A", 1), line("B", 1), line("C", 1));
        List<PickTask> tasks = w.svc().pick(o.id()).get("W1");
        assertEquals(List.of("A02-S1", "A02-S3", "A05-S2"), tasks.stream().map(t -> t.bin().toString()).toList(), "bins in pick order");
    }

    @Test
    @Points(3)
    @DisplayName("a split order gets one pick list per warehouse")
    void onePickListPerWarehouse() {
        TestWorld w = world().stock("W1", "A", 3).stock("W2", "A", 4);
        Order o = w.order(line("A", 6));
        Map<String, List<PickTask>> lists = w.svc().pick(o.id());
        Map<String, Integer> units = new LinkedHashMap<>();
        lists.forEach((wh, tasks) -> units.put(wh, tasks.stream().mapToInt(PickTask::quantity).sum()));
        assertEquals(Map.of("W1", 3, "W2", 3), units, "units to pick per warehouse");
    }
}
