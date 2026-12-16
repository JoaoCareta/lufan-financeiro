import React from "react";
import { todayIn } from "../format/dates";
import { amountText } from "../format/money";
import { useTimeZone } from "../session/CompanySession";
import { AmountInput } from "./AmountInput";
import type { EntryField } from "./entryValues";

const FIRST_DAY = "2000-01-01";

type InputProps = {
  field: EntryField;
  /** O valor do envio pendente. */
  stored?: string;
  invalid: boolean;
  /** O navegador recusou o campo (vazio, `min`, `max` ou formato) antes do envio. */
  onInvalid: React.FormEventHandler<HTMLInputElement | HTMLSelectElement>;
};

/** Um envio pendente com valor que saiu das opções continua visível e reenviável. */
function EntrySelect({
  options,
  value,
  ...select
}: Readonly<
  Omit<React.ComponentProps<"select">, "value" | "defaultValue"> & {
    options: { value: string; label: string }[];
    value: string;
  }
>) {
  const missing = value !== "" && !options.some((o) => o.value === value);
  return (
    <select {...select} defaultValue={value}>
      <option value="">Selecione</option>
      {missing && <option value={value}>{value}</option>}
      {options.map((o) => (
        <option key={o.value} value={o.value}>
          {o.label}
        </option>
      ))}
    </select>
  );
}

/** Datas de lançamento vão de 2000 até hoje no fuso da empresa, a não ser que o campo diga outra faixa. */
function useBounds(field: EntryField): { min?: string; max?: string } {
  const today = todayIn(useTimeZone());
  if (field.kind !== "date") return { min: field.min, max: field.max };
  return { min: field.min ?? FIRST_DAY, max: field.max ?? today };
}

export function EntryInput({ field, stored, invalid, onInvalid }: Readonly<InputProps>) {
  const bounds = useBounds(field);
  const value = stored ?? field.defaultValue ?? "";
  const common = { name: field.name, required: !field.optional, "aria-invalid": invalid, onInvalid };
  // O inteiro usa o teclado numérico; os demais seguem o tipo do campo.
  const type = field.kind === "integer" ? "number" : (field.kind ?? "text");
  if (field.options)
    return (
      <label>
        {field.label}
        <EntrySelect {...common} aria-label={field.label} options={field.options} value={value} />
      </label>
    );
  return (
    <label>
      {field.label}
      {field.kind === "money" ? (
        <AmountInput {...common} defaultValue={stored ?? amountText(value)} />
      ) : (
        <input {...common} {...bounds} type={type} step={type === "number" ? "1" : undefined} defaultValue={value} />
      )}
    </label>
  );
}
