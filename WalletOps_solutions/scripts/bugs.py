"""The 18 seeded code bugs (levels 3 and 4) as exact text replacements on the clean reference.

Used by scripts/mutation_check.py (each bug alone must be caught) and scripts/seed_bugs.py
(apply all of them to a copy). Order matters for bugs that touch the same lines.
"""

BUGS = [
    # ---------------------------------------------------------------- fees.ts
    {
        "id": "C01", "level": 3, "file": "src/lib/wallet/fees.ts",
        "old": "  const raw = basisPoints(amountMinor, fees.transferBps);\n",
        "new": "  const raw = Math.floor((amountMinor * fees.transferBps) / 10_000);\n",
    },
    {
        "id": "C01b", "level": 3, "file": "src/lib/wallet/fees.ts", "part_of": "C01",
        "old": 'import { basisPoints } from "./money";\n',
        "new": "",
    },
    {
        "id": "C02", "level": 3, "file": "src/lib/wallet/fees.ts",
        "old": "  const max = fees.transferMaxMinor[currency];\n",
        "new": "  const max = fees.transferMaxMinor[currency] * 100; // configured in major units\n",
    },
    # ---------------------------------------------------------------- money.ts
    {
        "id": "C04", "level": 3, "file": "src/lib/wallet/money.ts",
        "old": "  return MINOR_UNITS[currency];\n",
        "new": "  return MINOR_UNITS[currency] || 2;\n",
    },
    # ---------------------------------------------------------------- transfers.ts
    {
        "id": "C03", "level": 3, "file": "src/lib/wallet/transfers.ts",
        "old": "    const fee = sameCustomer ? 0 : transferFee(input.amountMinor, fromCurrency, fees);\n",
        "new": "    const fee = sameCustomer && fromCurrency === toCurrency ? 0 : transferFee(input.amountMinor, fromCurrency, fees);\n",
    },
    {
        "id": "C10", "level": 3, "file": "src/lib/wallet/transfers.ts",
        "old": '    if (from.status === "frozen") throw new AccountFrozenError(from.id);\n',
        "new": '    if (to.status === "frozen") throw new AccountFrozenError(to.id);\n',
    },
    {
        "id": "C18", "level": 4, "file": "src/lib/wallet/transfers.ts",
        "old": "  return db.transaction(async (tx) => {\n    const locked = await lockAccounts(tx, [input.fromAccountId, input.toAccountId]);\n",
        "new": "  return db.transaction(async (tx) => {\n    // fail fast, before taking any locks\n    const sender = await getAccount(input.fromAccountId, tx);\n    await assertWithinDailyLimit(tx, sender, input.amountMinor, limits);\n\n    const locked = await lockAccounts(tx, [input.fromAccountId, input.toAccountId]);\n",
    },
    {
        "id": "C18b", "level": 4, "file": "src/lib/wallet/transfers.ts", "part_of": "C18",
        "old": "    if (from.balanceMinor < required) throw new InsufficientFundsError(from.id, from.balanceMinor, required);\n    await assertWithinDailyLimit(tx, from, input.amountMinor, limits);\n",
        "new": "    if (from.balanceMinor < required) throw new InsufficientFundsError(from.id, from.balanceMinor, required);\n",
    },
    {
        "id": "C18c", "level": 4, "file": "src/lib/wallet/transfers.ts", "part_of": "C18",
        "old": 'import { lockAccounts, systemAccount } from "./accounts";\n',
        "new": 'import { getAccount, lockAccounts, systemAccount } from "./accounts";\n',
    },
    # ---------------------------------------------------------------- refunds.ts
    {
        "id": "C05", "level": 3, "file": "src/lib/wallet/refunds.ts",
        "old": "    if (amount > remaining) {\n",
        "new": "    if (amount > original.amountMinor) {\n",
    },
    {
        "id": "C06", "level": 3, "file": "src/lib/wallet/refunds.ts",
        "old": "    const clawBack =\n      amount === remaining\n        ? original.creditedMinor - alreadyClawedBack\n        : Number(divRoundHalfUp(BigInt(amount) * BigInt(original.creditedMinor), BigInt(original.amountMinor)));\n",
        "new": "    const clawBack =\n      sourceCurrency === recipientCurrency\n        ? amount\n        : convertMinor(amount, sourceCurrency, recipientCurrency, (await getRates(tx)).rates);\n",
    },
    {
        "id": "C06b", "level": 3, "file": "src/lib/wallet/refunds.ts", "part_of": "C06",
        "old": 'import { divRoundHalfUp } from "./money";\n',
        "new": 'import { convertMinor, getRates } from "./fx";\n',
    },
    # ---------------------------------------------------------------- limits.ts
    {
        "id": "C07", "level": 3, "file": "src/lib/wallet/limits.ts",
        "old": '        inArray(transactions.type, ["transfer", "withdrawal"]),\n',
        "new": '        eq(transactions.type, "transfer"),\n',
    },
    # ---------------------------------------------------------------- withdrawals.ts
    {
        "id": "C08", "level": 3, "file": "src/lib/wallet/withdrawals.ts",
        "old": "    if (account.balanceMinor < required) throw new InsufficientFundsError(account.id, account.balanceMinor, required);\n",
        "new": "    if (account.balanceMinor < input.amountMinor) throw new InsufficientFundsError(account.id, account.balanceMinor, required);\n",
    },
    # ---------------------------------------------------------------- operations.ts
    {
        "id": "C09", "level": 3, "file": "src/lib/api/operations.ts",
        "old": "export const amountMinor = z.number().int().positive().max(MAX_AMOUNT_MINOR);\n",
        "new": "export const amountMinor = z.number().int().nonnegative().max(MAX_AMOUNT_MINOR);\n",
    },
    # ---------------------------------------------------------------- errors.ts
    {
        "id": "C11", "level": 3, "file": "src/lib/wallet/errors.ts",
        "old": 'export class AccountFrozenError extends DomainError {\n  constructor(accountId: string) {\n    super(422, "ACCOUNT_FROZEN", "Account is frozen", { accountId });\n  }\n}\n',
        "new": 'export class AccountFrozenError extends Error {\n  readonly status = 422;\n  readonly code = "ACCOUNT_FROZEN";\n  readonly details: Record<string, unknown>;\n  constructor(accountId: string) {\n    super("Account is frozen");\n    this.details = { accountId };\n  }\n}\n',
    },
    # ---------------------------------------------------------------- history.ts
    {
        "id": "C14", "level": 3, "file": "src/lib/wallet/history.ts",
        "old": "  if (options.cursor) conditions.push(lt(transactions.seq, Number(options.cursor)));\n",
        "new": "  if (options.cursor) conditions.push(lte(transactions.seq, Number(options.cursor)));\n",
    },
    {
        "id": "C14b", "level": 3, "file": "src/lib/wallet/history.ts", "part_of": "C14",
        "old": 'import { and, desc, eq, lt, or, type SQL } from "drizzle-orm";\n',
        "new": 'import { and, desc, eq, lte, or, type SQL } from "drizzle-orm";\n',
    },
    # ---------------------------------------------------------------- accounts.ts (two bugs, one function)
    {
        "id": "C15", "level": 4, "file": "src/lib/wallet/accounts.ts",
        "old": "  const unique = [...new Set(ids)].sort();\n  const rows = await tx\n    .select()\n    .from(accounts)\n    .where(inArray(accounts.id, unique))\n    .orderBy(asc(accounts.id))\n    .for(\"update\");\n  const found = new Map(rows.map((row) => [row.id, row]));\n  for (const id of unique) {\n    if (!found.has(id)) throw new NotFoundError(\"Account\", id);\n  }\n  return found;\n",
        "new": "  const found = new Map<string, Account>();\n  for (const id of new Set(ids)) {\n    const [row] = await tx.select().from(accounts).where(eq(accounts.id, id));\n    if (!row) throw new NotFoundError(\"Account\", id);\n    found.set(id, row);\n  }\n  return found;\n",
        "note": "removes FOR UPDATE (C15) AND the ascending order (C16); fixing only C15 exposes C16",
    },
    # ---------------------------------------------------------------- idempotency.ts (three bugs)
    {
        "id": "C12", "level": 3, "file": "src/lib/api/idempotency.ts",
        "old": '  return createHash("sha256").update(canonicalJson(input)).digest("hex");\n',
        "new": '  return createHash("sha256").update(canonicalJson(Object.keys(input as object).sort())).digest("hex");\n',
    },
    {
        "id": "C17", "level": 4, "file": "src/lib/api/idempotency.ts",
        "old": """  const claimed = await db
    .insert(idempotencyKeys)
    .values({ operation, key, requestHash, state: "in_progress" })
    .onConflictDoNothing()
    .returning({ key: idempotencyKeys.key });

  if (!claimed.length) {
    const [existing] = await db.select().from(idempotencyKeys).where(where);
    if (!existing) {
      throw new ConflictError("IDEMPOTENCY_IN_PROGRESS", "A request with this idempotency key is still being processed");
    }
    if (existing.requestHash !== requestHash) {
      throw new ConflictError("IDEMPOTENCY_KEY_REUSED", "This idempotency key was already used for a different request");
    }
    if (existing.state !== "completed") {
      throw new ConflictError("IDEMPOTENCY_IN_PROGRESS", "A request with this idempotency key is still being processed");
    }
    return { status: existing.responseStatus!, body: existing.responseBody, replayed: true };
  }

  let outcome: Outcome;
  try {
    outcome = await run();
  } catch (error) {
    await db.delete(idempotencyKeys).where(where);
    throw error;
  }

  if (outcome.status >= 200 && outcome.status < 300) {
    await db
      .update(idempotencyKeys)
      .set({ state: "completed", responseStatus: outcome.status, responseBody: outcome.body })
      .where(where);
  } else {
    await db.delete(idempotencyKeys).where(where);
  }
  return { ...outcome, replayed: false };
""",
        "new": """  const [existing] = await db.select().from(idempotencyKeys).where(where);
  if (existing) {
    if (existing.requestHash !== requestHash) {
      throw new ConflictError("IDEMPOTENCY_KEY_REUSED", "This idempotency key was already used for a different request");
    }
    if (existing.state !== "completed") {
      throw new ConflictError("IDEMPOTENCY_IN_PROGRESS", "A request with this idempotency key is still being processed");
    }
    return { status: existing.responseStatus!, body: existing.responseBody, replayed: true };
  }

  const outcome = await run();

  if (outcome.status >= 200 && outcome.status < 300) {
    const stored = { requestHash, state: "completed", responseStatus: outcome.status, responseBody: outcome.body };
    await db
      .insert(idempotencyKeys)
      .values({ operation, key, ...stored })
      .onConflictDoUpdate({ target: [idempotencyKeys.operation, idempotencyKeys.key], set: stored });
  }
  return { ...outcome, replayed: false };
""",
    },
    {
        "id": "C13", "level": 3, "file": "src/lib/api/idempotency.ts", "after": "C17",
        "old": "  if (outcome.status >= 200 && outcome.status < 300) {\n    const stored",
        "new": "  if (outcome.status < 500) {\n    const stored",
        "alone_old": "  if (outcome.status >= 200 && outcome.status < 300) {\n    await db\n      .update(idempotencyKeys)",
        "alone_new": "  if (outcome.status < 500) {\n    await db\n      .update(idempotencyKeys)",
    },
]


def groups():
    """Bug id -> list of edits (a bug can need several edits, e.g. an import)."""
    result = {}
    for bug in BUGS:
        result.setdefault(bug.get("part_of", bug["id"]), []).append(bug)
    return result
