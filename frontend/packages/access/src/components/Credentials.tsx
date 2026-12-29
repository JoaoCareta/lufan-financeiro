import type { Person } from "../domain/administration";
import { PersonField, type FieldRefusal } from "./EditorParts";

type Kind = { person?: Person; locked: boolean; shared: boolean };

const KEPT = "Mantido no ERP: só muda por lá.";

/** O que cada campo explica: para que serve ou por que está travado. */
function hints({ person, locked, shared }: Kind): { name?: string; login?: string; email?: string } {
  if (shared && !person) return { login: "O login que a pessoa já usa no ERP. O nome e o e-mail vêm de lá." };
  if (shared) return { name: KEPT, login: KEPT, email: KEPT };
  if (locked)
    return {
      login: "Só o próprio administrador altera o login e a senha dele.",
      email: "Só o próprio administrador altera o e-mail dele.",
    };
  return {
    email:
      "Opcional. É para ele que vai o link de “Esqueceu sua senha?”; sem e-mail, só um administrador redefine a senha.",
  };
}

/**
 * Nome, login, e-mail e senha temporária do cadastro; o campo que o servidor recusou fica marcado até mudar. Com [locked], a
 * conta é de outro administrador: só o nome muda. Com [shared], a pessoa é mantida no ERP: incluir pede só o login dela, e nada
 * disso se edita aqui.
 */
export function Credentials({ person, locked, shared, refusal }: Readonly<Kind & { refusal: FieldRefusal }>) {
  const help = hints({ person, locked, shared });
  const linking = shared && !person;
  const kept = shared && !linking;
  return (
    <div className="ua-grid">
      {!linking && (
        <PersonField
          refusal={refusal}
          label="Nome"
          name="name"
          required
          pattern="\s*\S(.{0,126}\S)?\s*"
          defaultValue={person?.name}
          readOnly={kept}
          help={help.name}
          error="Informe o nome da pessoa. Use até 128 caracteres."
        />
      )}
      <PersonField
        refusal={refusal}
        label="Login"
        name="login"
        required
        pattern="\s*[a-z0-9._\-]{3,64}\s*"
        maxLength={64}
        autoCapitalize="none"
        spellCheck={false}
        autoComplete="off"
        defaultValue={person?.login}
        readOnly={locked || kept}
        // Quem inclui só digita o login: a recusa do nome ou do e-mail do ERP também aparece nele.
        help={linking && refusal.fields.includes("login") ? refusal.reason : help.login}
        error="Use no login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado."
      />
      {!linking && (
        <PersonField
          refusal={refusal}
          label="E-mail"
          name="email"
          type="email"
          maxLength={254}
          autoCapitalize="none"
          spellCheck={false}
          autoComplete="off"
          defaultValue={person?.email}
          readOnly={locked || kept}
          help={help.email}
          error="Informe um e-mail válido ou deixe em branco."
        />
      )}
      {!locked && !shared && (
        <PersonField
          refusal={refusal}
          label="Senha temporária"
          name="password"
          type="password"
          autoComplete="new-password"
          required={!person}
          minLength={12}
          maxLength={128}
          help={
            (person ? "Deixe em branco para manter a senha atual. " : "") +
            "Use de 12 a 128 caracteres. A pessoa deverá trocar a senha temporária no próximo acesso."
          }
          error="Informe uma senha temporária de 12 a 128 caracteres."
        />
      )}
    </div>
  );
}
