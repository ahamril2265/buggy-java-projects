package com.warehouse.model;

/** A position on the delivery grid, in kilometres. */
public record Point(int x, int y) {
    /** Road distance between two points: Manhattan distance, in km. */
    public int distanceTo(Point other) {
        return Math.abs(x - other.x) + Math.abs(y - other.y);
    }
}
