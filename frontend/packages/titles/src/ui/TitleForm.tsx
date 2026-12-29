import { useRef, useState } from "react";
import { useAccountOptions } from "@finance/chart";
import { usePartyOptions } from "@finance/parties";
import { ApiError, Status } from "@finance/shared/api/http";
import { installmentPreview } from "@finance/shared/domain/installments";
import { todayIn } from "@finance/shared/format/dates";
import { money } from "@finance/shared/format/money";
import { useApi, usePermission, useTimeZone } from "@finance/shared/session/CompanySession";
import { EntryForm, type Raw } from "@finance/shared/ui/EntryForm";
import { ReadError } from "@finance/shared/ui/ReadError";
import { revisionField } from "@finance/shared/ui/entryValues";
import { editTitle, issueTitle } from "../commands";
import {
  isPartlySettled,
  issuedText,
  kinds,
  missingReads,
  type TitleDetails,
  type Title,
  type TitleKind,
} from "../domain/title";
import { InstallmentPreview } from "./InstallmentPreview";
import { MissingReads } from "./MissingReads";
import { installmentsField, titleBody, titleFields } from "./titleFields";

type Props = {
  kind: TitleKind;
  /** O título que se edita; sem ele, o formulário lança um. */
  title?: Title;
  saved: (text: string, details: TitleDetails) => void;
  cancel: () => void;
  reload?: () => void;
  /** O lançamento já tinha sido gravado, e o servidor não devolve mais o que ele gravou: a pessoa confere na lista. */
  check?: () => void;
};

/** O lançamento ou a edição de um título, para quem consulta também os cadastros que ele cita. */
export function TitleForm(props: Readonly<Props>) {
  const missing = [
    ...(usePermission("parties.open") ? [] : ["Parceiros"]),
    ...(usePermission("chart.open") ? [] : ["o Plano de contas"]),
  ];
  const text = missingReads(props.title ? "editar" : "lançar", missing);
  return text ? <MissingReads text={text} cancel={props.cancel} /> : <TitleEntry {...props} />;
}

function TitleEntry({ kind, title, saved, cancel, reload, check }: Readonly<Props>) {
  const api = useApi();
  const { roles, nature, newTitle, edit, noAccounts } = kinds[kind];
  const [search, setSearch] = useState("");
  const parties = usePartyOptions(roles, search);
  const accounts = useAccountOptions(nature);
  const today = todayIn(useTimeZone());
  const top = useRef<HTMLDivElement>(null);
  /** O botão que lê de novo sai da tela com o foco: ele espera aqui. */
  const retry = (read: () => void) => () => {
    read();
    top.current?.focus();
  };
  const fields = titleFields({ kind, title, today, parties, accounts: accounts.options, search, setSearch });
  return (
    <div className="stack" tabIndex={-1} ref={top}>
      {/* A busca recusada diz o motivo junto dela: tentar de novo não a muda. */}
      {parties.failed && parties.refusal === null && (
        <ReadError message="Lista de parceiros indisponível." retry={retry(parties.reload)} />
      )}
      {accounts.failed && <ReadError message="Plano de contas indisponível." retry={retry(accounts.reload)} />}
      {accounts.options?.length === 0 && <p>{noAccounts}</p>}
      {title && isPartlySettled(title) && (
        <p>
          O valor, <data value={title.amount}>{money(title.amount)}</data>, não muda enquanto houver liquidação. Para
          mudá-lo, estorne antes as liquidações.
        </p>
      )}
      {title ? (
        <EntryForm
          command={"edit-title/" + title.id}
          title={edit}
          label="Salvar alterações"
          fields={[...fields, revisionField(title)]}
          submit={(_requestId, { revision, ...values }) =>
            editTitle(api, kind, title.id, { ...titleBody(values), revision })
          }
          confirmed={(edited) => saved("Alterações salvas.", edited)}
          cancel={cancel}
          reload={reload}
        />
      ) : (
        <EntryForm
          command={"issue-title/" + kind}
          title={newTitle}
          label="Lançar"
          fields={[...fields, installmentsField]}
          submit={(requestId, { installments, ...values }) =>
            issueTitle(api, kind, { ...titleBody(values), installments, requestId }).catch(nullWhenIssued)
          }
          preview={preview}
          confirmed={(issued) => (issued ? saved(issuedText(issued.title), issued) : check?.())}
          cancel={cancel}
        />
      )}
    </div>
  );
}

/** No lançamento, o conflito só vem de um pedido já gravado: não é uma recusa, que diria que nada foi feito. */
function nullWhenIssued(error: unknown) {
  if (error instanceof ApiError && error.status === Status.CONFLICT) return null;
  throw error;
}

const preview = ({ amount, installments, dueDate }: Raw) => (
  <InstallmentPreview parts={installmentPreview(amount, Number(installments), dueDate)} />
);
