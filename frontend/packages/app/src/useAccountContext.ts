import { useCallback, useEffect, useMemo, useState } from "react";
import { ApiError, createHttpClient, Status } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";
import { forgetCompany, rememberCompany, rememberedCompany } from "./companyPreference";

/** Intervalo da conferência do contexto da sessão, com a aba visível. */
const CONTEXT_CHECK_MS = 10_000;

export type Context = components["schemas"]["WorkContext"];

/** O primeiro acesso sem rede (ou com o servidor fora do ar); a conferência seguinte tenta de novo sozinha. */
const OFFLINE = "Sem conexão com o servidor. A tela volta sozinha quando a rede voltar.";

/** Falha de rede, ou do servidor fora do ar: passageira, não diz nada sobre o acesso da pessoa (só 401 e 403 dizem). */
const transient = (error: unknown) =>
  !(error instanceof ApiError) || (error.status !== Status.UNAUTHORIZED && error.status !== Status.FORBIDDEN);

/**
 * Contexto da pessoa: empresas, permissões e empresa escolhida. 401 e 403 fazem o contexto ser relido, e a
 * cada 10 s com a aba visível, no foco e ao voltar à aba ele é relido para aplicar permissões alteradas.
 */
export function useAccountContext(token: () => Promise<string>) {
  const [context, setContext] = useState<Context | null>(null);
  const [selected, setSelected] = useState("");
  const [generation, setGeneration] = useState(0);
  const [message, setMessage] = useState("");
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
      // Uma resposta retida no caminho não trava as releituras seguintes: cada uma expira no intervalo da conferência.
      const request = AbortSignal.any([signal, AbortSignal.timeout(CONTEXT_CHECK_MS)]);
      try {
        const next = await api<Context>("me/context", "GET", undefined, request);
        const last =
          next.companies.length === 1 ? next.companies[0] : rememberedCompany(next.accountId, next.companies);
        if (!last) forgetCompany(next.accountId);
        // A empresa aberta fica: a lembrada pode ser a que outra aba do navegador escolheu.
        setSelected((open) => (next.companies.some(({ id }) => id === open) ? open : (last?.id ?? "")));
        setContext(next);
        setMessage("");
      } catch (error) {
        if (request.aborted) return;
        // Sem rede, a empresa já aberta continua na tela, com o que a pessoa escolheu ou digitou.
        const passing = transient(error);
        setContext((current) => (passing ? current : null));
        setMessage(passing ? OFFLINE : (error as Error).message);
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
  const choose = useCallback(
    (id: string) => {
      setSelected(id);
      if (context) rememberCompany(context.accountId, context.companies, id);
    },
    [context],
  );
  return { api, context, selected, choose, message };
}
