package com.warehouse.fulfillment;

import com.warehouse.allocation.AllocationService;
import com.warehouse.allocation.AllocationVerifier;
import com.warehouse.inventory.InventoryService;
import com.warehouse.model.Allocation;
import com.warehouse.model.Order;
import com.warehouse.model.OrderLine;
import com.warehouse.model.OrderStatus;
import com.warehouse.model.Point;
import com.warehouse.model.Priority;
import com.warehouse.model.Product;
import com.warehouse.model.Warehouse;
import com.warehouse.packing.Box;
import com.warehouse.packing.PackingService;
import com.warehouse.packing.Unit;
import com.warehouse.picking.PickListGenerator;
import com.warehouse.picking.PickTask;
import com.warehouse.shipping.ShipDateCalculator;
import com.warehouse.shipping.ShippingCalculator;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The orchestrator. Every order goes through:
 *
 *   placeOrder -> allocate (reserve stock) or backorder
 *   pick       -> pick lists per warehouse                 (ALLOCATED -> PICKED)
 *   pack       -> boxes, cost and ship date per warehouse  (PICKED -> PACKED)
 *   ship       -> stock leaves the building                (PACKED -> SHIPPED)
 *
 * Backordered orders wait in arrival order. After every restock they are retried oldest first;
 * an order that still cannot be allocated keeps its place and does not block younger orders.
 * Cancelling an order (before it is picked) releases all of its reserved stock.
 */
public class FulfillmentService {

    private final InventoryService inventory;
    private final AllocationService allocation;
    private final PickListGenerator pickLists;
    private final PackingService packing;
    private final ShippingCalculator shipping;
    private final ShipDateCalculator shipDates;
    private final Clock clock;

    private final Map<String, Product> products = new LinkedHashMap<>();
    private final Map<String, Warehouse> warehouses = new LinkedHashMap<>();
    private final Map<String, Order> orders = new LinkedHashMap<>();
    private final List<Order> backorders = new ArrayList<>();
    private final FulfillmentQueue queue = new FulfillmentQueue();
    private final Map<String, List<Shipment>> shipments = new LinkedHashMap<>();
    private int nextOrderNumber = 1;

    public FulfillmentService(List<Warehouse> warehouses, List<Product> products, InventoryService inventory, Clock clock) {
        for (Warehouse w : warehouses) this.warehouses.put(w.id(), w);
        for (Product p : products) this.products.put(p.sku(), p);
        this.inventory = inventory;
        this.allocation = new AllocationService(inventory, warehouses);
        this.pickLists = new PickListGenerator(inventory);
        this.packing = new PackingService();
        this.shipping = new ShippingCalculator();
        this.shipDates = new ShipDateCalculator();
        this.clock = clock;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    // ------------------------------------------------------------------ orders

    public Order placeOrder(Point customerLocation, Priority priority, List<OrderLine> lines) {
        for (OrderLine line : lines) {
            if (!products.containsKey(line.sku())) throw new IllegalArgumentException("Unknown SKU " + line.sku());
        }
        String id = String.format("ORD-%04d", nextOrderNumber++);
        Order order = new Order(id, customerLocation, priority, lines, now());
        orders.put(id, order);
        if (!tryAllocate(order)) {
            order.moveTo(OrderStatus.BACKORDERED);
            backorders.add(order);
        }
        return order;
    }

    /** Plan, verify and reserve. Returns false (and reserves nothing) when the order cannot be covered. */
    private boolean tryAllocate(Order order) {
        Optional<List<Allocation>> plan = allocation.plan(order);
        if (plan.isEmpty()) return false;
        Map<String, Integer> requested = AllocationVerifier.requestedBySku(order.lines());
        if (!AllocationVerifier.coversExactly(requested, plan.get())) return false;

        for (Allocation a : plan.get()) inventory.reserve(a.warehouseId(), a.sku(), a.quantity());
        order.setAllocations(plan.get(), now());
        order.moveTo(OrderStatus.ALLOCATED);
        queue.add(order);
        return true;
    }

    public Order getOrder(String orderId) {
        Order order = orders.get(orderId);
        if (order == null) throw new NoSuchElementException("No order " + orderId);
        return order;
    }

    public List<Order> backorders() {
        return List.copyOf(backorders);
    }

    public Optional<Order> nextOrderToPick() {
        return queue.peek();
    }

    public void cancel(String orderId) {
        Order order = getOrder(orderId);
        if (!order.status().canMoveTo(OrderStatus.CANCELLED)) {
            throw new IllegalStateException("Order " + orderId + " is " + order.status() + " and can no longer be cancelled");
        }
        List<Allocation> reserved = order.getAllocations();
        order.clearAllocations();
        for (Allocation a : reserved) inventory.release(a.warehouseId(), a.sku(), a.quantity());
        backorders.remove(order);
        queue.remove(order);
        order.moveTo(OrderStatus.CANCELLED);
    }

    // ------------------------------------------------------------------ warehouse floor

    public Map<String, List<PickTask>> pick(String orderId) {
        Order order = getOrder(orderId);
        if (order.status() != OrderStatus.ALLOCATED) {
            throw new IllegalStateException("Order " + orderId + " is " + order.status() + ", only ALLOCATED orders can be picked");
        }
        Map<String, List<PickTask>> lists = pickLists.generate(order);
        queue.remove(order);
        order.moveTo(OrderStatus.PICKED);
        return lists;
    }

    /** One shipment per warehouse that holds stock for the order. */
    public List<Shipment> pack(String orderId) {
        Order order = getOrder(orderId);
        if (order.status() != OrderStatus.PICKED) {
            throw new IllegalStateException("Order " + orderId + " is " + order.status() + ", only PICKED orders can be packed");
        }
        Map<String, List<Unit>> unitsByWarehouse = new TreeMap<>();
        for (Allocation a : order.getAllocations()) {
            int weight = products.get(a.sku()).weightGrams();
            List<Unit> units = unitsByWarehouse.computeIfAbsent(a.warehouseId(), w -> new ArrayList<>());
            for (int i = 0; i < a.quantity(); i++) units.add(new Unit(a.sku(), weight));
        }
        List<Shipment> result = new ArrayList<>();
        unitsByWarehouse.forEach((warehouseId, units) -> {
            List<Box> boxes = packing.pack(units);
            int distance = warehouses.get(warehouseId).location().distanceTo(order.customerLocation());
            int zone = shipping.zoneFor(distance);
            long cost = shipping.shipmentCostCents(boxes, zone);
            result.add(new Shipment(order.id(), warehouseId, zone, boxes, cost, shipDates.shipDate(order.allocatedAt())));
        });
        shipments.put(order.id(), List.copyOf(result));
        order.moveTo(OrderStatus.PACKED);
        return List.copyOf(result);
    }

    public void ship(String orderId) {
        Order order = getOrder(orderId);
        if (order.status() != OrderStatus.PACKED) {
            throw new IllegalStateException("Order " + orderId + " is " + order.status() + ", only PACKED orders can be shipped");
        }
        for (Allocation a : order.getAllocations()) inventory.consume(a.warehouseId(), a.sku(), a.quantity());
        order.moveTo(OrderStatus.SHIPPED);
    }

    public List<Shipment> shipmentsOf(String orderId) {
        return shipments.getOrDefault(orderId, List.of());
    }

    // ------------------------------------------------------------------ stock

    /** Add stock, then retry the backorders oldest first. Returns the orders that got allocated. */
    public List<Order> restock(String warehouseId, String sku, int quantity) {
        inventory.restock(warehouseId, sku, quantity);
        List<Order> allocated = new ArrayList<>();
        for (Order order : List.copyOf(backorders)) {
            if (tryAllocate(order)) {
                backorders.remove(order);
                allocated.add(order);
            }
        }
        return allocated;
    }

    public InventoryService inventory() {
        return inventory;
    }
}
