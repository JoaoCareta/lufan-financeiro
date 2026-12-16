import type { Person } from "../domain/administration";
import { PersonField, type FieldRefusal } from "./EditorParts";

/**
 * Nome, login, e-mail e senha temporária do cadastro; o campo que o servidor recusou fica marcado até mudar. Com [locked], a
 * conta é de outro administrador: só o nome muda.
 */
export function Credentials({
  person,
  locked,
  refusal,
}: Readonly<{ person?: Person; locked: boolean; refusal: FieldRefusal }>) {
  const preserveLogin = person?.login === "";
  const loginHelp = preserveLogin ? "Deixe em branco para manter o login atual." : undefined;
  return (
    <div className="ua-grid">
      <PersonField
        refusal={refusal}
        label="Nome"
        name="name"
        required
        pattern="\s*\S(.{0,126}\S)?\s*"
        defaultValue={person?.name}
        error="Informe o nome do usuário. Use até 128 caracteres."
      />
      <PersonField
        refusal={refusal}
        label="Login"
        name="login"
        required={!preserveLogin}
        pattern="\s*[a-z0-9._\-]{3,64}\s*"
        maxLength={64}
        autoCapitalize="none"
        spellCheck={false}
        autoComplete="off"
        defaultValue={person?.login}
        readOnly={locked}
        help={locked ? "Só o próprio administrador altera o login e a senha dele." : loginHelp}
        error="Use no login de 3 a 64 letras minúsculas sem acento, números, ponto, hífen ou sublinhado."
      />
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
        readOnly={locked}
        help={
          locked
            ? "Só o próprio administrador altera o e-mail dele."
            : "Opcional. É para ele que vai o link de “Esqueceu sua senha?”; sem e-mail, só um administrador redefine a senha."
        }
        error="Informe um e-mail válido ou deixe em branco."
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
            "Use de 12 a 128 caracteres. O usuário deverá trocar a senha temporária no próximo acesso."
          }
          error="Informe uma senha temporária de 12 a 128 caracteres."
        />
      )}
    </div>
  );
}
