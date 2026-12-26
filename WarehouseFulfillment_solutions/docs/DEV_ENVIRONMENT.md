# Dev environment (Spring Boot)

`start.cmd` / `start.sh` runs the application with everything you need to debug it interactively: the web UI, the REST API, a debugger port, live reload, the grader and the exam timer.

## Architecture

```
 start.cmd ──► mvnw spring-boot:run  (one JVM, debugger on :5005)
                 │
                 └─ Spring Boot app  http://localhost:8780
                      ├─ static/        web UI (index.html, app.js, styles.css)
                      ├─ api/           REST controllers ──► FulfillmentFacade ──► YOUR domain code
                      ├─ config/        demo world (application.yml) → WorldFactory → CurrentWorld
                      └─ dev/           (dev profile only)
                           ├─ SourceWatcher   save in src/main/java → javac → DevTools restart
                           ├─ TestRunner      "Run tests" → mvnw test (builds into target/grader)
                           ├─ DevController   /dev/status, /dev/console, /dev/tests/run, /dev/exam
                           └─ ExamClock       .exam-start / .exam-history
```

### Request flow

`Browser → OrderController (/api/orders) → FulfillmentFacade → FulfillmentService → AllocationService / InventoryService / …`

- The **domain classes** (`model`, `inventory`, `allocation`, `picking`, `packing`, `shipping`, `fulfillment`) are plain Java with no Spring annotations. `WorldFactory` is the one place that builds them, for the running app and for the grader alike. That keeps the bugs exactly where they were, and makes the demo world resettable at any time.
- `FulfillmentFacade` (`@Service`) is the application layer: it serialises calls (the domain is not thread-safe), records the activity log, and maps domain objects to the DTOs in `ApiViews`.
- `ApiExceptionHandler` (`@RestControllerAdvice`) maps exceptions to HTTP:

  | Exception | Status |
  |---|---|
  | `NoSuchElementException` | 404 |
  | `IllegalArgumentException`, bad JSON | 400 |
  | `IllegalStateException`, `InsufficientStockException` | 409 |
  | anything else | 500, with the stack trace in the response and the log |

### Profiles

| Profile | When | What |
|---|---|---|
| `dev` | the default (running the app) | adds the `dev` package: live reload, test runner, exam clock, console capture |
| `test` | the grader (`@ActiveProfiles("test")`) | no dev beans, quiet logging |

## Ports

| Port | What | If it is taken |
|---|---|---|
| 8780 | the app (UI + API) | the next free port is used and the console prints it; or `start --port 9300` |
| 5005 | debugger (JDWP) | `start.cmd` starts the app without the debugger and says so |

## Live reload

| You do | What happens |
|---|---|
| Save a `.java` file under `src/main/java` | About 1 s later the sources are compiled into `target/classes` (the APP pill shows *recompiling…*) |
| It compiles | The app restarts in the same JVM (Spring DevTools, about 2 s). **An attached debugger stays attached.** The demo data is reset |
| It does not compile | A red banner shows the compiler error; **the previous version keeps running** |

DevTools restarts only when the watcher has compiled your code successfully (it touches `target/classes/.reloadtrigger`). Class files that your IDE writes on its own do not restart the app halfway. **Restart app** in the header restarts on demand; **Reset data** goes back to the demo world without a restart.

## Attaching your IDE's debugger

### Option A: run the app from the IDE (simplest)

Open the `WarehouseFulfillment` folder (as a Maven project), open `WarehouseApplication.java` and press **Debug**. Breakpoints work immediately. The UI is still at <http://localhost:8780>.

### Option B: attach to `start.cmd`

**IntelliJ IDEA:** Run → Edit Configurations… → **+** → *Remote JVM Debug* → Host `localhost`, Port `5005` → Debug.

**VS Code** (Extension Pack for Java), in `.vscode/launch.json`:

```json
{
  "version": "0.2.0",
  "configurations": [
    { "type": "java", "name": "Attach to Warehouse app", "request": "attach", "hostName": "localhost", "port": 5005 }
  ]
}
```

Then set a breakpoint (for example in `AllocationService.plan`) and place an order in the browser. While you are paused, the browser request waits; resume in the IDE.

## The grader (JUnit 5)

- 33 tests in `src/test/java/com/warehouse/grader`, one class per feature, each method with `@Points(n)`; 100 points in total.
- `@SpringBootTest` with `@ActiveProfiles("test")`: the Spring context starts once, and every test gets a fresh world from `WorldFactory`.
- `ScoreReport` (a JUnit Platform `TestExecutionListener`) prints the report, writes `grader-results.tsv` for the UI and records the run on the exam clock.
- Failing tests do not fail the Maven build (`testFailureIgnore`): they are your score, not a broken build.
- The UI's **Run tests** runs `mvnw test -Dbuild.dir=target/grader`, so the test build never touches the running app's classes.

## The web UI

| Tab | Use it to |
|---|---|
| **Dashboard** | See stock per warehouse (on hand / reserved / available), order counts, the next order to pick, and the activity log |
| **Place order** | Choose the customer location, priority and lines; see the allocation result and the distance to each warehouse |
| **Orders** | Open any order: allocations, pick lists, shipments (boxes, weights, cost, ship date). **Pick / Pack / Ship / Cancel** are always clickable, so you can try invalid steps too |
| **Backorders & restock** | Restock a SKU and watch backorders get allocated, oldest first |
| **Clock** | Set the simulated time (Monday 13:59 and 14:00, Friday 15:00, Saturday, Sunday…) |
| **Tests** | **Run tests** (or Ctrl+Enter): score, failures first, run history |
| **Console** | Spring Boot's log, recompiles and restarts, and your `System.out.println` output |

## The demo world (`application.yml` → `warehouse.demo`)

| Warehouse | Location | Stock (A Mug 0.5 kg · B Lamp 2 kg · C Chair 6 kg · D Rug 4 kg · E Desk 12 kg) |
|---|---|---|
| W1 North | (0, 0) | A 20, B 5, C 4, D 4, E 0 |
| W2 Central | (100, 0) | A 50, B 10, C 6, D 6, E 2 |
| W3 South | (300, 0) | A 300, B 20, C 0, D 0, E 3 |

The clock starts on **Monday 23 November 2026, 10:00**.

## REST API

JSON in and out, under `http://localhost:8780/api`. Errors: `{ "error": "<ExceptionType>", "message": "…", "trace": … }`.

| Method | Path | Body / result |
|---|---|---|
| GET | `/health` | `{"status":"ok"}` |
| GET | `/world` | warehouses, products, clock |
| GET | `/inventory` | one row per warehouse + SKU |
| GET | `/orders` · `/orders/{id}` | list (newest first) · full detail |
| POST | `/orders` | `{"x":10,"y":0,"priority":"STANDARD","lines":[{"sku":"A","quantity":3}]}` → 201 |
| POST | `/orders/{id}/pick` · `/pack` · `/ship` · `/cancel` | the updated order |
| POST | `/restock` | `{"warehouseId":"W1","sku":"A","quantity":5}` → orders that got allocated |
| GET | `/backorders` · `/queue` | waiting orders · next order to pick |
| GET / POST | `/clock` | `{"time":"2026-11-27T15:00:00"}` |
| GET | `/events` | the activity log |
| POST | `/reset` | back to the demo world |

## Troubleshooting

| Problem | Fix |
|---|---|
| `Java was not found` | Install a JDK 17+ and make sure `java -version` works in a new terminal. |
| The first start is slow | `mvnw` downloads Maven and Spring Boot once (about a minute on a normal connection). |
| The browser did not open | Open the address printed in the console. |
| The APP pill says *restarting…* for a long time | Look at the `start.cmd` window or the Console tab; the app may have failed to start after your change. |
| The debugger cannot attach | Make sure the app runs (green pill) and that it says *debugger :5005*. |
| PowerShell says scripts "cannot be loaded ... not digitally signed" | Use the `.cmd` files; they don't need PowerShell scripts. |
