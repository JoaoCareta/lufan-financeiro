import { decimalText, minorUnits } from "../format/money";
import { parseDecimal } from "./decimal";

/** O que se digita ao liquidar um título. */
type Typed = Record<"principal" | "interest" | "fine" | "discount", string>;

/** O campo em branco vale zero. */
function cents(typed: string): bigint | null {
  const decimal = parseDecimal(typed || "0");
  return decimal === null ? null : minorUnits(decimal);
}

/**
 * O que a liquidação passa pelo caixa: o principal com os juros e a multa, menos o desconto, como texto do contrato. `null`:
 * ainda não dá para calcular, ou o servidor recusaria.
 */
export function settlementCash({ principal, interest, fine, discount }: Typed): string | null {
  const [base, late, penalty, off] = [principal, interest, fine, discount].map(cents);
  if (base === null || late === null || penalty === null || off === null || base === 0n) return null;
  const cash = base + late + penalty - off;
  return cash > 0n ? decimalText(cash) : null;
}
