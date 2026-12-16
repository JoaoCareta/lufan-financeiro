import { useRef, type ReactNode } from "react";
import { RouteLink } from "@finance/shared/navigation/RouteLink";
import { useDebounced, usePagedRead } from "@finance/shared/reads/usePagedRead";
import { useApi, useCompanySession, usePermission } from "@finance/shared/session/CompanySession";
import { ReadError } from "@finance/shared/ui/ReadError";
import { StatusLine } from "@finance/shared/ui/StatusLine";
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
            <div className="empty">
              <p>Nenhum parceiro encontrado com estes filtros.</p>
              <button type="button" onClick={clear}>
                Limpar filtros
              </button>
            </div>
          ) : (
            <p className="empty">
              Nenhum parceiro cadastrado.{writes && " Use “Cadastrar parceiro” para incluir o primeiro."}
            </p>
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

function PartyRows({ list, contacts, empty }: Readonly<RowsProps>) {
  const { items, loading, refusal, reload } = list;
  if (items === "error") return <ReadError message="Lista de parceiros indisponível." retry={reload} />;
  // O vazio só é dito pela resposta: o da leitura anterior não vale para o filtro novo.
  if (items === null || (loading && items.length === 0)) return <StatusLine>Consultando parceiros…</StatusLine>;
  // A busca recusada não diz que nada foi encontrado: o motivo está abaixo.
  if (items.length === 0) return refusal === null && empty;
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
          {items.map((party) => (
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
