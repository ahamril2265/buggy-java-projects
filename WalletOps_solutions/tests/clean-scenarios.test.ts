/**
 * REFERENCE ONLY: on correct code, every scenario passes for many seeds and the monitors are quiet.
 */
import { beforeAll, describe, expect, it } from "vitest";
import { runMonitors } from "@/lib/monitors/monitors";
import { runScenario, SCENARIOS } from "@/lib/generator/scenarios";
import { ensureWorld } from "@/lib/generator/world";
import { runTick } from "@/lib/generator/tick";
import { updateGeneratorConfig } from "@/lib/generator/state";
import { getDb } from "@/lib/db/client";
import { tickets } from "@/lib/db/schema";
import { resetDb } from "./helpers";

describe("scenarios on correct code", () => {
  beforeAll(async () => {
    await resetDb();
    await ensureWorld();
  });

  for (const scenario of SCENARIOS) {
    it(`${scenario.name} passes for 6 seeds`, async () => {
      for (let seed = 1; seed <= 6; seed++) {
        const result = await runScenario(scenario.name, seed * 7_919 + 13, "test");
        expect({ seed, outcome: result.outcome, note: result.note, findings: result.findings.map((f) => f.evidence.facts) }).toEqual({
          seed,
          outcome: "passed",
          note: undefined,
          findings: [],
        });
      }
    });
  }

  it("monitors are quiet afterwards", async () => {
    const findings = await runMonitors();
    expect(findings.map((f) => f.fingerprint)).toEqual([]);
  });

  it("a clean tick on all levels raises no tickets", async () => {
    await updateGeneratorConfig({ levels: [3, 4], intensity: "normal" });
    const result = await runTick("test");
    expect(result.ran).toBe(true);
    if (!result.ran) return;
    expect(result.summary.traffic.serverErrors).toBe(0);
    expect(result.summary.scenarios.map((s) => s.outcome)).toEqual(["passed", "passed"]);
    expect(await getDb().select().from(tickets)).toEqual([]);
  });
});
