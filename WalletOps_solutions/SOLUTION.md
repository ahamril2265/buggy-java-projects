# WalletOps - answer key

**Do not read this before you have tried.** This folder (`WalletOps_solutions/`) is the clean reference: the same app without the seeded code bugs. It is outside your `WalletOps` repo on purpose and is never deployed.

- Levels 1 and 2 are generated at runtime, so they have no code fix: the table below says what each injected fault is, the symptom it causes, and the right resolution.
- Levels 3 and 4 are 18 bugs seeded in the code. Each one is described with its location, the symptom the generator shows, the fix, and the concept behind it.

`scripts/bugs.py` holds every seeded change as an exact before/after. `scripts/mutation_check.py` applies each bug alone to the clean code and proves a scenario catches it.

---

## Level 1 · Ops incidents (runtime, no code change)

| Fault | Symptom / ticket | Right resolution | Wrong turns |
|---|---|---|---|
| **Payment provider outage** (the active provider fails) | `High error rate on POST /api/v1/deposits` (and/or withdrawals). Requests show `502 PROVIDER_UNAVAILABLE` naming the provider. | Operations → Payment provider → **secondary**, then Verify. | Retrying deposits; changing code. The error names the failing dependency. |
| **Slow fraud screening** (fraud check takes ~2 s) | `Slow responses on POST /api/v1/transfers`; p95 above 1500 ms; deposits/withdrawals fast. | Operations → Fraud screening → **async**, then Verify. | Disabling notifications (wrong dependency). Only transfers are slow, and only transfers call the fraud check. |
| **Notification gateway down** | `High error rate on POST /api/v1/transfers`; 500s whose server-side error says `Notification gateway timed out`. The stack trace points at `notify()` in `transfers.ts`. | Operations → Notifications **off**, then Verify. | Failing over the payment provider. Bonus lesson: a non-critical dependency (notifications) sits on the critical path of a money transfer. The long-term fix would be to notify after commit / asynchronously. |
| **FX feed stale** (the active FX source returns nothing) | `FX rates are not being refreshed`: consecutive failures, last error `HTTP 504`. After 60 minutes cross-currency transfers start failing with `503 FX_RATES_STALE`. | Operations → FX source → **backup**, then Verify (it runs a refresh). | Unpinning rates (nothing is pinned). |

When the ticket is verified the generator marks the fault resolved ("upstream recovered"). Faults also heal on their own after 6 hours.

## Level 2 · Config & data (runtime, no code change)

| Fault | Symptom / ticket | Right resolution | Wrong turns |
|---|---|---|---|
| **Config drift** (one of: transfer bps changed, a withdrawal fee multiplied, a max fee multiplied, a daily limit divided by 10) | `Live configuration differs from the published terms`. With level 3 on, also fee/limit scenario tickets. | Compare Operations → Fees and limits with Guide → Published terms; set the drifted value back; Verify. | Changing the code or `contract.ts`. The code was right; the configuration was wrong. |
| **Balance drift** (a seed account's stored balance was edited directly) | `Account balances disagree with the ledger`, naming the account and the difference. | Operations → Balance check → **Set balance = ledger**. The ledger is the source of truth: it is append-only and every entry belongs to a balanced transaction. | **Adjust ledger to balance** makes the account "agree", but books the unexplained difference to the suspense account and opens `Suspense account is not empty`. That is how a bad manual edit becomes permanent. |
| **Stuck pending deposit** (provider callback lost) | `Transactions stuck in pending`, with the provider reference. | Operations → Pending transactions → **Re-query provider** (settles it and posts the ledger entries), then Verify. | Creating a new deposit for the customer: that would pay them twice. |
| **FX rate corruption** (a rate pinned by hand at an inverted / 100x value) | `FX rate outside the expected range`; source `manual-override`, pinned. With level 3 on, cross-currency scenarios credit wrong amounts. | Operations → FX rates → **Unpin** (refreshes from the feed), then Verify. | Refreshing alone does not help: pinned rates are skipped by design. |

---

## Levels 3 and 4 · The code bugs

Ticket fingerprints are `scenario:<scenario>:<check>`. The **same ticket** can have a config cause (level 2) or a code cause (level 3). Rule them out in that order.

### Fees - `src/lib/wallet/fees.ts`

**C01 · Fee rounded down.**
`const raw = Math.floor((amountMinor * fees.transferBps) / 10_000);` (the `basisPoints` import was dropped).
*Symptom:* `Transfer fee does not match the published schedule`. A fee that should be 76 is 75, but only when the fraction is ≥ .5.
*Fix:* `const raw = basisPoints(amountMinor, fees.transferBps);` (half-up, exact BigInt arithmetic).
*Concept:* the rounding mode is part of the spec. `Math.floor`, `Math.round` (half-up for positives, but on floats) and banker's rounding all differ. Money uses integer minor units and an explicit rounding rule.

**C02 · Maximum fee multiplied by 100.**
`const max = fees.transferMaxMinor[currency] * 100; // configured in major units`
*Symptom:* same ticket. Large transfers are charged far more than the cap.
*Fix:* `const max = fees.transferMaxMinor[currency];`. The settings are already in minor units, and the comment lies.
*Concept:* unit confusion (major vs minor units). Never trust a comment over the type and the spec.

### Money - `src/lib/wallet/money.ts`

**C04 · Yen treated as having cents.**
`return MINOR_UNITS[currency] || 2;`
*Symptom:* `Cross-currency transfer credited the wrong amount` (SEV1) whenever JPY is involved: off by a factor of 100. Yen balances also display as `40,000.00 JPY` instead of `4,000,000 JPY`.
*Fix:* `return MINOR_UNITS[currency];`
*Concept:* `||` falls back on every *falsy* value, and `0` is falsy. Use `??` (only `null`/`undefined`), or no fallback at all when the table is complete.

### Transfers - `src/lib/wallet/transfers.ts`

**C03 · Fee on own-account transfers.**
`const fee = sameCustomer && fromCurrency === toCurrency ? 0 : transferFee(...)`
*Symptom:* `Fee charged on a transfer between a customer's own accounts`.
*Fix:* `const fee = sameCustomer ? 0 : transferFee(...)`. A customer has one account per currency, so "same customer AND same currency" can never be true and the exemption never applies.
*Concept:* a condition that can never be true. Ask "when is this branch taken?" for every branch.

**C10 · Frozen check on the wrong side.**
`if (to.status === "frozen") throw new AccountFrozenError(to.id);`
*Symptom:* `Frozen account was able to send money` (SEV1) **and** `Transfer to a frozen account was refused`.
*Fix:* `if (from.status === "frozen") throw new AccountFrozenError(from.id);`
*Concept:* read the rule ("frozen accounts cannot SEND"); one bug, two opposite symptoms.

**C18 · Daily limit checked before the lock (level 4).**
The limit check was moved before `lockAccounts` "to fail fast", using an unlocked `getAccount`.
*Symptom:* `Daily limit exceeded by concurrent transfers`. It only shows once C15 is fixed; before that the missing locks make everything racy anyway.
*Fix:* lock first, then check the funds and the limit inside the lock (the clean order: lock → frozen → funds → limit).
*Concept:* **check-then-act** must happen under the same lock. In READ COMMITTED, a check made before the lock sees a world that is already gone when you act.

### Refunds - `src/lib/wallet/refunds.ts`

**C05 · Refund compared with the original amount, not with what remains.**
`if (amount > original.amountMinor)`
*Symptom:* `Refunds exceed the original transfer` (SEV1): three refunds of 40% each are all accepted.
*Fix:* `if (amount > remaining)`
*Concept:* state accumulates. Validate against the *current* remaining amount, not the initial one.

**C06 · Refund converted at today's rate.**
For cross-currency refunds `clawBack = convertMinor(amount, source, recipient, current rates)` (the `divRoundHalfUp` import was replaced).
*Symptom:* `Cross-currency refund used the wrong amount` (SEV1). The recipient keeps money after a full refund: the spread is applied a second time and the rate has moved.
*Fix:* the proportional rule from the original transfer: `amount === remaining ? credited - alreadyClawedBack : round_half_up(amount * credited / original.amount)`. Restore the `divRoundHalfUp` import.
*Concept:* reversals use the **original** terms. Storing what actually happened (`creditedMinor`) beats recomputing it.

### Limits - `src/lib/wallet/limits.ts`

**C07 · Withdrawals do not count towards the limit.**
`eq(transactions.type, "transfer")` instead of `inArray(type, ["transfer", "withdrawal"])`.
*Symptom:* `Daily outgoing limit is not enforced` after a withdrawal plus transfers.
*Fix:* count both types.
*Concept:* the spec says "transfers + withdrawals". Every word of a rule needs a test.

### Withdrawals - `src/lib/wallet/withdrawals.ts`

**C08 · Funds check ignores the fee.**
`if (account.balanceMinor < input.amountMinor)`
*Symptom:* `Withdrawal allowed beyond the available balance` (SEV1): the account ends at −1.
*Fix:* `if (account.balanceMinor < required)`, where `required = amount + fee`.
*Concept:* the check must cover everything you are about to debit.

### API layer - `src/lib/api/operations.ts`, `src/lib/wallet/errors.ts`

**C09 · Zero amounts accepted.**
`z.number().int().nonnegative()`
*Symptom:* `Invalid request was not refused with 400`: a transfer of 0 is accepted (and charges the minimum fee).
*Fix:* `.positive()`
*Concept:* boundary values: 0 is neither positive nor negative.

**C11 · `AccountFrozenError` is not a `DomainError`.**
It `extends Error` and copies `status`/`code` fields, so `toErrorOutcome` (`instanceof DomainError`) treats it as a crash.
*Symptom:* `Server errors (500) during frozen accounts`: a business refusal turns into a 500 with a stack trace. It shows up once C10 is fixed (or, before that, on the recipient path).
*Fix:* `export class AccountFrozenError extends DomainError { constructor(id) { super(422, "ACCOUNT_FROZEN", "Account is frozen", { accountId: id }); } }`
*Concept:* duck typing vs `instanceof`. Error mapping by class hierarchy only works if the class is really in the hierarchy. Also, a 500 for a business rule pollutes the error-rate SLO.

### Idempotency - `src/lib/api/idempotency.ts`

**C12 · The request hash ignores the values.**
`canonicalJson(Object.keys(input).sort())`: only the field *names* are hashed.
*Symptom:* `Idempotency key reused for a different request was not refused`: a different amount with the same key replays the first response.
*Fix:* `canonicalJson(input)`
*Concept:* a fingerprint must cover everything that makes two requests different.

**C13 · Failed responses are stored.**
Responses with status `< 500` are stored, so a `422 insufficient funds` is replayed forever.
*Symptom:* `Retry after a failed request keeps failing`.
*Fix:* store only `2xx` (and release the key otherwise, so the client can retry).
*Concept:* idempotency protects *effects*. A request that had no effect may be retried.

**C17 · Check-then-insert instead of claim-first (level 4).**
The buggy version SELECTs the key, runs the operation, and only then INSERTs. Eight simultaneous retries all see "no key" and all run.
*Symptom:* `Simultaneous retries created duplicate transactions` (SEV1).
*Fix:* claim the key **atomically** before running: `INSERT ... ON CONFLICT DO NOTHING RETURNING`. Exactly one request wins; the others get `409 IDEMPOTENCY_IN_PROGRESS` or the stored response. Delete the claim if the operation fails or throws.
*Concept:* the database's unique constraint is the only reliable arbiter between concurrent requests.

### History - `src/lib/wallet/history.ts`

**C14 · Cursor is inclusive.**
`lte(transactions.seq, cursor)`
*Symptom:* `Transaction history pages skip or repeat items` (SEV4): the last item of every page reappears first on the next one.
*Fix:* `lt(...)` (and import `lt` again).
*Concept:* keyset pagination: "after the cursor" means strictly after.

### Locking - `src/lib/wallet/accounts.ts` (`lockAccounts`)

The seeded version loops over the ids **in request order** with a plain `SELECT` (no `FOR UPDATE`). That is two bugs in one function, and the first hides the second.

**C15 · No row locks (level 4).**
*Symptom:* `Concurrent transfers overdrew an account` (SEV1): ten simultaneous transfers all see the same balance and all pass the funds check; the balance ends negative.
*Fix:* lock the rows: `SELECT ... FOR UPDATE`.
*Concept:* lost update / double spend. A read without a lock is a snapshot, not a promise.

**C16 · Locks taken in request order (level 4, appears after fixing C15).**
Once you add `FOR UPDATE` inside the loop, A→B locks A then B while B→A locks B then A.
*Symptom:* `Server errors (500) during opposing concurrent transfers`, with error `deadlock detected (postgres 40P01)`.
*Fix:* lock all the accounts in **one** statement, **sorted by id**: `where(inArray(id, sorted)).orderBy(asc(id)).for("update")`. The ledger already updates system accounts after customer accounts, in id order, so the whole system has one global lock order.
*Concept:* deadlocks come from inconsistent lock ordering. Fixing a race by adding locks can create a deadlock; that is why C15 masked C16.

---

## Bugs that hide other bugs

- **C15 → C16 → C18.** No locks means no deadlocks and an unprotected limit check. Add locks and deadlocks appear (C16). Fix the order and the limit race (C18) is still there.
- **C05 → C06.** The refunds scenario stops at the first broken rule. While refunds can exceed the original (C05), it never reaches the cross-currency part, so the wrong-rate refund (C06) only gets its ticket after C05 is fixed.
- **C10 → C11.** While the frozen check is on the wrong side, the frozen error is thrown on the *recipient* path. Fix C10 and it is thrown on the sender path, and C11 turns it into a 500.
- **C17 + C13 + C12** all live in `withIdempotency`; each shows a different ticket.
- **Config drift (L2) and C01/C02 (L3)** produce the same fee ticket: compare the live settings with the published terms *before* reading code.
- **FX corruption (L2) and C04 (L3)** both produce "credited the wrong amount": look at which currencies are involved and at the pinned rates.

## A good order

1. Turn on **level 1** only and resolve a few ops incidents: learn the console, the request log and Verify.
2. Add **level 2**: learn source of truth vs derived data (ledger vs balance) and config vs code.
3. Turn on **level 3**. Fix one scenario's tickets at a time: fees (C01, C02, C03), conversion (C04), refunds (C05, C06), limits (C07), withdrawals (C08), validation (C09), frozen (C10, C11), idempotency (C12, C13), history (C14).
4. Turn on **level 4**: C15, then C16, then C18 and C17.

## Things you should be able to explain afterwards

1. Why money is stored as integer minor units, and why yen is different.
2. Why the ledger, not the balance column, is the source of truth.
3. What an idempotency key protects, and why the key must be claimed atomically.
4. Check-then-act races, `SELECT ... FOR UPDATE`, and why lock order matters.
5. Why a business error must never become a 500.
6. The difference between mitigating an incident and fixing its cause.
