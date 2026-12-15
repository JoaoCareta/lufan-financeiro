import React, { useEffect } from "react";
import { accessRole, type Directory, type Person, type PersonEntry, type Screen } from "../domain/administration";
import type { Administration } from "./useAdministration";
import { usePeopleSearch } from "./usePeopleSearch";

type Props = { person?: Person; directory: Directory; open: (screen: Screen) => void };

function AccessIcon({ denied }: Readonly<{ denied: boolean }>) {
  return (
    <svg aria-hidden="true" viewBox="0 0 20 20" fill="none" stroke="currentColor" strokeWidth="1.5">
      {denied ? (
        <>
          <rect x="3.5" y="8.5" width="13" height="9" rx="2" />
          <path d="M6.5 8.5v-3a3.5 3.5 0 0 1 7 0v3" />
        </>
      ) : (
        <>
          <circle cx="10" cy="10" r="7.5" />
          <path d="m6.5 10 2.5 2.5 4.5-5" />
        </>
      )}
    </svg>
  );
}

/** O acesso que vale hoje em cada módulo, calculado pelo servidor. */
function EffectiveAccess({ person, directory }: Readonly<{ person: Person; directory: Directory }>) {
  if (!person.effective.length) return <p>Nenhuma permissão concedida.</p>;
  return (
    <dl className="ua-effective">
      {person.effective.map(({ moduleId, access }) => (
        <div key={moduleId}>
          <dt>{directory.modules.find((module) => module.id === moduleId)?.name ?? moduleId}</dt>
          <dd>
            <AccessIcon denied={access === "Sem acesso"} />
            <span>{access}</span>
          </dd>
        </div>
      ))}
    </dl>
  );
}

function PersonDetails({ person, directory, open }: Readonly<Props & { person: Person }>) {
  return (
    <section className="ua-card ua-detail">
      <div className="ua-heading">
        <div>
          <h3>{person.name}</h3>
          <small>{[person.login, accessRole(directory, person)].filter(Boolean).join(" · ")}</small>
        </div>
        <button type="button" onClick={() => open("editPerson")}>
          Editar usuário
        </button>
      </div>
      <section>
        <h4>Acesso efetivo</h4>
        <EffectiveAccess person={person} directory={directory} />
      </section>
      <div className="ua-tools">
        <button type="button" className="ua-danger" onClick={() => open("deletePerson")}>
          Excluir usuário
        </button>
      </div>
    </section>
  );
}

type ListProps = Props & {
  people: PersonEntry[] | "error" | null;
  /** Busca recusada pelo servidor: o motivo vem no [nav], no lugar de "Nenhuma pessoa encontrada". */
  refused: boolean;
  nav: React.ReactNode;
  search: string;
  setSearch: (search: string) => void;
  select: (id: string) => void;
};

/** Lista paginada de pessoas, com busca, ao lado do resumo de acesso calculado pelo servidor para a selecionada. */
function PeopleDirectory({ people, refused, nav, search, setSearch, select, ...props }: Readonly<ListProps>) {
  const { person, directory } = props;
  return (
    <div className="ua-directory">
      <nav className="ua-card ua-person-list" aria-label="Pessoas">
        <h3>Pessoas</h3>
        <input
          type="search"
          aria-label="Buscar pessoa"
          aria-invalid={refused || undefined}
          placeholder="Buscar por nome ou login"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
        {people === "error" && <output>Lista de pessoas indisponível.</output>}
        {people === null && <output>Consultando pessoas…</output>}
        {Array.isArray(people) && !people.length && !refused && <p>Nenhuma pessoa encontrada.</p>}
        {Array.isArray(people) &&
          people.map((p) => (
            <button key={p.id} type="button" aria-pressed={person?.id === p.id} onClick={() => select(p.id)}>
              <span className="ua-avatar" aria-hidden="true">
                {p.name.slice(0, 1)}
              </span>
              <span>
                {p.name}
                <small>{accessRole(directory, p)}</small>
              </span>
            </button>
          ))}
        {nav}
      </nav>
      {person ? <PersonDetails {...props} person={person} /> : <output>Consultando a pessoa…</output>}
    </div>
  );
}

export function PeopleOverview({
  directory,
  admin,
  person,
  version,
}: Readonly<{
  directory: Directory;
  admin: Administration;
  person?: Person;
  version: number;
}>) {
  const { search, setSearch, list } = usePeopleSearch(version);
  const first = Array.isArray(list.items) ? list.items[0]?.id : undefined;
  const { personId, setPerson } = admin;
  // Sem pessoa escolhida, a primeira da lista aparece no detalhe. O valor atual decide, não o desta renderização: um
  // clique feito antes de o efeito rodar já escolheu outra pessoa, e ela fica.
  useEffect(() => {
    if (!personId && first) setPerson((current) => current || first);
  }, [personId, first, setPerson]);
  return (
    <>
      <div className="ua-heading">
        <div>
          <h2>Pessoas e acessos</h2>
          <p>Consulte o que cada pessoa pode ver e fazer.</p>
        </div>
        <div className="ua-tools">
          <button type="button" onClick={() => admin.open("history")}>
            Histórico de acessos
          </button>
          <button type="button" onClick={() => admin.open("profiles")}>
            Gerenciar perfis
          </button>
          <button type="button" className="ua-primary" onClick={() => admin.open("newPerson")}>
            Cadastrar usuário
          </button>
        </div>
      </div>
      {!search && Array.isArray(list.items) && !list.items.length ? (
        <p>Nenhum usuário cadastrado.</p>
      ) : (
        <PeopleDirectory
          people={list.items}
          refused={list.refusal !== null}
          nav={list.nav}
          search={search}
          setSearch={setSearch}
          person={person}
          directory={directory}
          open={admin.open}
          select={admin.select}
        />
      )}
    </>
  );
}
