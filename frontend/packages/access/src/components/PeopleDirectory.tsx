import React, { useEffect } from "react";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi } from "@finance/shared/session/CompanySession";
import { ReadError } from "@finance/shared/ui/ReadError";
import { administrationPaths } from "../api";
import { accessRole, type Directory, type Person, type PersonEntry } from "../domain/administration";
import type { Administration } from "./useAdministration";
import { usePeopleSearch } from "./usePeopleSearch";

type Props = { directory: Directory; admin: Administration; version: number };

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
      {person.effective.map(({ moduleId, access, granted }) => (
        <div key={moduleId}>
          <dt>{directory.modules.find((module) => module.id === moduleId)?.name ?? moduleId}</dt>
          <dd>
            <AccessIcon denied={!granted} />
            <span>{access}</span>
          </dd>
        </div>
      ))}
    </dl>
  );
}

/** A pessoa escolhida na lista, lida à parte: a falha oferece nova tentativa, sem tirar a lista da tela. */
function PersonDetails({ directory, admin, version }: Readonly<Props>) {
  const { personId, open } = admin;
  const { value: person, reload } = useRead<Person>(
    useApi(),
    personId ? administrationPaths.person(personId) : null,
    version,
  );
  if (person === "error") return <ReadError message="Cadastro da pessoa indisponível." retry={reload} />;
  if (!person) return personId && <output>Consultando a pessoa…</output>;
  return (
    <section className="ua-card ua-detail">
      <div className="ua-heading">
        <div>
          <h3>{person.name}</h3>
          <small>{[person.login, accessRole(directory, person)].filter(Boolean).join(" · ")}</small>
        </div>
        <button type="button" onClick={() => open("editPerson", { person })}>
          Editar usuário
        </button>
      </div>
      <section>
        <h4>Acesso efetivo</h4>
        <EffectiveAccess person={person} directory={directory} />
      </section>
      <div className="ua-tools">
        <button type="button" className="ua-danger" onClick={() => open("deletePerson", { person })}>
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
  retry: () => void;
  search: string;
  setSearch: (search: string) => void;
};

/** Lista paginada de pessoas, com busca, ao lado do resumo de acesso calculado pelo servidor para a selecionada. */
function PeopleDirectory({ people, refused, nav, retry, search, setSearch, ...props }: Readonly<ListProps>) {
  const { admin, directory } = props;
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
        {people === "error" && <ReadError message="Lista de pessoas indisponível." retry={retry} />}
        {people === null && <output>Consultando pessoas…</output>}
        {Array.isArray(people) && !people.length && !refused && <p>Nenhuma pessoa encontrada.</p>}
        {Array.isArray(people) &&
          people.map((p) => (
            <button key={p.id} type="button" aria-pressed={admin.personId === p.id} onClick={() => admin.select(p.id)}>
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
      <PersonDetails {...props} />
    </div>
  );
}

export function PeopleOverview({ directory, admin, version }: Readonly<Props>) {
  const { search, setSearch, nobody, list } = usePeopleSearch(version);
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
      {nobody ? (
        <p className="empty">Nenhum usuário cadastrado.</p>
      ) : (
        <PeopleDirectory
          people={list.items}
          refused={list.refusal !== null}
          nav={list.nav}
          retry={list.reload}
          search={search}
          setSearch={setSearch}
          directory={directory}
          admin={admin}
          version={version}
        />
      )}
    </>
  );
}
