package com.warehouse.picking;

import com.warehouse.model.BinLocation;

public record PickTask(String warehouseId, BinLocation bin, String sku, int quantity) {}
