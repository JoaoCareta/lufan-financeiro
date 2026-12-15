/** Casas de todo decimal digitado, o `Limits.TYPED_SCALE` do servidor. */
const TYPED_DIGITS = 2;

/** A recusa do decimal com mais de duas casas, com o texto do servidor e o ponto final que ele acrescenta. */
export const TYPED_DECIMALS_REFUSAL = "Informe no máximo 2 casas decimais.";

/** Dígitos inteiros que o servidor aceita. */
const WHOLE_DIGITS = 12;

const SYMBOL = String.raw`\s*(?:R\$\s*)?`;
/** Em português, o ponto só separa milhares, de três em três: `1.500` é mil e quinhentos, e `1.5` não é nada. */
const WHOLE = String.raw`(?:[1-9]\d{0,2}(?:\.\d{3})+|\d+)`;
const TYPED = new RegExp(String.raw`^${SYMBOL}(${WHOLE})(?:,(\d+))?\s*$`);

/** O mesmo formato para o `pattern` do campo, já com o limite de casas. */
export const TYPED_PATTERN = SYMBOL + WHOLE + String.raw`(?:,\d{1,2})?\s*`;

/** As partes do que se digitou, ou `null` quando é malformado, ambíguo ou grande demais: ninguém adivinha o valor. */
function typed(input: string) {
  const match = TYPED.exec(input);
  const whole = match?.[1].replaceAll(".", "");
  return whole === undefined || whole.length > WHOLE_DIGITS ? null : { whole, cents: match?.[2] ?? "" };
}

/** Lê o valor digitado em português e devolve o texto do contrato, com ponto nos centavos, ou `null` quando não se lê. */
export function parseDecimal(input: string): string | null {
  const value = typed(input);
  if (!value || value.cents.length > TYPED_DIGITS) return null;
  return value.cents ? value.whole + "." + value.cents : value.whole;
}

/** O número digitado está bem formado, mas tem mais de duas casas. */
export function hasExtraPlaces(input: string): boolean {
  return (typed(input)?.cents.length ?? 0) > TYPED_DIGITS;
}
