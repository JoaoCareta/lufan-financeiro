import React, { useCallback, useEffect, useRef, useState } from "react";
import { ConfirmDialog } from "@finance/shared/ui/ConfirmDialog";
import { holdBack } from "./navigation";

/** O que espera a confirmação, por haver algo não salvo: sair da tela ou só recarregá-la. */
type Question = { leaving: boolean; proceed: () => void };

/** Faz o que tira a pessoa da tela: na hora ou, com algo não salvo, depois da confirmação. */
export type Ask = (proceed: () => void, leaving?: boolean) => void;

/**
 * Formulários da tela em [address] com algo digitado e ainda não confirmado pelo servidor. Enviar não basta, porque o envio
 * pode ser recusado: o confirmado sai da tela, como o cancelado, ou volta ao começo (`reset`).
 *
 * Com um deles aberto, tudo o que tira a pessoa da tela pergunta antes: o que passa por [ask], o Voltar do navegador e, na
 * pergunta do próprio navegador, recarregar, fechar a aba ou voltar para fora do sistema.
 */
export function useUnsavedEdits(address: string) {
  const edited = useRef(new Set<HTMLFormElement>());
  const [question, setQuestion] = useState<Question | null>(null);
  const pending = useCallback(() => [...edited.current].some((form) => form.isConnected), []);
  const ask: Ask = useCallback(
    (proceed, leaving = true) => {
      if (!pending()) return proceed();
      const discard = () => {
        edited.current.clear();
        proceed();
      };
      setQuestion({ leaving, proceed: discard });
    },
    [pending],
  );
  useEffect(
    () =>
      holdBack(() => {
        if (!pending()) return false;
        // O navegador já trocou o endereço: ele volta a ser o desta tela, e a saída confirmada repete o Voltar.
        window.history.pushState(null, "", address);
        ask(() => window.history.back());
        return true;
      }),
    [address, ask, pending],
  );
  useEffect(() => {
    const unload = (event: BeforeUnloadEvent) => {
      if (pending()) event.preventDefault();
    };
    window.addEventListener("beforeunload", unload);
    return () => window.removeEventListener("beforeunload", unload);
  }, [pending]);
  const watch = {
    onChange: (event: React.FormEvent) => {
      const form = (event.target as Element).closest("form");
      if (form) edited.current.add(form);
    },
    onReset: (event: React.FormEvent) => edited.current.delete(event.target as HTMLFormElement),
  };
  const dialog = question && <UnsavedDialog {...question} close={() => setQuestion(null)} />;
  return { watch, ask, dialog };
}

/** Pergunta antes de recarregar a tela ou, com [leaving], de sair dela. */
function UnsavedDialog({ leaving, proceed, close }: Readonly<Question & { close: () => void }>) {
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
