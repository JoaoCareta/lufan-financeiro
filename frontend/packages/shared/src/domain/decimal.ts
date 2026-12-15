/** Casas de todo decimal digitado, o `Limits.TYPED_SCALE` do servidor. */
export const TYPED_DIGITS = 2;

/** A recusa do decimal com mais de duas casas, com o texto do servidor e o ponto final que ele acrescenta. */
export const TYPED_DECIMALS_REFUSAL = "Informe no máximo 2 casas decimais.";

/** O formato que o servidor aceita no que se digita: até 12 dígitos inteiros e 2 casas. */
const DECIMAL = /^\d{1,12}(?:\.\d{1,2})?$/;

/** Número bem formado, com qualquer número de casas e sinal opcional. */
const NUMBER = /^-?\d{1,12}\.\d+$/;

const canonical = (input: string) => input.trim().replace(",", ".");

/** Aceita vírgula ou ponto e devolve o texto canônico, ou `null` quando o formato é inválido. */
export function parseDecimal(input: string): string | null {
  const text = canonical(input);
  return DECIMAL.test(text) ? text : null;
}

/** O número digitado está bem formado, mas tem mais de duas casas. */
export function hasExtraPlaces(input: string): boolean {
  const text = canonical(input);
  return NUMBER.test(text) && text.split(".")[1].length > TYPED_DIGITS;
}
