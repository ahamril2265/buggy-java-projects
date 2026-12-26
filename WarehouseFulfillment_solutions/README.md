# Warehouse Order Fulfillment Service: debugging exam (Spring Boot)

A working order-fulfillment service with **6 bugs** in it, built on **Spring Boot 4.2**. Some features don't behave the way the specification says. Find the bugs and fix them.

This is set up like a real debugging assessment:

| | |
|---|---|
| **Time** | 60 minutes, kept by the exam timer in the web UI |
| **Bugs** | 6, each in a different part of the domain code |
| **Spec** | [`docs/SYSTEM_DESIGN.md`](docs/SYSTEM_DESIGN.md) (the code must do what it says) |
| **Score** | 33 JUnit tests worth 100 points. The report says which **features** fail, never where the bug is |
| **Starting score** | 65 / 100 |

## Start everything: one script

Requirements: a **JDK 17 or newer** (`java -version`). Maven is not needed: the Maven Wrapper (`mvnw`) downloads it, and Spring Boot, on the first run.

**Windows:** double-click **`start.cmd`**, or run `start` in a terminal in this folder.
**macOS / Linux / Git Bash:** `./start.sh`

| Part | Where | What it is |
|---|---|---|
| **Web UI** | <http://localhost:8780> (opens by itself) | Use the system: place orders, pick / pack / ship / cancel, restock, set the clock, see inventory |
| **REST API** | <http://localhost:8780/api> | Spring MVC controllers around **your code** |
| **Debugger** | localhost:5005 | Attach your IDE; breakpoints hit while you click in the UI |
| **Live reload** | automatic | Save a file in `src/main/java`: it is recompiled and the app restarts (Spring DevTools) |
| **Tests + timer** | Tests tab | Runs the 33 JUnit tests (`mvnw test`) against your latest code, with the score and the 60-minute exam clock |

Keep the window that `start.cmd` opens running; closing it stops the app. You can also run `WarehouseApplication` from your IDE with **Debug**, which needs no separate attach step. Details: [`docs/DEV_ENVIRONMENT.md`](docs/DEV_ENVIRONMENT.md).

If port 8780 is taken, the next free port is used and the console prints the real address; or pick one with `start --port 9300`.

### Without the UI

```bash
mvnw test          # Windows: mvnw test, or double-click score.cmd
./mvnw test        # macOS / Linux
```

This prints the score report (the same 33 tests) and shares the exam clock with the UI.

## Rules

1. **Fix the code in the domain packages** (`model`, `inventory`, `allocation`, `picking`, `packing`, `shipping`, `fulfillment`). The bugs are only there.
2. Do not edit `src/test` (the grader), the `api`, `config` and `dev` packages, or the spec.
3. Fix the **cause**, not the symptom. Don't special-case the test inputs.
4. Each bug is a small change (one to three lines). If your fix is big, you're probably in the wrong place.
5. A bug can make more than one test fail.
6. When the score reaches 100, write down for each bug: the symptom, where it was, why it was wrong, and how you found it.

## How to approach it (exam technique)

1. **Run the tests first** (Tests tab) and group the failing tests by feature. Six bugs mean roughly six groups.
2. **Start with the cheapest failure:** a calculation with exact expected numbers (cost, date, packing) is quicker to localise than a lifecycle flow.
3. For each failure: read the **spec section**, then find the **class that owns the rule** (see the component table in the spec), then read that code against the spec line by line.
4. **Reproduce it in the UI.** Set up the same situation as the test (customer location, quantities, clock), then watch what happens. Put a **breakpoint** on the code you suspect, or add a `System.out.println` and read it on the Console tab.
5. **Fix, save, confirm.** The app restarts with your change; repeat the action, then run the tests again.
6. Keep a general checklist in mind (not all of these are in this project): boundaries and off-by-one, rounding and units, loop conditions, equality and identity, shared or mutable state, ordering and comparators, null and empty cases, state transitions, time and dates, and error handling.

## Project layout

```
start.cmd / start.sh         run everything (mvnw spring-boot:run + debugger on 5005)
score.cmd / score.sh         mvnw test: the grader once, in a terminal
mvnw, mvnw.cmd, .mvn/        Maven Wrapper
pom.xml                      Spring Boot 4.2 (webmvc, devtools, test)
docs/SYSTEM_DESIGN.md        the specification and architecture
docs/DEV_ENVIRONMENT.md      the dev environment, debugger setup, REST API

src/main/java/com/warehouse/
  model/ inventory/ allocation/ picking/        THE CODE YOU DEBUG (plain Java, framework-free)
  packing/ shipping/ fulfillment/ common/
  WarehouseApplication.java   @SpringBootApplication
  config/                     demo world from application.yml, WorldFactory, CurrentWorld   (do not edit)
  api/                        REST controllers, DTOs, error handling                       (do not edit)
  dev/                        live reload, test runner, exam clock, console (dev profile)  (do not edit)
src/main/resources/
  application.yml             port, profiles, the demo world
  static/                     the web UI                                                   (do not edit)
src/test/java/com/warehouse/grader/   the 33 JUnit grader tests + score report             (do not edit)
```
