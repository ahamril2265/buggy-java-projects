# Warehouse Order Fulfillment: answer key

**Do the exam first.** This folder is the clean reference (scores 100/100). The exam copy is `../WarehouseFulfillment` (starts at 65/100).

`scripts/bugs.py` lists every seeded change as an exact before/after; `python scripts/check.py` applies each bug alone and shows what the grader loses.

| # | Feature that fails | File | Points lost alone |
|---|---|---|---|
| B1 | Allocation: exact stock | `allocation/AllocationService.java` | 4 |
| B2 | Allocation: 200-unit orders | `allocation/AllocationVerifier.java` | 3 |
| B3 | Lifecycle: cancel gives stock back | `model/Order.java` (used by `FulfillmentService.cancel`) | 7 |
| B4 | Packing (+ shipment cost) | `packing/PackingService.java` | 10 |
| B5 | Shipping cost: partial kg | `shipping/ShippingCalculator.java` | 4 |
| B6 | Ship date: Friday / weekend | `shipping/ShipDateCalculator.java` | 7 |

---

## B1 · Exact stock is treated as not enough (boundary)

```java
if (available <= line.getValue()) return false;   // bug
if (available <  line.getValue()) return false;   // fix
```

**Symptom:** "a warehouse holding exactly the requested quantity is used". W1 (nearest) has exactly 5 and the order is for 5, but the order goes to W2.
**How to find it:** the spec (5.2) says "available ≥ requested, so exactly enough counts". The single-warehouse check is in `canSupplyEverything`. Read the condition and ask: what happens when `available == requested`?
**Lesson:** off-by-one at a boundary. Always test the "exactly equal" case. The test name points straight at it.

## B2 · `Integer` compared with `!=` (identity, not value)

```java
if (got == null || got != entry.getValue()) return false;        // bug
if (got == null || !got.equals(entry.getValue())) return false;  // fix
```

**Symptom:** "large orders (200 units) are allocated" fails: a 200-unit order with 500 in stock is BACKORDERED. Small orders work.
**Why only large ones:** `Integer` values from −128 to 127 are cached, so two boxed `5`s are the same object and `!=` happens to work. Two boxed `200`s are different objects, so `!=` is true even though the values are equal. `coversExactly` then says the plan does not cover the order.
**How to find it:** "works for small numbers, fails for big ones" is the classic sign of Integer caching. In this code only `AllocationVerifier` compares values taken from a `Map<String, Integer>`.
**Lesson:** never use `==` / `!=` on boxed numbers (or Strings). Use `equals`, or unbox to `int`.

## B3 · `getAllocations()` returns a view, not a snapshot (aliasing)

```java
return Collections.unmodifiableList(allocations);   // bug: a read-only VIEW of the live list
return List.copyOf(allocations);                    // fix: a snapshot
```

**Symptom:** both "cancelling … gives its stock back" tests fail: after `cancel`, the stock stays reserved.
**Why:** `FulfillmentService.cancel` does:
```java
List<Allocation> reserved = order.getAllocations();
order.clearAllocations();                 // clears the live list...
for (Allocation a : reserved) release...  // ...and `reserved` is a view of it: now empty
```
`unmodifiableList` stops *you* from changing the list, but it still shows every change made to the original. The loop releases nothing.
**How to find it:** `cancel` looks correct when you read it. The doc comment of `getAllocations` promises "a snapshot"; check what it actually returns. A debugger breakpoint on the loop shows `reserved.size() == 0`.
**Lesson:** read-only ≠ immutable copy. Know whether a method returns a copy or a view (`List.copyOf` vs `Collections.unmodifiableList` vs the field itself).

## B4 · Packing sorts lightest first

```java
sorted.sort(Comparator.comparingInt(Unit::weightGrams));             // bug: ascending
sorted.sort(Comparator.comparingInt(Unit::weightGrams).reversed());  // fix: heaviest first
```

**Symptom:** 6+6+4+4 kg uses 3 boxes instead of 2; the oversize box comes last instead of first; the shipment costs more.
**Lesson:** first-fit *decreasing*. The algorithm's name is the spec. A comparator's direction is a one-word bug.

## B5 · Billable weight rounded down

```java
return Math.max(1, weightGrams / 1000);           // bug: integer division truncates (2500 g -> 2 kg)
return Math.max(1, (weightGrams + 999) / 1000);   // fix: round up (2500 g -> 3 kg)
```

**Symptom:** 2.5 kg in zone 1 costs 600 instead of 700; 1.001 kg costs as 1 kg.
**Lesson:** integer division truncates. Ceiling division of positive ints: `(a + b − 1) / b`, or `Math.ceilDiv(a, b)` (Java 18+).

## B6 · Weekend skipped only once

```java
if (isWeekend(date)) { date = date.plusDays(1); }      // bug: Saturday -> Sunday, stops
while (isWeekend(date)) { date = date.plusDays(1); }   // fix: keep going until Monday
```

**Symptom:** Friday 15:00 ships on Sunday; Saturday 10:00 ships on Sunday.
**Lesson:** `if` vs `while`. When a condition can still be true after one step, you need a loop. Test the longest run (two weekend days in a row).

---

## How fast should this take?

A practised debugger fixes each of these in 3–8 minutes: read the failing test, open the class that owns the rule, compare it with the spec, fix, re-run. B2 and B3 take longer because the code *looks* right; they need knowledge of Java semantics (boxing, views).

The common technique: **localise from the symptom.** Failing test → spec rule → owning class → the exact line. Don't read the whole codebase first.
