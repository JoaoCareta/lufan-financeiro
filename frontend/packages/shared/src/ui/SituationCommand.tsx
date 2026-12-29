import { useState } from "react";
import { EntryForm } from "./EntryForm";
import { revisionField } from "./entryValues";

type Situation = { active: boolean; revision: number };

/** O botão, o efeito que a pergunta diz e o aviso de quando termina. */
type Change = { label: string; effect: string; done: string };

type Props<R> = {
  /** Como no `EntryForm`: um por registro. */
  command: string;
  record: Situation;
  inactivate: Change;
  reactivate: Change;
  submit: (situation: Situation) => Promise<R>;
  /** O aviso e o que o servidor confirmou. */
  saved: (text: string, result: R) => void;
  /** Lê de novo o que outra pessoa mudou. */
  reload: () => void;
};

/**
 * Inativa ou reativa um registro, depois de perguntar. A situação pedida e a revisão lida vão no envio: o pendente não muda de
 * sentido com outra leitura.
 */
export function SituationCommand<R extends { active: boolean }>({
  command,
  record,
  inactivate,
  reactivate,
  submit,
  saved,
  reload,
}: Readonly<Props<R>>) {
  // Cada confirmação começa outro comando: a mensagem do anterior não fica nele. A revisão não serve de chave: no reenvio de
  // quem saiu e voltou, a leitura já traz a que o comando gravou.
  const [confirmed, setConfirmed] = useState(0);
  const { label, effect } = record.active ? inactivate : reactivate;
  return (
    <EntryForm
      key={confirmed}
      command={command}
      label={label}
      fields={[
        { name: "active", label: "Situação", hidden: true, defaultValue: String(!record.active) },
        revisionField(record),
      ]}
      ask={{ title: label + "?", text: effect }}
      submit={(_requestId, { active, revision }) => submit({ active: active === "true", revision })}
      confirmed={(result) => {
        setConfirmed(confirmed + 1);
        saved((result.active ? reactivate : inactivate).done, result);
      }}
      reload={reload}
    />
  );
}
