import type { ComponentProps } from "react";
import type { Person } from "../domain/administration";
import { PersonField, type FieldRefusal } from "./EditorParts";

type FieldProps = Readonly<Pick<ComponentProps<typeof PersonField>, "refusal" | "defaultValue" | "readOnly" | "help">>;

function NameField(props: FieldProps) {
  return (
    <PersonField
      {...props}
      label="Nome"
      name="name"
      required
      pattern="\s*\S(.{0,126}\S)?\s*"
      error="Informe o nome da pessoa. Use até 128 caracteres."
    />
  );
}

function LoginField(props: FieldProps) {
  return (
    <PersonField
      {...props}
      label="Login"
      name="login"
      required
      pattern="\s*[a-z0-9._\-]{3,64}\s*"
      maxLength={64}
      autoCapitalize="none"
      spellCheck={false}
      autoComplete="off"
      error="Use no login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado."
    />
  );
}

function EmailField(props: FieldProps) {
  return (
    <PersonField
      {...props}
      label="E-mail"
      name="email"
      type="email"
      maxLength={254}
      autoCapitalize="none"
      spellCheck={false}
      autoComplete="off"
      error="Informe um e-mail válido ou deixe em branco."
    />
  );
}

/**
 * Nome, login, e-mail e senha temporária do cadastro; o campo que o servidor recusou fica marcado até mudar. Com [locked], a
 * conta é de outro administrador: só o nome muda.
 */
export function Credentials({
  person,
  locked,
  refusal,
}: Readonly<{ person?: Person; locked: boolean; refusal: FieldRefusal }>) {
  return (
    <div className="ua-grid">
      <NameField refusal={refusal} defaultValue={person?.name} />
      <LoginField
        refusal={refusal}
        defaultValue={person?.login}
        readOnly={locked}
        help={locked ? "Só o próprio administrador altera o login e a senha dele." : undefined}
      />
      <EmailField
        refusal={refusal}
        defaultValue={person?.email}
        readOnly={locked}
        help={
          locked
            ? "Só o próprio administrador altera o e-mail dele."
            : "Opcional. É para ele que vai o link de “Esqueceu sua senha?”; sem e-mail, só um administrador redefine a senha."
        }
      />
      {!locked && (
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

/** A pessoa mantida no ERP: incluir pede só o login dela, e nada disso se edita aqui. */
export function SharedCredentials({ person, refusal }: Readonly<{ person?: Person; refusal: FieldRefusal }>) {
  if (!person) {
    // Quem inclui só digita o login: a recusa do nome ou do e-mail do ERP também aparece nele.
    const refused = refusal.fields.includes("login");
    const hint = "O login que a pessoa já usa no ERP. O nome e o e-mail vêm de lá.";
    return (
      <div className="ua-grid">
        <LoginField refusal={refusal} help={refused ? refusal.reason : hint} />
      </div>
    );
  }
  const kept = { refusal, readOnly: true, help: "Mantido no ERP: só muda por lá." };
  return (
    <div className="ua-grid">
      <NameField {...kept} defaultValue={person.name} />
      <LoginField {...kept} defaultValue={person.login} />
      <EmailField {...kept} defaultValue={person.email} />
    </div>
  );
}
