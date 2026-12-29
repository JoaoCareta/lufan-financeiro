import { hasExtraPlaces, parseDecimal, TYPED_DECIMALS_REFUSAL } from "../domain/decimal";
import { formatDate, formatMonth } from "../format/dates";
import { amountText } from "../format/money";

/**
 * Campo de formulário com a conversão central: `integer` vira número, `money` vira o decimal canônico (o contrato usa texto
 * para valores) e os demais seguem como texto; o de `month` é `aaaa-MM`.
 */
export type EntryField = {
  name: string;
  label: string;
  kind?: "text" | "integer" | "money" | "date" | "month";
  min?: string;
  max?: string;
  options?: readonly { value: string; label: string }[];
  /** Com `options`: caixas de marcar, no lugar da lista. O valor é um texto só, separado por vírgula, e o servidor recebe a lista. */
  several?: boolean;
  /** Com `options`: uma busca acima da lista, que muda as opções no servidor. */
  search?: { label: string; value: string; change: (text: string) => void; hint?: string };
  maxLength?: number;
  defaultValue?: string;
  /** Campo que pode ficar vazio, e diz isso no nome, ou quando se preenche: vazio segue como texto vazio. */
  optional?: boolean | string;
  /** Vai com o envio sem aparecer: a revisão lida, que não pode mudar debaixo do que foi digitado. */
  hidden?: boolean;
  /** O teclado do celular. */
  inputMode?: "email" | "tel";
  /** Reconhece a recusa do servidor que fala deste campo, para ela aparecer junto dele. */
  cited?: RegExp;
};
/** A lista tipada só como `EntryField[]` não sabe os nomes nem os tipos: o valor pode ser qualquer um deles. */
type ValueOf<F extends EntryField> = string extends F["name"]
  ? string | number | string[]
  : F extends { several: true; options: readonly { value: infer V }[] }
    ? V[]
    : F extends { kind: "integer" }
      ? F extends { optional: true }
        ? number | ""
        : number
      : string;
/** O que o envio recebe, pelo nome de cada campo. */
export type EntryValues<F extends readonly EntryField[]> = { [K in F[number] as K["name"]]: ValueOf<K> };
/** O campo recusado, para marcá-lo, e o motivo. */
export type EntryRefusal = { name: string; text: string };
export type Raw = Record<string, string>;
/** O envio: a chave do pedido e o texto de cada campo. */
export type Intent = { id: string; values: Raw };

/** A revisão que a pessoa leu. Vai escondida, para o envio pendente não a trocar pela de outra leitura. */
export const revisionField = ({ revision }: { revision: number }) =>
  ({
    name: "revision",
    label: "Revisão",
    kind: "integer",
    hidden: true,
    defaultValue: String(revision),
  }) as const satisfies EntryField;

/** O campo opcional deixado em branco vai nulo. */
export const orNull = (text: string) => text.trim() || null;

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null && !Array.isArray(value);

/** Só volta a ser enviado o que tem o formato deste formulário: a chave e um texto para cada campo. */
export function intentParser(fields: readonly EntryField[]) {
  return (raw: unknown): Intent | null => {
    if (!isRecord(raw) || typeof raw.id !== "string" || !/^[a-f0-9-]{36}$/i.test(raw.id)) return null;
    const { id, values } = raw;
    if (!isRecord(values) || !fields.every((f) => typeof values[f.name] === "string")) return null;
    return { id, values: Object.fromEntries(fields.map((f) => [f.name, String(values[f.name])])) };
  };
}

/** O texto de cada campo; o de várias escolhas junta as marcadas por vírgula. */
export function readEntry(form: HTMLFormElement, fields: readonly EntryField[]): Raw {
  const data = new FormData(form);
  return Object.fromEntries(fields.map((f) => [f.name, data.getAll(f.name).join()]));
}

/** Com o que o campo começa: o texto do envio pendente ([stored]) ou o valor gravado, como se escreve nele. */
export function startText({ name, kind, defaultValue = "" }: EntryField, stored?: Raw): string {
  return stored?.[name] ?? (kind === "money" ? amountText(defaultValue) : defaultValue);
}

/** O mesmo que [readEntry], antes de qualquer mudança. */
export const startEntry = (fields: readonly EntryField[], stored?: Raw): Raw =>
  Object.fromEntries(fields.map((f) => [f.name, startText(f, stored)]));

const refusal = (field: EntryField, text: string): EntryRefusal => ({
  name: field.name,
  text: field.label + ": " + text,
});

/** O primeiro valor em reais recusado, e o motivo: casas a mais, fora do formato ou abaixo do mínimo. */
export function decimalRefusal(fields: readonly EntryField[], raw: Raw): EntryRefusal | null {
  for (const field of fields.filter((f) => f.kind === "money")) {
    const text = raw[field.name];
    if (field.optional && text === "") continue;
    const decimal = parseDecimal(text);
    if (decimal === null)
      return hasExtraPlaces(text)
        ? { name: field.name, text: TYPED_DECIMALS_REFUSAL }
        : refusal(field, "informe um valor como 1.234,56, com até 12 dígitos inteiros e duas casas decimais.");
    if (field.min !== undefined && Number(decimal) < Number(field.min))
      return refusal(field, "informe um valor a partir de " + amountText(field.min) + ".");
  }
  return null;
}

/** O campo de texto livre: nem dinheiro, data ou inteiro, nem escolha entre opções. */
const isText = (field: EntryField) => (field.kind ?? "text") === "text" && !field.options;

/** A frase termina com ponto, mesmo que a mensagem do servidor venha sem ele. */
export const sentence = (text: string) => (/[.!?]$/.test(text) ? text : text + ".");

/**
 * O texto obrigatório só com espaços (o navegador o aceita, mas não há o que gravar) e o texto acima do limite: o campo não
 * tem o `maxlength` do navegador, que cortaria o colado em silêncio, e a recusa diz o limite.
 */
export function textRefusal(fields: readonly EntryField[], raw: Raw): EntryRefusal | null {
  for (const field of fields.filter(isText)) {
    const value = raw[field.name];
    if (!field.optional && value !== "" && value.trim() === "") return refusal(field, "informe um texto.");
    if (field.maxLength !== undefined && value.length > field.maxLength)
      return refusal(field, `até ${field.maxLength} caracteres; o texto tem ${value.length}.`);
  }
  return null;
}

/**
 * O que o navegador barra pelo `required`, `min`, `max` e, no mês, `pattern` do campo, dito pela tela: a bolha dele não
 * marca o campo nem diz a data ou o número que cabe. Sem violação, ou com outra (formato), não há recusa.
 */
export function boundsRefusal(
  field: EntryField,
  v: Pick<ValidityState, "valueMissing" | "rangeOverflow" | "rangeUnderflow" | "stepMismatch" | "patternMismatch">,
  min = "",
  max = "",
): EntryRefusal | null {
  const kind = field.kind ?? "text";
  const shown = { date: formatDate, month: formatMonth, money: String, integer: String, text: String }[kind];
  const what = { date: "uma data", month: "um mês", money: "um valor", integer: "um número", text: "um texto" }[kind];
  const reasons: [boolean, string][] = [
    [v.valueMissing, field.options ? "escolha uma opção" : "informe " + what],
    [v.rangeOverflow, "informe " + what + " até " + shown(max)],
    [v.rangeUnderflow, "informe " + what + " a partir de " + shown(min)],
    [v.stepMismatch, "informe " + what + " inteiro"],
    // Só acontece no navegador sem campo de mês, que o mostra como texto.
    [kind === "month" && v.patternMismatch, "informe o mês como 2027-01"],
  ];
  const text = reasons.find(([violated]) => violated)?.[1];
  return text ? refusal(field, text + ".") : null;
}

/** Converte os textos do formulário, já conferidos por [decimalRefusal]. */
export function convertEntry<F extends readonly EntryField[]>(fields: F, raw: Raw) {
  return Object.fromEntries(
    fields.map(({ name, kind, several }) => {
      const text = raw[name];
      if (several) return [name, text ? text.split(",") : []];
      if (text === "" || kind !== "integer") return [name, kind === "money" ? (parseDecimal(text) ?? "") : text];
      return [name, Number(text)];
    }),
  ) as EntryValues<F>;
}
