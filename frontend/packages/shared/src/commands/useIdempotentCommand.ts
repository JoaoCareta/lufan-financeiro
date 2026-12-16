import { useCallback, useRef, useState } from "react";
import { ApiError, Status } from "../api/http";
import { tryStorage } from "./tryStorage";

/** Valida o que foi lido do armazenamento. Dados de outra versão ou adulterados viram `null`. */
export type IntentParser<I> = (raw: unknown) => I | null;

export type Outcome<R> =
  | { status: "confirmed"; result: R }
  | { status: "refused"; error: ApiError }
  | { status: "unconfirmed"; error: unknown }
  | { status: "busy" };

/**
 * A intenção é gravada codificada (`encodeURIComponent`): nenhum caractere vindo da tela ou do servidor chega cru ao
 * armazenamento. O parser já aceita só campos no formato esperado; a codificação fecha o caminho para quem lê o
 * `sessionStorage` sem passar por ele.
 */
function store(key: string, stored: string) {
  tryStorage(() => sessionStorage.setItem(key, encodeURIComponent(stored)));
}

function read<I>(key: string, parse: IntentParser<I>): I | null {
  try {
    return parse(JSON.parse(decodeURIComponent(sessionStorage.getItem(key) ?? "null")));
  } catch {
    return null;
  }
}

/** Remove a intenção somente se ainda for a mesma: uma resposta atrasada não apaga um comando mais novo. */
function release(key: string, intent: string) {
  tryStorage(() => {
    if (sessionStorage.getItem(key) === encodeURIComponent(intent)) sessionStorage.removeItem(key);
  });
}

/** Prefixo das chaves de comando no `sessionStorage` (veja `useCommandKey`). */
export const COMMAND_PREFIX = "finance.command.";

/** Ao sair, nenhum rascunho fica no computador para a próxima pessoa. */
export function forgetAllCommands() {
  tryStorage(() => {
    const keys = Array.from({ length: sessionStorage.length }, (_, i) => sessionStorage.key(i));
    for (const key of keys) if (key?.startsWith(COMMAND_PREFIX)) sessionStorage.removeItem(key);
  });
}

/**
 * A única implementação de comando idempotente: a chave e a carga ficam no `sessionStorage` antes do
 * envio e sobrevivem a recarga até o servidor confirmar ou recusar. Sem o armazenamento, o comando vai do mesmo jeito, e só
 * a recarga o esquece. Uma resposta perdida mantém a intenção para reenvio com a mesma chave; uma recusa definitiva (4xx de
 * domínio, inclusive 403) a descarta. Dois acionamentos antes da resposta enviam um só pedido.
 */
export function useIdempotentCommand<I>(key: string, parse: IntentParser<I>) {
  const [pending, setPending] = useState<I | null>(() => read(key, parse));
  const [busy, setBusy] = useState(false);
  const lock = useRef(false);

  const forget = useCallback(
    (stored: string) => {
      release(key, stored);
      setPending((current) => (current !== null && JSON.stringify(current) === stored ? null : current));
    },
    [key],
  );

  const submit = useCallback(
    async <R>(intent: I, send: (intent: I) => Promise<R>): Promise<Outcome<R>> => {
      if (lock.current) return { status: "busy" };
      // Grava só a intenção remontada pelo próprio leitor, campo a campo: nada fora do formato chega ao armazenamento.
      const accepted = parse(structuredClone(intent));
      if (accepted === null) return { status: "refused", error: new ApiError(Status.BAD_REQUEST, "Dados inválidos.") };
      const stored = JSON.stringify(accepted);
      lock.current = true;
      setBusy(true);
      store(key, stored);
      setPending(accepted);
      try {
        const result = await send(intent);
        forget(stored);
        return { status: "confirmed", result };
      } catch (error) {
        if (error instanceof ApiError && error.refused) {
          forget(stored);
          return { status: "refused", error };
        }
        return { status: "unconfirmed", error };
      } finally {
        lock.current = false;
        setBusy(false);
      }
    },
    [key, parse, forget],
  );

  return { pending, busy, submit };
}
