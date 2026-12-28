import { minorUnits } from "../format/money";
import { parseDecimal } from "./decimal";

/** Os limites do servidor, que é quem decide: fora deles o lançamento seria recusado. */
const MAX_PARTS = 60;
/** O `Caps.DOCUMENT`, em centavos: R$ 100 bilhões. */
const MAX_TOTAL = 10_000_000_000_000n;
const FIRST_DUE = "2000-01-01";
const LAST_DUE = "2100-12-31";

const CIVIL = /^\d{4}-\d{2}-\d{2}$/;
const CENT_DIGITS = 2;

const civil = (year: number, month: number, day: number) =>
  new Date(Date.UTC(year, month, day)).toISOString().slice(0, FIRST_DUE.length);

/** O vencimento [index] meses depois do primeiro. No mês mais curto, é o último dia dele. */
function monthly(first: string, index: number): string {
  const [year, month, day] = first.split("-").map(Number);
  // O dia zero do mês seguinte é o último deste.
  const lastDay = new Date(Date.UTC(year, month + index, 0)).getUTCDate();
  return civil(year, month - 1 + index, Math.min(day, lastDay));
}

/** Os centavos como texto do contrato: `3334` → `33.34`. */
const decimalText = (cents: bigint) => cents / 100n + "." + String(cents % 100n).padStart(CENT_DIGITS, "0");

/**
 * As parcelas mensais que o servidor vai gerar para [total], como se digita no campo de valor: partes iguais, com a diferença
 * dos centavos na última. O valor de cada uma sai como texto do contrato. `null`: ainda não dá para calcular.
 */
export function installmentPreview(
  total: string,
  parts: number,
  first: string,
): { dueDate: string; amount: string }[] | null {
  const decimal = parseDecimal(total);
  if (decimal === null || !Number.isInteger(parts) || parts < 1 || parts > MAX_PARTS) return null;
  // A data que não existe, como 31/02, não volta igual da conta.
  if (!CIVIL.test(first) || first < FIRST_DUE || monthly(first, 0) !== first) return null;
  const cents = minorUnits(decimal);
  const part = cents / BigInt(parts);
  const last = parts - 1;
  if (part === 0n || cents > MAX_TOTAL || monthly(first, last) > LAST_DUE) return null;
  return Array.from({ length: parts }, (_, index) => ({
    dueDate: monthly(first, index),
    amount: decimalText(index === last ? part + (cents % BigInt(parts)) : part),
  }));
}
