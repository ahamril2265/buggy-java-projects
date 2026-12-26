package com.warehouse.packing;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Packs units into as few boxes as possible with FIRST-FIT DECREASING:
 *   1. sort the units from heaviest to lightest;
 *   2. put each unit into the first open box it fits in (a box may reach the limit exactly);
 *   3. if it fits nowhere, open a new box.
 * A unit heavier than the limit on its own gets its own oversize box.
 * Boxes are numbered 1, 2, 3... in the order they were opened.
 */
public class PackingService {
    public static final int DEFAULT_MAX_BOX_GRAMS = 10_000;

    private final int maxBoxGrams;

    public PackingService() {
        this(DEFAULT_MAX_BOX_GRAMS);
    }

    public PackingService(int maxBoxGrams) {
        if (maxBoxGrams <= 0) throw new IllegalArgumentException("box limit must be positive");
        this.maxBoxGrams = maxBoxGrams;
    }

    public int maxBoxGrams() {
        return maxBoxGrams;
    }

    public List<Box> pack(List<Unit> units) {
        List<Unit> sorted = new ArrayList<>(units);
        sorted.sort(Comparator.comparingInt(Unit::weightGrams).reversed());

        List<Box> boxes = new ArrayList<>();
        for (Unit unit : sorted) {
            if (unit.weightGrams() > maxBoxGrams) {
                Box oversize = new Box(boxes.size() + 1, true);
                oversize.add(unit);
                boxes.add(oversize);
                continue;
            }
            Box target = null;
            for (Box box : boxes) {
                if (!box.oversize() && box.weightGrams() + unit.weightGrams() <= maxBoxGrams) {
                    target = box;
                    break;
                }
            }
            if (target == null) {
                target = new Box(boxes.size() + 1, false);
                boxes.add(target);
            }
            target.add(unit);
        }
        return boxes;
    }
}
