/** Casas dos centavos. */
const CENT_DIGITS = 2;

/** Valores em reais chegam como texto decimal. Preserva cada centavo, inclusive além do inteiro seguro. */
export function minorUnits(value: string): bigint {
  const [whole, fraction = ""] = value.replace(/^-/, "").split(".");
  const units = BigInt(whole) * 100n + BigInt(fraction.padEnd(CENT_DIGITS, "0").slice(0, CENT_DIGITS));
  return value.startsWith("-") ? -units : units;
}

/** Os centavos, de zero para cima, como texto do contrato: `3334` → `33.34`. */
export const decimalText = (cents: bigint) => cents / 100n + "." + String(cents % 100n).padStart(CENT_DIGITS, "0");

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

/** `1.234,50`, para a tabela que diz a moeda uma vez só; o negativo leva o sinal, `-24,62`. */
export const figure = (value: string) => money(value).replace(CURRENCY, "");

/** Um valor menos o outro, os dois como texto do contrato: `100.00` menos `100.05` é `-0.05`. */
export function difference(value: string, less: string): string {
  const cents = minorUnits(value) - minorUnits(less);
  return cents < 0n ? "-" + decimalText(-cents) : decimalText(cents);
}

/** O valor do servidor (`1234.5`) como se escreve num campo em reais (`1234,5`). O que a pessoa digita não passa por aqui. */
export const amountText = (value: string) => value.replace(".", ",");
