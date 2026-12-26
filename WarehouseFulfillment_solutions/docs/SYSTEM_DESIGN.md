# Warehouse Order Fulfillment Service: system design

This document is the **specification**. When the code and this document disagree, the code is wrong.

---

## 1. Purpose

The service takes customer orders and gets them out of the door:

1. **Allocate:** decide which warehouses supply the order, and reserve that stock.
2. **Pick:** tell each warehouse which bins to walk to.
3. **Pack:** put the units into as few boxes as possible.
4. **Ship:** price each box with the carrier, set the ship date, and remove the stock.

Orders that cannot be supplied wait as **backorders** and are retried after every restock. Orders can be **cancelled** until they are picked.

It is a **Spring Boot 4.2** application with an in-memory domain (no database). The business rules live in framework-free domain classes; the entry point of the domain is `FulfillmentService`. Spring Boot adds a REST API, a web UI and the dev tooling around it (see section 2.1 and `docs/DEV_ENVIRONMENT.md`).

---

## 2. Architecture

```mermaid
flowchart TD
    Client([Caller / tests]) --> FS[FulfillmentService<br/>orchestrator]
    FS --> AS[AllocationService<br/>plans allocations]
    FS --> AV[AllocationVerifier<br/>plan covers the order?]
    FS --> INV[InventoryService<br/>onHand / reserved / available]
    FS --> PLG[PickListGenerator]
    FS --> PS[PackingService<br/>first-fit decreasing]
    FS --> SC[ShippingCalculator<br/>zones, carrier cost]
    FS --> SD[ShipDateCalculator<br/>cutoff, business days]
    FS --> Q[FulfillmentQueue<br/>what to pick next]
    AS --> INV
    PLG --> INV
```

| Package | Class | Responsibility |
|---|---|---|
| `fulfillment` | `FulfillmentService` | Orchestrates the order lifecycle; owns orders, backorders, the queue and shipments. |
| | `FulfillmentQueue` | Allocated orders waiting to be picked, in pick order. |
| | `Shipment` | What one warehouse sends for one order: boxes, zone, cost and ship date. |
| `allocation` | `AllocationService` | Plans which warehouses supply each SKU. Read-only: it never reserves. |
| | `AllocationVerifier` | Merges order lines per SKU and checks that a plan covers the order exactly. |
| `inventory` | `InventoryService` | Stock per (warehouse, SKU): reserve, release, consume, restock. |
| `picking` | `PickListGenerator`, `PickTask` | Pick lists per warehouse, in walking order. |
| `packing` | `PackingService`, `Box`, `Unit` | Bin packing of units into boxes. |
| `shipping` | `ShippingCalculator` | Delivery zone and carrier cost. |
| | `ShipDateCalculator` | Ship date from the allocation time. |
| `model` | `Order`, `OrderLine`, `Allocation`, `Warehouse`, `Product`, `Point`, `BinLocation`, `OrderStatus`, `Priority` | Domain model. |
| `common` | `ManualClock` | A controllable `java.time.Clock` for tests and the demo. |

Time always comes from the injected `Clock`, never from `LocalDateTime.now()` directly.

### 2.1 Spring Boot layers

```mermaid
flowchart LR
    UI[Web UI<br/>static/] --> C[REST controllers<br/>api/OrderController, WorldController]
    C --> F[FulfillmentFacade<br/>@Service, application layer]
    F --> FS[FulfillmentService<br/>domain]
    F --> CW[CurrentWorld<br/>config/]
    CW --> WF[WorldFactory<br/>builds the domain graph]
    WF --> FS
    C -. errors .-> EH[ApiExceptionHandler<br/>@RestControllerAdvice]
```

| Layer | Package | Responsibility |
|---|---|---|
| Web | `api` | REST endpoints under `/api`, request/response DTOs (`ApiViews`), exception → HTTP status mapping |
| Application | `api.FulfillmentFacade` | Serialises calls into the (single-threaded) domain, records the activity log, maps domain objects to DTOs |
| Configuration | `config` | The demo world from `application.yml` (`warehouse.demo`), `WorldFactory` (builds the domain objects), `CurrentWorld` (the world the API uses; resettable) |
| Domain | `model`, `inventory`, `allocation`, `picking`, `packing`, `shipping`, `fulfillment`, `common` | All business rules of section 5. Plain Java, no Spring |
| Dev tooling | `dev` (profile `dev`) | Live recompile + restart, test runner, exam clock, console |

---

## 3. Data model

```mermaid
classDiagram
    class Order {
        id: String
        customerLocation: Point
        priority: Priority
        lines: List~OrderLine~
        status: OrderStatus
        allocations: List~Allocation~
        createdAt / allocatedAt
    }
    class OrderLine { sku; quantity }
    class Allocation { warehouseId; sku; quantity }
    class Warehouse { id; name; location: Point }
    class Product { sku; name; weightGrams }
    class Stock { onHand; reserved; bin: BinLocation }
    Order "1" --> "*" OrderLine
    Order "1" --> "*" Allocation
    Allocation --> Warehouse
    Stock --> Warehouse
    Stock --> Product
```

- **Quantities** are whole units. **Weights** are grams. **Money** is `long` cents. **Distances** are whole km.
- `Order.getAllocations()` returns a **snapshot**: changing the order afterwards does not change a list obtained earlier.
- Order ids are `ORD-0001`, `ORD-0002`, … in placement order.

---

## 4. Order lifecycle

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> ALLOCATED: stock reserved
    CREATED --> BACKORDERED: cannot be covered
    BACKORDERED --> ALLOCATED: restock
    ALLOCATED --> PICKED: pick()
    PICKED --> PACKED: pack()
    PACKED --> SHIPPED: ship()
    CREATED --> CANCELLED
    BACKORDERED --> CANCELLED
    ALLOCATED --> CANCELLED
    SHIPPED --> [*]
    CANCELLED --> [*]
```

- Any other transition throws `IllegalStateException` and leaves the order unchanged.
- `placeOrder` immediately tries to allocate: the caller gets an order that is `ALLOCATED` or `BACKORDERED`.
- An order can be cancelled only while `CREATED`, `BACKORDERED` or `ALLOCATED`. Cancelling **releases every reservation** of the order in every warehouse, removes it from the backorders and from the pick queue.

---

## 5. Business rules

### 5.1 Inventory

For each (warehouse, SKU):

| Field | Meaning |
|---|---|
| `onHand` | units physically on the shelf |
| `reserved` | units promised to allocated, not yet shipped orders |
| `available` | `onHand − reserved`: what new orders may take |

| Operation | Effect |
|---|---|
| `reserve(q)` | `reserved += q`. If `q > available`, throws `InsufficientStockException` and changes nothing. |
| `release(q)` | `reserved −= q` (cancellation). |
| `consume(q)` | `reserved −= q` and `onHand −= q` (the units shipped). |
| `restock(q)` | `onHand += q`. |

A SKU that is not stocked in a warehouse has 0 available there.

### 5.2 Allocation

Distance from a warehouse to a customer is the Manhattan distance `|x1−x2| + |y1−y2|`. Warehouses are ranked **nearest first; equal distance → lowest warehouse id**.

Lines with the same SKU are first **combined** (2 + 3 of SKU A = 5 of A).

1. **Single warehouse first.** If one or more warehouses can supply **every** SKU of the order **in full** (available ≥ requested, so exactly enough counts), the nearest of them supplies the whole order. One warehouse means one shipment, so this beats splitting even when a nearer warehouse has part of the order.
2. **Otherwise split.** For each SKU, take what the nearest warehouse has available, then the next nearest, until the quantity is covered.
3. **All or nothing.** If any SKU cannot be fully covered by all warehouses together, **nothing is reserved** and the order becomes `BACKORDERED`.

Before reserving, `FulfillmentService` checks that the plan covers the order **exactly** (same SKUs, same total per SKU, for any quantity). Allocation records `allocatedAt` = now.

### 5.3 Backorders

- Backorders are kept in arrival order.
- After every `restock`, each backorder is retried **oldest first** with the normal allocation rules.
- An order that still cannot be allocated **keeps its place and does not block** younger orders that now fit.

### 5.4 Pick queue

`nextOrderToPick()` returns the allocated order to pick next:

1. `PRIME` before `STANDARD`;
2. then the earliest `allocatedAt`;
3. then the lowest order id.

Picked and cancelled orders leave the queue.

### 5.5 Picking

`pick(orderId)` returns one pick list **per warehouse** of the order. Allocations of the same SKU in the same warehouse become one task. Tasks are in walking order: **aisle ascending, then shelf ascending**, then SKU. Bins print as `A05-S2` (aisle 5, shelf 2).

### 5.6 Packing

Each warehouse packs its own units. Box limit: **10 000 g**.

**First-fit decreasing:**
1. Sort the units **heaviest first**.
2. Put each unit into the **first** open box it fits in. A box may reach the limit **exactly**.
3. If it fits in no open box, open a new box.

A unit heavier than the limit goes alone into an **oversize** box. Boxes are numbered in the order they are opened.

Example: units of 6, 6, 4 and 4 kg go into two boxes of 10 kg each.

### 5.7 Shipping cost

| Zone | Distance warehouse → customer | Cost per box (cents) |
|---|---|---|
| 1 | ≤ 50 km | 400 + 100 × billable kg |
| 2 | ≤ 200 km | 600 + 150 × billable kg |
| 3 | > 200 km | 900 + 250 × billable kg |

**Billable kg** = the box weight in kg **rounded up** to a whole kg, minimum 1 (1 001 g → 2 kg; 300 g → 1 kg). A shipment costs the sum of its boxes.

### 5.8 Ship date

- Warehouses ship **Monday to Friday**.
- Allocated on a business day **before 14:00** → ships the **same day**.
- Otherwise (at or after 14:00, or on a weekend) → ships on the **next business day**.
- Examples: Monday 13:59 → Monday; Monday 14:00 → Tuesday; Friday 15:00 → Monday; Saturday 10:00 → Monday.

The ship date of a shipment is computed from the order's `allocatedAt`.

---

## 6. Main flows

### Place an order

```mermaid
sequenceDiagram
    participant C as Caller
    participant F as FulfillmentService
    participant A as AllocationService
    participant V as AllocationVerifier
    participant I as InventoryService
    C->>F: placeOrder(location, priority, lines)
    F->>A: plan(order)
    A->>I: available(w, sku) ...
    A-->>F: Optional<List<Allocation>>
    alt plan exists and V.coversExactly(...)
        F->>I: reserve(w, sku, qty) for each allocation
        F->>F: order ALLOCATED, add to queue
    else
        F->>F: order BACKORDERED, add to backorders
    end
    F-->>C: order
```

### Cancel an order

`cancel` takes the order's allocations, clears them on the order, releases each one in the inventory, removes the order from backorders and queue, and sets `CANCELLED`.

### Pack an order

`pack` groups the allocated units per warehouse, packs them (5.6), computes the zone from the warehouse→customer distance (5.7), the cost, and the ship date (5.8), and returns one `Shipment` per warehouse.

---

## 7. Non-goals

No persistence, concurrency control, partial shipments of an allocated order, returns, carrier integration or holidays. Weekends are the only non-business days.

---

## 8. How the system is tested

The grader is **33 JUnit 5 tests** in `src/test/java/com/warehouse/grader`, one class per feature (`InventoryTest`, `AllocationTest`, `OrderLifecycleTest`, …), each test annotated with its `@Points`. They run as `@SpringBootTest` with the `test` profile; every test gets a fresh world from the same `WorldFactory` the application uses: three warehouses W1 (0,0), W2 (100,0) and W3 (300,0), five products, no stock (each test adds its own), and the clock on Monday 23 November 2026 10:00. Each test drives the public domain API and checks one rule of this document.

`mvnw test` prints the score report: the points of the passing tests, out of 100.
