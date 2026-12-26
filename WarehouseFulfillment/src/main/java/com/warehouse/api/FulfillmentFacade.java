package com.warehouse.api;

import com.warehouse.api.ApiViews.AllocationView;
import com.warehouse.api.ApiViews.BoxView;
import com.warehouse.api.ApiViews.ClockView;
import com.warehouse.api.ApiViews.InventoryRow;
import com.warehouse.api.ApiViews.LineRequest;
import com.warehouse.api.ApiViews.LineView;
import com.warehouse.api.ApiViews.OrderDetail;
import com.warehouse.api.ApiViews.OrderSummary;
import com.warehouse.api.ApiViews.PickTaskView;
import com.warehouse.api.ApiViews.PlaceOrderRequest;
import com.warehouse.api.ApiViews.PointView;
import com.warehouse.api.ApiViews.ProductView;
import com.warehouse.api.ApiViews.QueueView;
import com.warehouse.api.ApiViews.RestockRequest;
import com.warehouse.api.ApiViews.RestockResult;
import com.warehouse.api.ApiViews.ShipmentView;
import com.warehouse.api.ApiViews.WarehouseView;
import com.warehouse.api.ApiViews.WorldView;
import com.warehouse.config.ActivityLog;
import com.warehouse.config.CurrentWorld;
import com.warehouse.config.World;
import com.warehouse.config.WorldSpec;
import com.warehouse.fulfillment.Shipment;
import com.warehouse.model.Order;
import com.warehouse.model.OrderLine;
import com.warehouse.model.Point;
import com.warehouse.model.Priority;
import com.warehouse.packing.Box;
import com.warehouse.packing.Unit;
import com.warehouse.picking.PickTask;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * The application service behind the REST API: it calls the domain (FulfillmentService and
 * friends, in src/main/java), records what happened, and turns domain objects into API views.
 * The domain classes are not thread-safe, so every call is serialised.
 */
@Service
public class FulfillmentFacade {

    private final CurrentWorld current;
    private final ActivityLog activity;

    public FulfillmentFacade(CurrentWorld current, ActivityLog activity) {
        this.current = current;
        this.activity = activity;
    }

    private void event(World world, String message) {
        activity.add(LocalDateTime.now(world.clock()).toString(), message);
    }

    // ------------------------------------------------------------------ world, inventory, clock

    public synchronized WorldView world() {
        World w = current.get();
        LocalDateTime now = LocalDateTime.now(w.clock());
        return new WorldView(now.toString(), now.getDayOfWeek().toString(),
                w.spec().warehouses().stream().map(x -> new WarehouseView(x.id(), x.name(), x.location().x(), x.location().y())).toList(),
                w.spec().products().stream().map(p -> new ProductView(p.sku(), p.name(), p.weightGrams())).toList());
    }

    public synchronized WorldView reset() {
        current.reset();
        return world();
    }

    public synchronized List<InventoryRow> inventory() {
        World w = current.get();
        List<InventoryRow> rows = new ArrayList<>();
        for (WorldSpec.Stock s : w.spec().stock()) {
            rows.add(new InventoryRow(s.warehouseId(), s.sku(), s.bin().toString(),
                    w.inventory().onHand(s.warehouseId(), s.sku()),
                    w.inventory().reserved(s.warehouseId(), s.sku()),
                    w.inventory().available(s.warehouseId(), s.sku())));
        }
        return rows;
    }

    public synchronized ClockView clock() {
        LocalDateTime now = LocalDateTime.now(current.get().clock());
        return new ClockView(now.toString(), now.getDayOfWeek().toString());
    }

    public synchronized ClockView setClock(String time) {
        if (time == null || time.isBlank()) throw new IllegalArgumentException("time is required, e.g. 2026-11-27T15:00:00");
        LocalDateTime parsed = LocalDateTime.parse(time);
        World w = current.get();
        w.clock().set(parsed);
        event(w, "Clock set to " + parsed + " (" + parsed.getDayOfWeek() + ")");
        return clock();
    }

    public List<ActivityLog.Event> events() {
        return activity.recent();
    }

    // ------------------------------------------------------------------ orders

    public synchronized List<OrderSummary> orders() {
        World w = current.get();
        List<OrderSummary> list = new ArrayList<>();
        for (int i = w.orderIds().size() - 1; i >= 0; i--) list.add(summary(w.fulfillment().getOrder(w.orderIds().get(i))));
        return list;
    }

    public synchronized OrderDetail order(String id) {
        World w = current.get();
        return detail(w, w.fulfillment().getOrder(id));
    }

    public synchronized OrderDetail placeOrder(PlaceOrderRequest request) {
        if (request == null) throw new IllegalArgumentException("request body is required");
        if (request.x() == null || request.y() == null) throw new IllegalArgumentException("x and y (customer location) are required");
        if (request.priority() == null) throw new IllegalArgumentException("priority is required (PRIME or STANDARD)");
        if (request.lines() == null || request.lines().isEmpty()) throw new IllegalArgumentException("lines must be a non-empty list");
        Priority priority = Priority.valueOf(request.priority().trim().toUpperCase(Locale.ROOT));
        List<OrderLine> lines = new ArrayList<>();
        for (LineRequest line : request.lines()) {
            if (line == null || line.quantity() == null) throw new IllegalArgumentException("each line needs sku and quantity");
            lines.add(new OrderLine(line.sku(), line.quantity()));
        }
        World w = current.get();
        Point customer = new Point(request.x(), request.y());
        Order order = w.fulfillment().placeOrder(customer, priority, lines);
        w.orderIds().add(order.id());
        event(w, "Placed " + order.id() + " (" + priority + ", customer at " + customer.x() + "," + customer.y() + ") -> "
                + order.status() + (order.getAllocations().isEmpty() ? "" : " " + order.getAllocations().stream()
                .map(a -> a.warehouseId() + ":" + a.sku() + "x" + a.quantity()).toList()));
        return detail(w, order);
    }

    public synchronized OrderDetail orderAction(String id, String action) {
        World w = current.get();
        Order order = w.fulfillment().getOrder(id);
        switch (action) {
            case "pick" -> {
                w.pickLists().put(id, w.fulfillment().pick(id));
                event(w, "Picked " + id);
            }
            case "pack" -> {
                List<Shipment> shipments = w.fulfillment().pack(id);
                event(w, "Packed " + id + ": " + shipments.stream()
                        .map(s -> s.warehouseId() + " " + s.boxes().size() + " box(es), $" + String.format(Locale.ROOT, "%.2f", s.costCents() / 100.0)
                                + ", ships " + s.shipDate()).toList());
            }
            case "ship" -> {
                w.fulfillment().ship(id);
                event(w, "Shipped " + id);
            }
            case "cancel" -> {
                w.fulfillment().cancel(id);
                event(w, "Cancelled " + id);
            }
            default -> throw new NoSuchElementException("Unknown action '" + action + "' (use pick, pack, ship or cancel)");
        }
        return detail(w, order);
    }

    public synchronized List<OrderSummary> backorders() {
        return current.get().fulfillment().backorders().stream().map(this::summary).toList();
    }

    public synchronized QueueView queue() {
        return new QueueView(current.get().fulfillment().nextOrderToPick().map(this::summary).orElse(null));
    }

    public synchronized RestockResult restock(RestockRequest request) {
        if (request == null || request.warehouseId() == null || request.sku() == null || request.quantity() == null) {
            throw new IllegalArgumentException("warehouseId, sku and quantity are required");
        }
        World w = current.get();
        List<Order> allocated = w.fulfillment().restock(request.warehouseId(), request.sku(), request.quantity());
        event(w, "Restocked " + request.quantity() + " x " + request.sku() + " in " + request.warehouseId()
                + (allocated.isEmpty() ? "" : " -> allocated " + allocated.stream().map(Order::id).toList()));
        return new RestockResult(allocated.stream().map(Order::id).toList());
    }

    // ------------------------------------------------------------------ views

    private OrderSummary summary(Order o) {
        return new OrderSummary(o.id(), o.status().name(), o.priority().name(),
                new PointView(o.customerLocation().x(), o.customerLocation().y()),
                o.lines().stream().map(l -> new LineView(l.sku(), l.quantity())).toList(),
                String.valueOf(o.createdAt()), o.allocatedAt() == null ? null : o.allocatedAt().toString());
    }

    private OrderDetail detail(World w, Order o) {
        OrderSummary s = summary(o);
        Map<String, List<PickTaskView>> picks = new LinkedHashMap<>();
        w.pickLists().getOrDefault(o.id(), Map.of()).forEach((warehouse, tasks) ->
                picks.put(warehouse, tasks.stream().map(this::pickTask).toList()));
        return new OrderDetail(s.id(), s.status(), s.priority(), s.customer(), s.lines(), s.createdAt(), s.allocatedAt(),
                o.getAllocations().stream().map(a -> new AllocationView(a.warehouseId(), a.sku(), a.quantity())).toList(),
                picks,
                w.fulfillment().shipmentsOf(o.id()).stream().map(this::shipment).toList());
    }

    private PickTaskView pickTask(PickTask t) {
        return new PickTaskView(t.bin().toString(), t.sku(), t.quantity());
    }

    private ShipmentView shipment(Shipment s) {
        List<BoxView> boxes = new ArrayList<>();
        for (Box b : s.boxes()) {
            boxes.add(new BoxView(b.number(), b.weightGrams(), b.oversize(), b.units().stream().map(Unit::sku).toList()));
        }
        return new ShipmentView(s.warehouseId(), s.zone(), s.costCents(), s.shipDate().toString(),
                s.shipDate().getDayOfWeek().toString(), boxes);
    }
}
