package com.warehouse.api;

import java.util.List;
import java.util.Map;

/** Request and response bodies of the REST API (JSON via Jackson). */
public final class ApiViews {
    private ApiViews() {}

    // ------------------------------------------------------------------ requests

    public record LineRequest(String sku, Integer quantity) {}

    public record PlaceOrderRequest(Integer x, Integer y, String priority, List<LineRequest> lines) {}

    public record RestockRequest(String warehouseId, String sku, Integer quantity) {}

    public record ClockRequest(String time) {}

    // ------------------------------------------------------------------ responses

    public record PointView(int x, int y) {}

    public record LineView(String sku, int quantity) {}

    public record AllocationView(String warehouseId, String sku, int quantity) {}

    public record PickTaskView(String bin, String sku, int quantity) {}

    public record BoxView(int number, int weightGrams, boolean oversize, List<String> units) {}

    public record ShipmentView(String warehouseId, int zone, long costCents, String shipDate, String shipDay, List<BoxView> boxes) {}

    public record OrderSummary(String id, String status, String priority, PointView customer, List<LineView> lines,
                               String createdAt, String allocatedAt) {}

    public record OrderDetail(String id, String status, String priority, PointView customer, List<LineView> lines,
                              String createdAt, String allocatedAt, List<AllocationView> allocations,
                              Map<String, List<PickTaskView>> pickLists, List<ShipmentView> shipments) {}

    public record WarehouseView(String id, String name, int x, int y) {}

    public record ProductView(String sku, String name, int weightGrams) {}

    public record WorldView(String clock, String clockDay, List<WarehouseView> warehouses, List<ProductView> products) {}

    public record InventoryRow(String warehouseId, String sku, String bin, int onHand, int reserved, int available) {}

    public record ClockView(String time, String day) {}

    public record RestockResult(List<String> allocated) {}

    public record QueueView(OrderSummary next) {}

    public record ErrorView(String error, String message, String trace) {}
}
