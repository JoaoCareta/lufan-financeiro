import React from "react";
import { ConfirmDialog } from "./ConfirmDialog";

type ActionsProps = {
  label: string;
  primary: boolean;
  busy: boolean;
  cancel?: () => void;
  dismiss?: string;
};

/** O botão que envia o formulário e o que desiste dele. */
export function EntryActions({ label, primary, busy, cancel, dismiss = "Cancelar" }: Readonly<ActionsProps>) {
  return (
    <div className="row">
      <button type="submit" className={primary ? "primary" : undefined} disabled={busy}>
        {label}
      </button>
      {cancel && (
        <button type="button" disabled={busy} onClick={cancel}>
          {dismiss}
        </button>
      )}
    </div>
  );
}

/** A pergunta antes de trocar o que foi digitado pelo que está gravado. */
export function ReloadQuestion({ reload, close }: Readonly<{ reload: () => void; close: () => void }>) {
  return (
    <ConfirmDialog
      title="Recarregar o cadastro?"
      confirm="Recarregar e descartar"
      cancel="Continuar editando"
      onConfirm={reload}
      close={close}
    >
      O que você digitou será trocado pelo que está gravado agora.
    </ConfirmDialog>
  );
}
