import { counted, pluralOf } from "@finance/shared/domain/plural";
import type { DirectoryKind } from "../domain/administration";

/** Quantos perdem os acessos do perfil; sem ninguém, só isso. */
function lost(users: number) {
  if (!users) return "Ninguém usa este perfil.";
  const who = counted(users, "pessoa usa", "pessoas usam") + " este perfil e " + pluralOf(users, "perderá", "perderão");
  const kept = pluralOf(
    users,
    "Sua conta e seus registros serão preservados.",
    "Suas contas e seus registros serão preservados.",
  );
  return `${who} os acessos dele. ${kept}`;
}

/**
 * A exclusão só acontece depois desta confirmação; a pessoa excluída continua autora dos registros como "(Removido)".
 * [users] é quantas pessoas usam o perfil.
 */
export function DeleteConfirmation({
  name,
  kind,
  busy,
  users = 0,
  confirm,
  cancel,
}: Readonly<{
  name: string;
  kind: DirectoryKind;
  busy: boolean;
  users?: number;
  confirm: () => void;
  cancel: () => void;
}>) {
  return (
    <section className="ua-card ua-detail">
      <h2>Excluir {name}?</h2>
      {kind === "people" ? (
        <>
          <p>A conta perderá o acesso ao Financeiro. Seus registros manterão a autoria.</p>
          <div>
            <small>Nome nos registros após excluir</small>
            <p>
              <strong>{name} (Removido)</strong>
            </p>
          </div>
        </>
      ) : (
        <p>{lost(users)}</p>
      )}
      <div className="ua-tools">
        <button type="button" className="ua-danger" disabled={busy} onClick={confirm}>
          Confirmar exclusão
        </button>
        <button type="button" disabled={busy} onClick={cancel}>
          Cancelar
        </button>
      </div>
    </section>
  );
}
