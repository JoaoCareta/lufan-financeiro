import { useState } from "react";
import { loaded, useRead } from "@finance/shared/reads/useRead";
import { useApi } from "@finance/shared/session/CompanySession";
import { ReadError } from "@finance/shared/ui/ReadError";
import { StatusLine } from "@finance/shared/ui/StatusLine";
import { administrationPaths } from "../api";
import type { Directory, Person } from "../domain/administration";
import { AccessHistory } from "./AccessHistory";
import { DeleteConfirmation } from "./DeleteConfirmation";
import { PeopleOverview } from "./PeopleDirectory";
import { PersonEditor } from "./PersonEditor";
import { profileScreen, ProfilesOverview } from "./Profiles";
import { useAdministration, type Administration } from "./useAdministration";
import "../administration.css";

type ScreenProps = { directory: Directory; admin: Administration };
type Versioned = ScreenProps & { version: number };

function focusFeedback(notice: HTMLDivElement | null) {
  notice?.focus();
}

function personScreen({ directory, admin, person }: ScreenProps & { person?: Person }) {
  const { screen, busy, open, submit } = admin;
  const common = { directory, busy, refusal: admin.refusal("people"), onCancel: () => open("people") };
  if (screen === "newPerson")
    return (
      <PersonEditor
        key="newPerson"
        {...common}
        onSave={(data) => void submit({ kind: "people", mode: "create", data })}
      />
    );
  if (!person) return null;
  if (screen === "editPerson")
    return (
      <PersonEditor
        key={person.id}
        {...common}
        person={person}
        onSave={(data) => void submit({ kind: "people", mode: "edit", item: person, data })}
      />
    );
  if (screen === "deletePerson")
    return (
      <DeleteConfirmation
        name={person.name}
        kind="people"
        busy={busy}
        confirm={() => void submit({ kind: "people", mode: "delete", item: person })}
        cancel={common.onCancel}
      />
    );
  return null;
}

function overviewScreen({ directory, admin, person, version }: Versioned & { person?: Person }) {
  if (admin.screen === "history") return <AccessHistory back={() => admin.open("people")} directory={directory} />;
  if (admin.screen === "profiles") return <ProfilesOverview directory={directory} admin={admin} />;
  return <PeopleOverview directory={directory} admin={admin} person={person} version={version} />;
}

/** Tela da lista que o erro deixa recarregar: perfis ou pessoas. */
const listScreen = (screen: string) => (screen.toLowerCase().includes("profile") ? "profiles" : "people");

function AdministrationScreen({ directory, admin, version }: Readonly<Versioned>) {
  const api = useApi();
  const detail = useRead<Person>(api, admin.personId ? administrationPaths.person(admin.personId) : null, version);
  const person = loaded(detail.value) ?? undefined;
  const profile = directory.profiles.find((p) => p.id === admin.profileId);
  return (
    personScreen({ directory, admin, person }) ??
    profileScreen({ directory, admin, profile }) ??
    overviewScreen({ directory, admin, person, version })
  );
}

/** Toda permissão mostrada vem do servidor, para a empresa e a conta em uso. */
export function UserAdministration() {
  const api = useApi();
  const { value, reload, refresh } = useRead<Directory>(api, administrationPaths.directory);
  // Cada comando confirmado relê o diretório, a lista de pessoas e o cadastro aberto.
  const [version, setVersion] = useState(0);
  const admin = useAdministration(api, () => {
    refresh();
    setVersion((n) => n + 1);
  });
  const { message, fault, reloadable, busy, screen, open } = admin;
  const feedback = message && (
    <div className="ua-feedback" role={fault ? "alert" : "status"} tabIndex={-1} ref={focusFeedback}>
      {message}
      {reloadable && (
        <button
          type="button"
          disabled={busy}
          onClick={() => {
            open(listScreen(screen));
            reload();
          }}
        >
          Recarregar cadastros
        </button>
      )}
    </div>
  );
  if (value === "error")
    return (
      <div className="ua-section">
        {feedback}
        <ReadError message="Administração de usuários indisponível." retry={reload} />
      </div>
    );
  if (!value)
    return (
      <div className="ua-section">
        {feedback}
        <StatusLine>Consultando usuários e perfis…</StatusLine>
      </div>
    );
  return (
    <div className="ua-section">
      {!fault && feedback}
      <AdministrationScreen directory={value} admin={admin} version={version} />
      {fault && feedback}
    </div>
  );
}
