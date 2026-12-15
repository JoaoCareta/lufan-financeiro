import React, { useState } from "react";
import { formText } from "@finance/shared/ui/forms";
import type { Directory, Person, PersonInput } from "../domain/administration";
import { Credentials } from "./Credentials";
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

/** "Tipo de acesso" é o único controle de administrador. */
function AccessType({
  administrator,
  change,
}: Readonly<{ administrator: boolean; change: (administrator: boolean) => void }>) {
  return (
    <div>
      <label>
        Tipo de acesso
        <select
          value={administrator ? "admin" : "custom"}
          aria-describedby={administrator ? "ua-admin-help" : undefined}
          onChange={(e) => change(e.target.value === "admin")}
        >
          <option value="custom">Personalizado</option>
          <option value="admin">Administrador</option>
        </select>
      </label>
      {administrator && (
        <small id="ua-admin-help" className="ua-hint">
          Concede acesso total ao Financeiro e permite nomear outros administradores.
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
  const [administrator, setAdministrator] = useState(opened.administrator);
  const [rules, setRules] = useState(opened.rules);
  const [profileId, setProfileId] = useState(opened.profileId);
  function submit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const data = new FormData(e.currentTarget);
    const temporaryPassword = formText(data, "password");
    onSave({
      name: formText(data, "name").trim(),
      login: formText(data, "login").trim(),
      email: formText(data, "email").trim(),
      administrator,
      // O administrador alcança tudo: as regras e o perfil que a tela deixou de mostrar não vão junto.
      rules: administrator ? [] : rules,
      profileId: administrator ? null : profileId,
      ...(temporaryPassword && { temporaryPassword }),
    });
  }
  return (
    <form className="ua-form" onSubmit={submit}>
      <fieldset disabled={busy}>
        <legend>{person ? "Editar usuário" : "Cadastrar usuário"}</legend>
        <Credentials person={person} refusal={refusal} />
        <section className="ua-block">
          <AccessType administrator={administrator} change={setAdministrator} />
          {!administrator && <ProfileSelect directory={directory} profileId={profileId} change={setProfileId} />}
        </section>
        {!administrator && <Rules directory={directory} rules={rules} profileId={profileId} change={setRules} />}
      </fieldset>
      <EditorActions busy={busy} onCancel={onCancel} label={person ? "Salvar alterações" : "Salvar usuário"} />
    </form>
  );
}
