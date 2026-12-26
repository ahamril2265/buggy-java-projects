/** Fee calculation. The schedule comes from the live `fees` setting. */
import type { Currency, FeeSettings } from "./config";
import { basisPoints } from "./money";

/**
 * Fee for a transfer between DIFFERENT customers:
 * `transferBps` of the amount, rounded half up, never below the minimum and never above the
 * maximum for the currency.
 */
export function transferFee(amountMinor: number, currency: Currency, fees: FeeSettings): number {
  const raw = basisPoints(amountMinor, fees.transferBps);
  const min = fees.transferMinMinor[currency];
  const max = fees.transferMaxMinor[currency];
  return Math.min(Math.max(raw, min), max);
}

/** Flat fee charged on every withdrawal. */
export function withdrawalFee(currency: Currency, fees: FeeSettings): number {
  return fees.withdrawalMinor[currency];
}
