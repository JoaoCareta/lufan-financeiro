import { useCallback, useEffect, useMemo, useState } from "react";
import { ApiError, createHttpClient, Status } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";
import { forgetCompany, keepInTab, rememberCompany, rememberedCompany } from "./companyPreference";

/** Intervalo da conferência do contexto da sessão, com a aba visível, e o limite de cada leitura antes de a tela abrir. */
export const CONTEXT_CHECK_MS = 10_000;

export type Context = components["schemas"]["WorkContext"];

/**
 * Por que o contexto não veio. `offline` é falha de rede, ou do servidor fora do ar: passageira, não diz nada sobre o acesso
 * da pessoa, e a conferência seguinte tenta de novo sozinha. Só o 401 e o 403 dizem.
 */
export type Fault = "offline" | "signedOut" | "denied";

function faultOf(error: unknown): Fault {
  const status = error instanceof ApiError ? error.status : undefined;
  if (status === Status.UNAUTHORIZED) return "signedOut";
  return status === Status.FORBIDDEN ? "denied" : "offline";
}

/** A única liberada, a que já está aberta ([current]) ou a lembrada no navegador; sem nenhuma, a pessoa escolhe. */
function companyToOpen({ accountId, companies }: Context, current: string) {
  if (companies.length === 1) return companies[0];
  return companies.find(({ id }) => id === current) ?? rememberedCompany(accountId, companies);
}

/**
 * Contexto da pessoa: empresas, permissões e empresa escolhida. 401 e 403 fazem o contexto ser relido, e a
 * cada 10 s com a aba visível, no foco e ao voltar à aba ele é relido para aplicar permissões alteradas.
 */
export function useAccountContext(token: () => Promise<string>) {
  const [context, setContext] = useState<Context | null>(null);
  const [selected, setSelected] = useState("");
  const [generation, setGeneration] = useState(0);
  const [fault, setFault] = useState<Fault | null>(null);
  const api = useMemo(
    () =>
      createHttpClient({
        token,
        onAccessLost: (path) => {
          if (path !== "me/context") setGeneration((n) => n + 1);
        },
      }),
    [token],
  );
  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    let pending = false;
    async function refresh() {
      if (pending) return;
      pending = true;
      // Uma resposta retida no caminho não trava as releituras seguintes: cada uma expira no intervalo da conferência, como falta
      // de rede.
      const request = AbortSignal.any([signal, AbortSignal.timeout(CONTEXT_CHECK_MS)]);
      try {
        const next = await api<Context>("me/context", "GET", undefined, request);
        setSelected((current) => companyToOpen(next, current)?.id ?? "");
        setContext(next);
        setFault(null);
      } catch (error) {
        if (signal.aborted) return;
        // Sem rede, a empresa já aberta continua na tela, com o que a pessoa escolheu ou digitou.
        const reason = faultOf(error);
        if (reason !== "offline") setContext(null);
        setFault(reason);
      } finally {
        pending = false;
      }
    }
    const visible = () => {
      if (document.visibilityState === "visible") void refresh();
    };
    void refresh();
    const timer = window.setInterval(visible, CONTEXT_CHECK_MS);
    window.addEventListener("focus", visible);
    document.addEventListener("visibilitychange", visible);
    return () => {
      controller.abort();
      window.clearInterval(timer);
      window.removeEventListener("focus", visible);
      document.removeEventListener("visibilitychange", visible);
    };
  }, [api, generation]);
  const accountId = context?.accountId;
  useEffect(() => {
    if (!accountId) return;
    if (selected) keepInTab(accountId, selected);
    else forgetCompany(accountId);
  }, [accountId, selected]);
  const choose = useCallback(
    (id: string) => {
      setSelected(id);
      if (accountId) rememberCompany(accountId, id);
    },
    [accountId],
  );
  return { api, context, selected, choose, fault };
}
