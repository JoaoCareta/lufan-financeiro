import React, { useId, useState } from "react";
import { counted, pluralOf } from "@finance/shared/domain/plural";
import { formText } from "@finance/shared/ui/forms";
import {
  grantableModules,
  toggledRight,
  type PermissionKey,
  type Profile,
  type ProfileInput,
} from "../domain/administration";
import { EditorActions, type EditorProps, type FieldRefusal } from "./EditorParts";
import { ModuleChecks } from "./ModuleChecks";

/** O limite do servidor para o nome do perfil. */
const NAME_MAX = 128;

/**
 * O que impede salvar o nome do perfil: acima do limite, avisado ao digitar e sem cortar, ou, depois de tentar salvar
 * ([tried]), em branco ou só com espaços, dito pela tela e não pela bolha do navegador.
 */
function nameProblem(name: string, tried = true) {
  const length = name.trim().length;
  if (length > NAME_MAX) return `Use até ${NAME_MAX} caracteres no nome do perfil (tem ${length}).`;
  return tried && !length ? "Informe o nome do perfil." : "";
}

/** O nome fica inteiro no campo; a recusa do servidor também o marca, até o nome mudar. */
function NameField({
  defaultValue = "",
  refusal,
  tried,
}: Readonly<{ defaultValue?: string; refusal: FieldRefusal; tried: boolean }>) {
  const [name, setName] = useState(defaultValue);
  const problem = nameProblem(name, tried);
  const problemId = useId();
  return (
    <div>
      <label>
        Nome do perfil
        <input
          name="name"
          defaultValue={defaultValue}
          aria-invalid={refusal.fields.includes("name") || !!problem || undefined}
          aria-describedby={problem ? problemId : undefined}
          onChange={(e) => {
            setName(e.target.value);
            refusal.edited("name");
          }}
        />
      </label>
      {problem && (
        <span id={problemId} className="ua-field-error" role="alert">
          {problem}
        </span>
      )}
    </div>
  );
}

/** Cria ou edita um perfil; a edição vale na hora para todos que o usam. */
export function ProfileEditor({
  directory,
  profile,
  busy,
  refusal,
  onSave,
  onCancel,
}: Readonly<EditorProps<ProfileInput> & { profile?: Profile; refusal: FieldRefusal }>) {
  const [rights, setRights] = useState(profile?.rights ?? []);
  /** O perfil sem acesso nenhum não serve a ninguém. */
  const [empty, setEmpty] = useState(false);
  const [tried, setTried] = useState(false);
  const users = profile?.members ?? 0;
  function submit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const data = new FormData(e.currentTarget);
    setTried(true);
    if (nameProblem(formText(data, "name"))) return;
    setEmpty(!rights.length);
    if (!rights.length) return;
    onSave({ name: formText(data, "name").trim(), description: formText(data, "description").trim(), rights });
  }
  const change = (next: PermissionKey[]) => {
    setRights(next);
    setEmpty(false);
  };
  return (
    <form className="ua-form" onSubmit={submit}>
      <fieldset disabled={busy}>
        <legend>{profile ? "Editar perfil" : "Criar perfil"}</legend>
        <div className="ua-grid">
          <NameField defaultValue={profile?.name} refusal={refusal} tried={tried} />
          <label>
            Descrição
            <input name="description" maxLength={255} defaultValue={profile?.description} />
          </label>
        </div>
        <section className="ua-block">
          <h3>Acessos do perfil</h3>
          {users > 0 && (
            <p className="ua-hint">
              {counted(users, "pessoa usa", "pessoas usam")} este perfil; as mudanças valem para{" "}
              {pluralOf(users, "ela", "todas")}.
            </p>
          )}
          <ModuleChecks
            modules={grantableModules(directory)}
            checked={(key) => rights.includes(key)}
            toggle={(module, key) => change(toggledRight(module, rights, key))}
            toggleAll={(keys, value) =>
              change([...rights.filter((right) => !keys.includes(right)), ...(value ? keys : [])])
            }
          />
          {empty && (
            <p className="ua-field-error" role="alert">
              Marque ao menos um acesso.
            </p>
          )}
        </section>
      </fieldset>
      <EditorActions busy={busy} onCancel={onCancel} label="Salvar perfil" />
    </form>
  );
}
