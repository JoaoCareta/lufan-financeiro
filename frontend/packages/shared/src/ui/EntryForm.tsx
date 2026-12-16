import React, { useState } from "react";
import { refusalDetail } from "../api/http";
import { useIdempotentCommand } from "../commands/useIdempotentCommand";
import { useCommandKey } from "../session/CompanySession";
import { useAreaReport } from "./EntryArea";
import { EntryInput } from "./EntryInput";
import {
  boundsRefusal,
  convertEntry,
  decimalRefusal,
  sentence,
  textRefusal,
  type EntryField,
  type EntryRefusal,
  type EntryValues,
  type Raw,
} from "./entryValues";
import { formText } from "./forms";
import { StatusLine } from "./StatusLine";

export type { EntryField, EntryValues } from "./entryValues";

type Intent = { id: string; values: Raw };

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null && !Array.isArray(value);

/** Só volta a ser enviado o que tem o formato deste formulário: a chave e um texto para cada campo. */
function parser(fields: EntryField[]) {
  return (raw: unknown): Intent | null => {
    if (!isRecord(raw) || typeof raw.id !== "string" || !/^[a-f0-9-]{36}$/i.test(raw.id)) return null;
    const { id, values } = raw;
    if (!isRecord(values) || !fields.every((f) => typeof values[f.name] === "string")) return null;
    return { id, values: Object.fromEntries(fields.map((f) => [f.name, String(values[f.name])])) };
  };
}

const attr = (control: Element, name: string) => control.getAttribute(name) ?? undefined;

/** O primeiro campo que o navegador barra; lê `validity`, porque `:invalid` e `checkValidity` disparam outro `invalid`. */
const firstInvalid = (form: HTMLFormElement) =>
  Array.from(form.elements).find(
    (el): el is HTMLInputElement | HTMLSelectElement =>
      (el instanceof HTMLInputElement || el instanceof HTMLSelectElement) && !el.validity.valid,
  );

function read(form: HTMLFormElement, fields: EntryField[]): Raw {
  const data = new FormData(form);
  return Object.fromEntries(fields.map((f) => [f.name, formText(data, f.name)]));
}

type Props = {
  /** Nome do comando na empresa, único entre as telas. A chave inclui a pessoa e a empresa. */
  command: string;
  label: string;
  fields: EntryField[];
  submit: (id: string, values: EntryValues) => Promise<unknown>;
  done: () => void;
};

const REFUSED = "Operação recusada. ";
const REFUSED_HINT = "Confira os dados e a permissão.";

/** Mantém os campos enviados e a identidade do comando entre recargas até o servidor confirmar. */
export function EntryForm({ command, label, fields, submit, done }: Readonly<Props>) {
  const { pending, busy, ...sender } = useIdempotentCommand<Intent>(useCommandKey(command), parser(fields));
  const [message, setMessage] = useState({ text: "", refusal: false });
  /** O campo recusado antes de enviar, marcado até a próxima mudança. */
  const [invalid, setInvalid] = useState("");
  const report = useAreaReport();
  /** A mensagem também vai para a área em volta, que a mantém quando a última ação tira o formulário da tela. */
  const announce = (text: string, refusal = false) => {
    setMessage({ text, refusal });
    report(text);
  };
  const refuse = ({ name, text }: EntryRefusal) => {
    setInvalid(name);
    announce(text, true);
  };
  /**
   * O navegador barra o envio (campo vazio, `min`, `max`, formato) antes do `onSubmit`, só com a bolha do primeiro campo
   * inválido. Quando a tela sabe a recusa desse campo, ela sai no lugar da bolha, com o porquê, o campo marcado e o foco.
   */
  const explain = (e: React.FormEvent<HTMLInputElement | HTMLSelectElement>) => {
    const { form } = e.currentTarget;
    const lead = form && firstInvalid(form);
    const field = fields.find((f) => f.name === lead?.name);
    if (!form || !lead || !field) return;
    const refusal =
      boundsRefusal(field, lead.validity, attr(lead, "min"), attr(lead, "max")) ??
      decimalRefusal([field], read(form, fields));
    if (!refusal) return;
    e.preventDefault();
    refuse(refusal);
    lead.focus();
  };
  async function send(form: HTMLFormElement) {
    const intent = pending ?? { id: crypto.randomUUID(), values: read(form, fields) };
    const refusal = decimalRefusal(fields, intent.values) ?? textRefusal(fields, intent.values);
    if (refusal) return refuse(refusal);
    // Só a mensagem da última ação: a recusa anterior some enquanto a nova tentativa grava.
    announce("");
    const outcome = await sender.submit(intent, ({ id, values }) => submit(id, convertEntry(fields, values)));
    if (outcome.status === "confirmed") {
      form.reset();
      done();
      announce("Registro confirmado.");
    } else if (outcome.status === "refused") {
      announce(REFUSED + sentence(refusalDetail(outcome.error, REFUSED_HINT)), true);
      done();
    } else if (outcome.status === "unconfirmed") {
      announce("Resultado pendente. Reenvie para consultar a mesma operação.");
    }
  }
  return (
    <form
      // Só formulários com campos viram cartão; um comando de botão único fica solto na seção.
      className={fields.length > 0 ? "entry-form" : undefined}
      onChange={() => {
        setInvalid("");
        // Mudar um campo começa outra ação, e a recusa anterior não fica ao lado dele.
        announce("");
      }}
      onSubmit={(e) => {
        e.preventDefault();
        void send(e.currentTarget);
      }}
    >
      {fields.length > 0 && (
        <fieldset disabled={!!pending || busy}>
          <legend>{label}</legend>
          {fields.map((f) => (
            <EntryInput
              key={f.name}
              field={f}
              stored={pending?.values[f.name]}
              invalid={invalid === f.name}
              onInvalid={explain}
            />
          ))}
        </fieldset>
      )}
      <button type="submit" disabled={busy}>
        {pending ? "Reenviar " + label.toLowerCase() : label}
      </button>
      {message.text && <StatusLine refusal={message.refusal}>{message.text}</StatusLine>}
    </form>
  );
}
