package com.warehouse.api;

import com.warehouse.api.ApiViews.OrderDetail;
import com.warehouse.api.ApiViews.OrderSummary;
import com.warehouse.api.ApiViews.PlaceOrderRequest;
import com.warehouse.api.ApiViews.QueueView;
import com.warehouse.api.ApiViews.RestockRequest;
import com.warehouse.api.ApiViews.RestockResult;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Orders: place, inspect, and move through pick -> pack -> ship (or cancel). Restock and backorders. */
@RestController
@RequestMapping("/api")
public class OrderController {

    private final FulfillmentFacade facade;

    public OrderController(FulfillmentFacade facade) {
        this.facade = facade;
    }

    @GetMapping("/orders")
    public List<OrderSummary> orders() {
        return facade.orders();
    }

    @GetMapping("/orders/{id}")
    public OrderDetail order(@PathVariable("id") String id) {
        return facade.order(id);
    }

    @PostMapping("/orders")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderDetail place(@RequestBody PlaceOrderRequest request) {
        return facade.placeOrder(request);
    }

    /** action: pick, pack, ship or cancel. */
    @PostMapping("/orders/{id}/{action}")
    public OrderDetail action(@PathVariable("id") String id, @PathVariable("action") String action) {
        return facade.orderAction(id, action);
    }

    @GetMapping("/backorders")
    public List<OrderSummary> backorders() {
        return facade.backorders();
    }

    @GetMapping("/queue")
    public QueueView queue() {
        return facade.queue();
    }

    @PostMapping("/restock")
    public RestockResult restock(@RequestBody RestockRequest request) {
        return facade.restock(request);
    }
}
