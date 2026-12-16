import { useRef, type ReactNode } from "react";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import { useDebounced, usePagedRead } from "@finance/shared/reads/usePagedRead";
import { useApi, useCompanySession, usePermission } from "@finance/shared/session/CompanySession";
import { ReadError } from "@finance/shared/ui/ReadError";
import {
  documentText,
  isFiltered,
  NO_FILTER,
  roleOptions,
  rolesText,
  situationText,
  type Party,
  type PartyFilter,
} from "../domain/party";
import { partyListPath } from "../queries";
import { NoContacts } from "./NoContacts";

const situationOptions = [
  { value: "true", label: "Ativos" },
  { value: "false", label: "Inativos" },
];

type Props = { filter: PartyFilter; setFilter: (filter: PartyFilter) => void };

/** Todos os parceiros da empresa, na ordem do servidor, com a busca e os filtros dele. */
export function PartyList({ filter, setFilter }: Readonly<Props>) {
  const { navigate } = useCompanySession();
  const contacts = usePermission("parties.data.contacts");
  const writes = usePermission("parties.write");
  const search = useRef<HTMLInputElement>(null);
  const asked = { ...filter, search: useDebounced(filter.search) };
  const list = usePagedRead<Party>(useApi(), partyListPath(asked));
  /** O botão sai da tela com o resultado vazio, e o foco volta à busca. */
  const clear = () => {
    setFilter(NO_FILTER);
    search.current?.focus();
  };
  return (
    <>
      {writes && (
        <div className="row">
          <button type="button" className="primary" onClick={() => navigate({ page: "parties", editing: true })}>
            Cadastrar parceiro
          </button>
        </div>
      )}
      <div role="search" className="filters">
        <label>
          {contacts ? "Buscar por nome ou documento" : "Buscar por nome"}
          <input
            ref={search}
            type="search"
            value={filter.search}
            aria-invalid={list.refusal !== null}
            onChange={(e) => setFilter({ ...filter, search: e.target.value })}
          />
        </label>
        <FilterSelect
          label="Papel"
          options={roleOptions}
          value={filter.role}
          choose={(role) => setFilter({ ...filter, role })}
        />
        <FilterSelect
          label="Situação"
          options={situationOptions}
          value={filter.active}
          choose={(active) => setFilter({ ...filter, active })}
        />
      </div>
      {!contacts && <NoContacts />}
      <PartyRows
        list={list}
        contacts={contacts}
        empty={
          isFiltered(asked) ? (
            <>
              <p>Nenhum parceiro encontrado com estes filtros.</p>
              <button type="button" onClick={clear}>
                Limpar filtros
              </button>
            </>
          ) : (
            <p>Nenhum parceiro cadastrado.{writes && " Use “Cadastrar parceiro” para incluir o primeiro."}</p>
          )
        }
      />
      {list.nav}
    </>
  );
}

type FilterSelectProps = {
  label: string;
  options: { value: string; label: string }[];
  value: string;
  choose: (value: string) => void;
};

function FilterSelect({ label, options, value, choose }: Readonly<FilterSelectProps>) {
  return (
    <label>
      {label}
      <select value={value} onChange={(e) => choose(e.target.value)}>
        <option value="">Todos</option>
        {options.map((o) => (
          <option key={o.value} value={o.value}>
            {o.label}
          </option>
        ))}
      </select>
    </label>
  );
}

type RowsProps = { list: ReturnType<typeof usePagedRead<Party>>; contacts: boolean; empty: ReactNode };

/** As linhas ou, no lugar delas, o que há a dizer. */
function PartyRows({ list, contacts, empty }: Readonly<RowsProps>) {
  const { items, loading, refusal, reload } = list;
  if (items === "error") return <ReadError message="Lista de parceiros indisponível." retry={reload} />;
  const none = items === null || items.length === 0;
  // O vazio só é dito pela resposta: o da leitura anterior não vale para o filtro novo. A busca recusada também não o diz: o
  // motivo está abaixo.
  const answered = none && !loading && refusal === null;
  return (
    <div>
      {/* Fica na tela também calada: o leitor de tela só anuncia o que muda numa região que já estava lá. */}
      <div role="status" className={answered ? "empty" : undefined}>
        {answered && empty}
        {none && loading && <p>Consultando parceiros…</p>}
      </div>
      {!none && <PartyTable parties={items} contacts={contacts} loading={loading} />}
    </div>
  );
}

type TableProps = { parties: Party[]; contacts: boolean; loading: boolean };

function PartyTable({ parties, contacts, loading }: Readonly<TableProps>) {
  return (
    <div className="table-scroll" role="region" aria-label="Lista de parceiros" aria-busy={loading} tabIndex={0}>
      <table>
        <thead>
          <tr>
            <th scope="col">Nome</th>
            <th scope="col">Papéis</th>
            {contacts && <th scope="col">CPF ou CNPJ</th>}
            <th scope="col">Situação</th>
          </tr>
        </thead>
        <tbody>
          {parties.map((party) => (
            <tr key={party.id}>
              <td>
                <RouteLink to={{ page: "parties", partyId: party.id }}>{party.name}</RouteLink>
              </td>
              <td>{rolesText(party.roles)}</td>
              {contacts && (
                <td className="nowrap">{party.document ? documentText(party.document) : "Não informado"}</td>
              )}
              <td>{situationText(party.active)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
