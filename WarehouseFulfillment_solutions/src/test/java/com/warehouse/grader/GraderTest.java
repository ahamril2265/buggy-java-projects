package com.warehouse.grader;

import com.warehouse.common.ManualClock;
import com.warehouse.config.World;
import com.warehouse.config.WorldFactory;
import com.warehouse.config.WorldSpec;
import com.warehouse.fulfillment.FulfillmentService;
import com.warehouse.inventory.InventoryService;
import com.warehouse.model.Allocation;
import com.warehouse.model.BinLocation;
import com.warehouse.model.Order;
import com.warehouse.model.OrderLine;
import com.warehouse.model.Point;
import com.warehouse.model.Priority;
import com.warehouse.model.Product;
import com.warehouse.model.Warehouse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;

/**
 * Base of every grader test: a Spring Boot test context (started once and shared) and a fresh,
 * isolated world per test, built by the same WorldFactory the application uses.
 *
 * The test world: three warehouses on a line - W1 (0,0), W2 (100,0), W3 (300,0) - five products,
 * no stock (each test adds its own), and the clock on Monday 23 November 2026, 10:00.
 *
 * DO NOT EDIT.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("test")
abstract class GraderTest {

    static final LocalDate MONDAY = LocalDate.of(2026, 11, 23);
    static final Point NEAR_W1 = new Point(10, 0);   // W1 10 km, W2 90 km, W3 290 km

    static final WorldSpec SPEC = new WorldSpec(
            List.of(new Warehouse("W1", "North", new Point(0, 0)),
                    new Warehouse("W2", "Central", new Point(100, 0)),
                    new Warehouse("W3", "South", new Point(300, 0))),
            List.of(new Product("A", "Mug", 500),
                    new Product("B", "Lamp", 2_000),
                    new Product("C", "Chair", 6_000),
                    new Product("D", "Rug", 4_000),
                    new Product("E", "Desk", 12_000)),
            List.of(),
            MONDAY.atTime(10, 0));

    @Autowired
    WorldFactory factory;

    TestWorld world() {
        return new TestWorld(factory.create(SPEC));
    }

    static OrderLine line(String sku, int quantity) {
        return new OrderLine(sku, quantity);
    }

    /** "W1:A:3" strings, sorted, for readable comparisons. */
    static List<String> describe(List<Allocation> allocations) {
        return allocations.stream().map(a -> a.warehouseId() + ":" + a.sku() + ":" + a.quantity()).sorted().toList();
    }

    /** A world under test, with helpers to add stock and place orders. */
    static final class TestWorld {
        private final World world;
        private int binCounter = 1;

        TestWorld(World world) {
            this.world = world;
        }

        TestWorld stock(String warehouse, String sku, int quantity) {
            world.inventory().addStock(warehouse, sku, quantity, new BinLocation(binCounter++, 1));
            return this;
        }

        TestWorld stock(String warehouse, String sku, int quantity, BinLocation bin) {
            world.inventory().addStock(warehouse, sku, quantity, bin);
            return this;
        }

        FulfillmentService svc() {
            return world.fulfillment();
        }

        InventoryService inventory() {
            return world.inventory();
        }

        ManualClock clock() {
            return world.clock();
        }

        Order order(Point customer, Priority priority, OrderLine... lines) {
            return svc().placeOrder(customer, priority, List.of(lines));
        }

        Order order(OrderLine... lines) {
            return order(NEAR_W1, Priority.STANDARD, lines);
        }
    }
}
