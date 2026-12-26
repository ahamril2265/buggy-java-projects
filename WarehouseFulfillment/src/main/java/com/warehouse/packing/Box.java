package com.warehouse.packing;

import java.util.ArrayList;
import java.util.List;

/** A shipping box. An oversize box holds a single unit that is heavier than a normal box allows. */
public final class Box {
    private final int number;
    private final boolean oversize;
    private final List<Unit> units = new ArrayList<>();
    private int weightGrams;

    Box(int number, boolean oversize) {
        this.number = number;
        this.oversize = oversize;
    }

    void add(Unit unit) {
        units.add(unit);
        weightGrams += unit.weightGrams();
    }

    public int number() { return number; }
    public boolean oversize() { return oversize; }
    public int weightGrams() { return weightGrams; }
    public List<Unit> units() { return List.copyOf(units); }

    @Override
    public String toString() {
        return "Box#" + number + "(" + weightGrams + "g, " + units.size() + " units" + (oversize ? ", oversize" : "") + ")";
    }
}
