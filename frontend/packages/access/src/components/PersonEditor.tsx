import React, { useState } from "react";
import { useCompanySession } from "@finance/shared/session/CompanySession";
import { formText } from "@finance/shared/ui/forms";
import type { Directory, Person, PersonInput } from "../domain/administration";
import { Credentials, SharedCredentials } from "./Credentials";
import { EditorActions, type EditorProps, type FieldRefusal } from "./EditorParts";
import { Rules } from "./Rules";

/** O perfil marca de uma vez o que a pessoa pode ver e fazer; a descrição ajuda a escolher. */
function ProfileSelect({
  directory,
  profileId,
  change,
}: Readonly<{
  directory: Directory;
  profileId: string | null;
  change: (id: string | null) => void;
}>) {
  const profile = directory.profiles.find((p) => p.id === profileId);
  return (
    <div>
      <label>
        Perfil
        <select value={profileId ?? ""} onChange={(e) => change(e.target.value || null)}>
          <option value="">Sem perfil</option>
          {directory.profiles.map((p) => (
            <option key={p.id} value={p.id}>
              {p.name}
            </option>
          ))}
        </select>
      </label>
      {profile && <small className="ua-hint">{profile.description}</small>}
    </div>
  );
}

/** "Tipo de acesso" é o único controle de administrador. [locked]: o papel é de outro administrador, e só ele o deixa. */
function AccessType({
  administrator,
  locked,
  change,
}: Readonly<{ administrator: boolean; locked: boolean; change: (administrator: boolean) => void }>) {
  return (
    <div>
      <label>
        Tipo de acesso
        <select
          value={administrator ? "admin" : "custom"}
          disabled={locked}
          aria-describedby={administrator ? "ua-admin-help" : undefined}
          onChange={(e) => change(e.target.value === "admin")}
        >
          <option value="custom">Personalizado</option>
          <option value="admin">Administrador</option>
        </select>
      </label>
      {administrator && (
        <small id="ua-admin-help" className="ua-hint">
          {locked
            ? "Só o próprio administrador deixa este papel."
            : "Concede acesso total ao Financeiro e permite nomear outros administradores."}
        </small>
      )}
    </div>
  );
}

const blank: Pick<PersonInput, "administrator" | "rules" | "profileId"> = {
  administrator: false,
  rules: [],
  profileId: null,
};

export function PersonEditor({
  directory,
  person,
  busy,
  refusal,
  onSave,
  onCancel,
}: Readonly<EditorProps<PersonInput> & { person?: Person; refusal: FieldRefusal }>) {
  const opened = person ?? blank;
  const { accountId } = useCompanySession();
  // O servidor sempre recusa mudar a conta ou o papel de outro administrador: a tela nem oferece.
  const locked = opened.administrator && person?.id !== accountId;
  const [administrator, setAdministrator] = useState(opened.administrator);
  const [rules, setRules] = useState(opened.rules);
  const [profileId, setProfileId] = useState(opened.profileId);
  function submit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const data = new FormData(e.currentTarget);
    onSave({
      name: formText(data, "name").trim(),
      login: formText(data, "login").trim(),
      email: formText(data, "email").trim(),
      administrator,
      // O administrador alcança tudo: as regras e o perfil que a tela deixou de mostrar não vão junto.
      rules: administrator ? [] : rules,
      profileId: administrator ? null : profileId,
      // Em branco na edição: a senha continua a mesma.
      temporaryPassword: formText(data, "password") || null,
    });
  }
  return (
    <form className="ua-form" onSubmit={submit}>
      <fieldset disabled={busy}>
        <legend>{person ? "Editar pessoa" : "Cadastrar pessoa"}</legend>
        {directory.peopleSource === "shared" ? (
          <SharedCredentials person={person} refusal={refusal} />
        ) : (
          <Credentials person={person} locked={locked} refusal={refusal} />
        )}
        <section>
          <AccessType administrator={administrator} locked={locked} change={setAdministrator} />
          {!administrator && <ProfileSelect directory={directory} profileId={profileId} change={setProfileId} />}
        </section>
        {!administrator && <Rules directory={directory} rules={rules} profileId={profileId} change={setRules} />}
      </fieldset>
      <EditorActions busy={busy} onCancel={onCancel} label={person ? "Salvar alterações" : "Salvar pessoa"} />
    </form>
  );
}
