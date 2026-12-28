import { useRef, useState, type ReactNode } from "react";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession, usePermission } from "@finance/shared/session/CompanySession";
import { EntryForm } from "@finance/shared/ui/EntryForm";
import { revisionField } from "@finance/shared/ui/entryValues";
import { ReadError } from "@finance/shared/ui/ReadError";
import { StatusLine } from "@finance/shared/ui/StatusLine";
import { editParty } from "../commands";
import { documentText, rolesText, situationText, type Party } from "../domain/party";
import { partyPath } from "../queries";
import { NoContacts } from "./NoContacts";
import { PartyForm } from "./PartyForm";

type Saved = (text: string, party: Party) => void;
type Props = { partyId: string; editing: boolean; saved: Saved; cancel: () => void };

/** A ficha de um parceiro: a consulta ou, com [editing], o formulário. */
export function PartyRecord({ partyId, editing, saved, cancel }: Readonly<Props>) {
  const read = useRead<Party>(useApi(), partyPath(partyId));
  const { value, refusal } = read;
  const record = useRef<HTMLDivElement>(null);
  /** O botão que lê de novo sai da tela com o foco: ele espera aqui, onde a ficha nova vai aparecer. */
  const reload = () => {
    read.reload();
    record.current?.focus();
  };
  return (
    <div className="stack" tabIndex={-1} ref={record}>
      {!editing && value !== null && (
        <p>
          <RouteLink to={{ page: "parties" }}>Voltar à lista</RouteLink>
        </p>
      )}
      {value === null && <StatusLine>Consultando o parceiro…</StatusLine>}
      {value === "error" && <ReadError message={refusal ?? "Cadastro do parceiro indisponível."} retry={reload} />}
      {value !== null &&
        value !== "error" &&
        (editing ? (
          <PartyForm party={value} saved={saved} cancel={cancel} reload={reload} />
        ) : (
          <PartyDetails read={value} saved={saved} reload={reload} />
        ))}
    </div>
  );
}

function Detail({ name, children }: Readonly<{ name: string; children: ReactNode }>) {
  return (
    <div>
      <dt>{name}</dt>
      <dd>{children ?? "Não informado"}</dd>
    </div>
  );
}

function PartyDetails({ read, saved, reload }: Readonly<{ read: Party; saved: Saved; reload: () => void }>) {
  const { navigate } = useCompanySession();
  const contacts = usePermission("parties.data.contacts");
  const writes = usePermission("parties.write");
  // A resposta do comando é o cadastro de agora: ela entra no lugar do que foi lido.
  const [{ party, confirmed }, setCurrent] = useState({ party: read, confirmed: 0 });
  return (
    <section>
      <h2>{party.name}</h2>
      <dl className="details">
        <Detail name="Papéis">{rolesText(party.roles)}</Detail>
        <Detail name="Situação">{situationText(party.active)}</Detail>
        {contacts && (
          <>
            <Detail name="CPF ou CNPJ">{party.document && documentText(party.document)}</Detail>
            <Detail name="E-mail">{party.email}</Detail>
            <Detail name="Telefone">{party.phone}</Detail>
            <Detail name="Endereço">{party.address}</Detail>
          </>
        )}
      </dl>
      {!contacts && <NoContacts />}
      {writes && (
        <div className="row">
          <button
            type="button"
            className="primary"
            onClick={() => navigate({ page: "parties", partyId: party.id, editing: true })}
          >
            Editar parceiro
          </button>
          <SituationCommand
            // Cada confirmação começa outro comando: a mensagem do anterior não fica nele. A revisão não serve de chave: no reenvio
            // de quem saiu e voltou, a ficha já tem a que o comando gravou.
            key={confirmed}
            party={party}
            reload={reload}
            saved={(text, changed) => {
              setCurrent({ party: changed, confirmed: confirmed + 1 });
              saved(text, changed);
            }}
          />
        </div>
      )}
    </section>
  );
}

/** Inativa ou reativa. A situação pedida e a revisão lida vão no envio: o pendente não muda de sentido com outra leitura. */
function SituationCommand({ party, saved, reload }: Readonly<{ party: Party; saved: Saved; reload: () => void }>) {
  const api = useApi();
  const { id, name, roles, document, email, phone, address } = party;
  const [label, effect] = party.active
    ? ["Inativar parceiro", "continua nos registros que já o citam, e você pode reativá-lo quando quiser."]
    : ["Reativar parceiro", "volta a aparecer entre os parceiros ativos."];
  return (
    <EntryForm
      command={"party-situation/" + id}
      label={label}
      fields={[
        { name: "active", label: "Situação", hidden: true, defaultValue: String(!party.active) },
        revisionField(party),
      ]}
      ask={{ title: label + "?", text: `${name} ${effect}` }}
      submit={(_requestId, values) =>
        editParty(api, id, {
          name,
          roles,
          document,
          email,
          phone,
          address,
          active: values.active === "true",
          revision: values.revision,
        })
      }
      confirmed={(changed) => saved(changed.active ? "Parceiro reativado." : "Parceiro inativado.", changed)}
      reload={reload}
    />
  );
}
