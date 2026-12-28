import React, { Fragment, useId } from "react";
import { todayIn } from "../format/dates";
import { amountText } from "../format/money";
import { useTimeZone } from "../session/CompanySession";
import { AmountInput } from "./AmountInput";
import type { EntryField, EntryRefusal, Raw } from "./entryValues";

const FIRST_DAY = "2000-01-01";
/** O mês do contrato, para o navegador que não tem o campo de mês e o mostra como texto. */
const MONTH_PATTERN = "[0-9]{4}-[0-9]{2}";

type InputProps = {
  field: EntryField;
  /** O valor do envio pendente. */
  stored?: string;
  /** Por que o campo foi recusado, dito junto dele. */
  refusal?: string;
  /** O navegador recusou o campo (vazio, `min`, `max` ou formato) antes do envio. */
  onInvalid: InvalidHandler;
};

export type InvalidHandler = React.FormEventHandler<HTMLInputElement | HTMLSelectElement>;

/** Um envio pendente com valor que saiu das opções continua visível e reenviável. */
function EntrySelect({
  options,
  value,
  ...select
}: Readonly<
  Omit<React.ComponentProps<"select">, "value" | "defaultValue"> & {
    options: NonNullable<EntryField["options"]>;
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

type ControlProps = {
  field: EntryField;
  value: string;
  /** O que todo controle leva. */
  common: {
    name: string;
    required: boolean;
    "aria-invalid": boolean;
    "aria-describedby"?: string;
    onInvalid: InputProps["onInvalid"];
  };
};

function Control({ field, value, common }: Readonly<ControlProps>) {
  const bounds = useBounds(field);
  if (field.options) return <EntrySelect {...common} aria-label={field.label} options={field.options} value={value} />;
  if (field.kind === "money") return <AmountInput {...common} defaultValue={value} />;
  // O inteiro usa o teclado numérico; os demais seguem o tipo do campo.
  const type = field.kind === "integer" ? "number" : (field.kind ?? "text");
  const step = type === "number" ? "1" : undefined;
  const pattern = type === "month" ? MONTH_PATTERN : undefined;
  return (
    <input
      {...common}
      {...bounds}
      type={type}
      step={step}
      pattern={pattern}
      inputMode={field.inputMode}
      defaultValue={value}
    />
  );
}

/** As opções de um campo `several`. Nenhuma marcada não é barrada aqui: quem diz se pode é o servidor. */
function Checks({ field, value, common }: Readonly<ControlProps>) {
  const { name, "aria-invalid": invalid, "aria-describedby": describedBy } = common;
  const marked = value.split(",");
  return (
    <fieldset className="checks">
      <legend>{field.label}</legend>
      {field.options?.map((o) => (
        <label key={o.value}>
          <input
            type="checkbox"
            name={name}
            value={o.value}
            defaultChecked={marked.includes(o.value)}
            aria-invalid={invalid}
            aria-describedby={describedBy}
          />
          {o.label}
        </label>
      ))}
    </fieldset>
  );
}

/** Um campo com o nome dele e, recusado, o motivo logo abaixo. */
function EntryInput({ field, stored, refusal, onInvalid }: Readonly<InputProps>) {
  const refusalId = useId();
  const initial = field.defaultValue ?? "";
  const value = stored ?? (field.kind === "money" ? amountText(initial) : initial);
  const common = {
    name: field.name,
    required: !field.optional,
    "aria-invalid": refusal !== undefined,
    "aria-describedby": refusal === undefined ? undefined : refusalId,
    onInvalid,
  };
  return (
    <div>
      {field.several ? (
        <Checks field={field} value={value} common={common} />
      ) : (
        <label>
          <span>
            {field.label}
            {field.optional && <small> (opcional)</small>}
          </span>
          <Control field={field} value={value} common={common} />
        </label>
      )}
      {refusal !== undefined && (
        <p id={refusalId} className="field-refusal">
          {refusal}
        </p>
      )}
    </div>
  );
}

type FieldsProps = {
  title: string;
  fields: readonly EntryField[];
  /** O envio pendente, com que os campos começam. */
  start: { id: string; values?: Raw };
  disabled: boolean;
  refusal: Partial<EntryRefusal>;
  onInvalid: InvalidHandler;
};

/** Os campos de um formulário. Com outro [start], começam de novo. */
export function EntryFields({ title, fields, start, disabled, refusal, onInvalid }: Readonly<FieldsProps>) {
  const shown = fields.filter((f) => !f.hidden);
  const initial = (f: EntryField) => start.values?.[f.name];
  return (
    <Fragment key={start.id}>
      {fields
        .filter((f) => f.hidden)
        .map((f) => (
          <input key={f.name} type="hidden" name={f.name} defaultValue={initial(f) ?? f.defaultValue} />
        ))}
      {shown.length > 0 && (
        <fieldset disabled={disabled}>
          <legend>{title}</legend>
          {shown.map((f) => (
            <EntryInput
              key={f.name}
              field={f}
              stored={initial(f)}
              refusal={refusal.name === f.name ? refusal.text : undefined}
              onInvalid={onInvalid}
            />
          ))}
        </fieldset>
      )}
    </Fragment>
  );
}
