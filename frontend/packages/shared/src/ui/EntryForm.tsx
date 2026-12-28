import React, { useEffect, useRef, useState } from "react";
import { refusalDetail, Status, type ApiError } from "../api/http";
import { useIdempotentCommand } from "../commands/useIdempotentCommand";
import { useCommandKey, useCompanySession } from "../session/CompanySession";
import { ConfirmDialog } from "./ConfirmDialog";
import { EntryFields, type InvalidHandler } from "./EntryInput";
import {
  boundsRefusal,
  convertEntry,
  decimalRefusal,
  sentence,
  textRefusal,
  type EntryField,
  type EntryValues,
  type Raw,
} from "./entryValues";
import { firstInvalid } from "./forms";
import { StatusLine } from "./StatusLine";

export type { EntryField, EntryValues } from "./entryValues";

type Intent = { id: string; values: Raw };

const isRecord = (value: unknown): value is Record<string, unknown> =>
  typeof value === "object" && value !== null && !Array.isArray(value);

/** Só volta a ser enviado o que tem o formato deste formulário: a chave e um texto para cada campo. */
function parser(fields: readonly EntryField[]) {
  return (raw: unknown): Intent | null => {
    if (!isRecord(raw) || typeof raw.id !== "string" || !/^[a-f0-9-]{36}$/i.test(raw.id)) return null;
    const { id, values } = raw;
    if (!isRecord(values) || !fields.every((f) => typeof values[f.name] === "string")) return null;
    return { id, values: Object.fromEntries(fields.map((f) => [f.name, String(values[f.name])])) };
  };
}

const attr = (control: Element, name: string) => control.getAttribute(name) ?? undefined;

/** O texto de cada campo; o de várias escolhas junta as marcadas por vírgula. */
function read(form: HTMLFormElement, fields: readonly EntryField[]): Raw {
  const data = new FormData(form);
  return Object.fromEntries(fields.map((f) => [f.name, data.getAll(f.name).join()]));
}

type Props<R, F extends readonly EntryField[]> = {
  /** Nome do comando na empresa, único entre as telas. A chave inclui a pessoa e a empresa. */
  command: string;
  /** O nome do formulário; sem ele, vale o do botão. */
  title?: string;
  /** O botão que envia. */
  label: string;
  fields: F;
  /** Envia com a chave do pedido, a mesma até o servidor confirmar. */
  submit: (id: string, values: EntryValues<F>) => Promise<R>;
  /** O que o servidor confirmou. Quem já saiu do formulário não é trazido de volta: nada é chamado. */
  confirmed: (result: R) => void;
  /** A pergunta antes de enviar, com o efeito do comando. */
  ask?: { title: string; text: string };
  /** Lê de novo o cadastro que outra pessoa mudou. */
  reload?: () => void;
  /** Desiste do formulário. Espera o envio terminar, porque não o desfaz. */
  cancel?: () => void;
};

/** A mensagem da última ação: a de um campo ([name]) sai junto dele, e a de um cadastro mudado ([stale]) oferece recarregar. */
type Message = { text: string; refusal?: boolean; name?: string; stale?: boolean };

/** Sem [saved], o navegador não guardou o envio, e só a página aberta o tem. */
const pendingText = (saved: boolean) =>
  saved
    ? "Resultado pendente. Reenvie para consultar a mesma operação."
    : "Resultado pendente. Reenvie antes de sair ou recarregar a página: o navegador não guardou este envio.";
const REFUSED = "Operação recusada. ";
const REFUSED_HINT = "Confira os dados e a permissão.";
const refusalText = (error: ApiError) => sentence(refusalDetail(error, REFUSED_HINT));

/** A recusa do servidor, no campo de que ela fala ou no formulário. */
function refusalMessage(fields: readonly EntryField[], error: ApiError): Message {
  const text = refusalText(error);
  const name = fields.find((f) => f.cited?.test(text))?.name;
  if (name) return { name, text };
  return { text: REFUSED + text, refusal: true, stale: error.status === Status.CONFLICT };
}

/** A mensagem do formulário inteiro; a de um campo já saiu junto dele. */
function EntryMessage({ message, reload }: Readonly<{ message: Message; reload?: () => void }>) {
  if (message.name) return null;
  return (
    <>
      {message.text && <StatusLine refusal={message.refusal}>{message.text}</StatusLine>}
      {message.stale && reload && (
        <button type="button" onClick={reload}>
          Recarregar cadastro
        </button>
      )}
    </>
  );
}

type ActionsProps = { label: string; primary: boolean; busy: boolean; cancel?: () => void };

function EntryActions({ label, primary, busy, cancel }: Readonly<ActionsProps>) {
  return (
    <div className="row">
      <button type="submit" className={primary ? "primary" : undefined} disabled={busy}>
        {label}
      </button>
      {cancel && (
        <button type="button" disabled={busy} onClick={cancel}>
          Cancelar
        </button>
      )}
    </div>
  );
}

/** Mantém os campos enviados e a identidade do comando entre recargas até o servidor confirmar. */
export function EntryForm<R, const F extends readonly EntryField[]>({
  command,
  title,
  label,
  fields,
  submit,
  confirmed,
  ask,
  reload,
  cancel,
}: Readonly<Props<R, F>>) {
  const { notify } = useCompanySession();
  const { pending, saved, busy, ...sender } = useIdempotentCommand<Intent>(useCommandKey(command), parser(fields));
  /** Com o que o formulário começa, o envio pendente ou nada. A chave só muda depois de o servidor confirmar. */
  const [start, setStart] = useState<{ id: string; values?: Raw }>(() => pending ?? { id: crypto.randomUUID() });
  const [message, setMessage] = useState<Message>({ text: pending ? pendingText(saved) : "" });
  const [asking, setAsking] = useState<"send" | "reload" | null>(null);
  const formRef = useRef<HTMLFormElement>(null);
  const hasVisibleFields = fields.some((f) => !f.hidden);
  // O campo recusado recebe o foco depois de liberado: durante o envio, todos ficam travados.
  useEffect(() => {
    if (message.name) formRef.current?.querySelector<HTMLElement>(`[name="${message.name}"]`)?.focus();
  }, [message]);
  /**
   * O navegador barra o envio (campo vazio, `min`, `max`, formato) antes do `onSubmit`, só com a bolha do primeiro campo
   * inválido. Quando a tela sabe a recusa desse campo, ela sai no lugar da bolha, com o porquê, o campo marcado e o foco.
   */
  const explain: InvalidHandler = (e) => {
    const { form } = e.currentTarget;
    const lead = form && firstInvalid(form);
    const field = fields.find((f) => f.name === lead?.name);
    if (!form || !lead || !field) return;
    const refusal =
      boundsRefusal(field, lead.validity, attr(lead, "min"), attr(lead, "max")) ??
      decimalRefusal([field], read(form, fields));
    if (!refusal) return;
    e.preventDefault();
    setMessage(refusal);
  };
  async function send() {
    const form = formRef.current;
    if (!form) return;
    const intent = pending ?? { id: start.id, values: read(form, fields) };
    const refusal = decimalRefusal(fields, intent.values) ?? textRefusal(fields, intent.values);
    if (refusal) return setMessage(refusal);
    // Só a mensagem da última ação: a recusa anterior some enquanto a nova tentativa grava.
    setMessage({ text: "" });
    const outcome = await sender.submit(intent, ({ id, values }) => submit(id, convertEntry(fields, values)));
    // A resposta de quem já saiu: a tela é outra, e não se navega por cima dela. Só a recusa avisa, porque nada foi gravado.
    if (!formRef.current) {
      if (outcome.status === "refused") notify(`${title ?? label}: operação recusada. ${refusalText(outcome.error)}`);
      return;
    }
    if (outcome.status === "confirmed") {
      form.reset();
      setStart({ id: crypto.randomUUID() });
      confirmed(outcome.result);
      setMessage({ text: "Registro confirmado." });
    } else if (outcome.status === "refused") {
      setMessage(refusalMessage(fields, outcome.error));
    } else if (outcome.status === "unconfirmed") {
      setMessage({ text: pendingText(outcome.saved) });
    }
  }
  return (
    <>
      <form
        ref={formRef}
        // Só formulários com campos viram cartão; um comando de botão único fica solto na seção.
        className={hasVisibleFields ? "entry-form" : undefined}
        // Mudar um campo começa outra ação, e a recusa anterior não fica ao lado dele.
        onChange={() => setMessage({ text: "" })}
        onSubmit={(e) => {
          e.preventDefault();
          if (ask && !pending) setAsking("send");
          else void send();
        }}
      >
        <EntryFields
          title={title ?? label}
          fields={fields}
          start={start}
          disabled={!!pending || busy}
          refusal={message}
          onInvalid={explain}
        />
        <EntryActions label={pending ? "Reenviar" : label} primary={hasVisibleFields} busy={busy} cancel={cancel} />
        <EntryMessage
          message={message}
          reload={reload && (() => (hasVisibleFields ? setAsking("reload") : reload()))}
        />
      </form>
      {asking === "send" && ask && (
        <ConfirmDialog
          title={ask.title}
          confirm={label}
          cancel="Cancelar"
          onConfirm={() => void send()}
          close={() => setAsking(null)}
        >
          {ask.text}
        </ConfirmDialog>
      )}
      {asking === "reload" && reload && (
        <ConfirmDialog
          title="Recarregar o cadastro?"
          confirm="Recarregar e descartar"
          cancel="Continuar editando"
          onConfirm={reload}
          close={() => setAsking(null)}
        >
          O que você digitou será trocado pelo que está gravado agora.
        </ConfirmDialog>
      )}
    </>
  );
}
