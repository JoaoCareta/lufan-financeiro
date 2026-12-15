import React, { useRef } from "react";
import { ConfirmDialog } from "@finance/shared/ui/ConfirmDialog";

/**
 * Formulários da tela com algo digitado e ainda não confirmado pelo servidor. Enviar não basta, porque o envio pode ser
 * recusado: o confirmado sai da tela, como o cancelado, ou volta ao começo (`reset`).
 */
export function useUnsavedEdits() {
  const edited = useRef(new Set<HTMLFormElement>());
  const watch = {
    onChange: (event: React.FormEvent) => {
      const form = (event.target as Element).closest("form");
      if (form) edited.current.add(form);
    },
    onReset: (event: React.FormEvent) => edited.current.delete(event.target as HTMLFormElement),
  };
  const pending = () => [...edited.current].some((form) => form.isConnected);
  const forget = () => edited.current.clear();
  return { watch, pending, forget };
}

export type UnsavedEdits = ReturnType<typeof useUnsavedEdits>;

/** Pergunta antes de recarregar a tela ou, com [leaving], de trocar de aba quando há informações não salvas. */
export function UnsavedDialog({
  leaving,
  proceed,
  close,
}: Readonly<{ leaving: boolean; proceed: () => void; close: () => void }>) {
  return (
    <ConfirmDialog
      title={leaving ? "Sair desta tela?" : "Recarregar a tela?"}
      confirm={leaving ? "Sair e descartar" : "Recarregar e descartar"}
      cancel="Continuar editando"
      onConfirm={proceed}
      close={close}
    >
      Há informações não salvas nesta tela. {leaving ? "Ao sair" : "Ao recarregar"}, elas serão perdidas.
    </ConfirmDialog>
  );
}
