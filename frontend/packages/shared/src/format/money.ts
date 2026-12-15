import { TYPED_DIGITS } from "../domain/decimal";

/** Casas dos centavos. */
const CENT_DIGITS = 2;

/** Valores em reais chegam como texto decimal. Preserva cada centavo, inclusive além do inteiro seguro. */
export function minorUnits(value: string): bigint {
  const [whole, fraction = ""] = value.replace(/^-/, "").split(".");
  const units = BigInt(whole) * 100n + BigInt(fraction.padEnd(CENT_DIGITS, "0").slice(0, CENT_DIGITS));
  return value.startsWith("-") ? -units : units;
}

/** O símbolo do real, com espaço que não quebra: o "R$" não fica no fim de uma linha e o valor no começo da outra. */
const CURRENCY = "R$ ";

/** Centavos como a tela os mostra: `R$ 1.234,50`; o negativo leva o sinal antes do símbolo, `-R$ 24,62`. */
export function currency(cents: bigint): string {
  const absolute = cents < 0n ? -cents : cents;
  const whole = (absolute / 100n).toLocaleString("pt-BR");
  return (cents < 0n ? "-" : "") + CURRENCY + whole + "," + String(absolute % 100n).padStart(CENT_DIGITS, "0");
}

/** `R$ 1.234,50`, com o negativo como em [currency]. */
export const money = (value: string) => currency(minorUnits(value));

/** Texto de um campo em reais: ponto vira vírgula, só dígitos e uma vírgula, no máximo duas casas. */
export function moneyText(raw: string): string {
  const [whole, ...rest] = raw
    .replaceAll(".", ",")
    .replace(/[^\d,]/g, "")
    .split(",");
  return rest.length ? whole + "," + rest.join("").slice(0, TYPED_DIGITS) : whole;
}
