import React, { type ReactNode, useCallback, useEffect, useMemo, useState } from "react";
import { ApiError, createHttpClient, Status } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";
import type { Company } from "@finance/shared/session/CompanySession";
import { forgetCompany, rememberCompany, rememberedCompany } from "./companyPreference";
import { CompanyWorkspace, StationHeader } from "./CompanyWorkspace";
import { useRoute } from "./navigation";

/** Intervalo da conferência do contexto da sessão, com a aba visível. */
const CONTEXT_CHECK_MS = 10_000;

type Context = components["schemas"]["WorkContext"];

/** O primeiro acesso sem rede (ou com o servidor fora do ar); a conferência seguinte tenta de novo sozinha. */
const OFFLINE = "Sem conexão com o servidor. A tela volta sozinha quando a rede voltar.";

/** Falha de rede, ou do servidor fora do ar: passageira, não diz nada sobre o acesso da pessoa (só 401 e 403 dizem). */
const transient = (error: unknown) =>
  !(error instanceof ApiError) || (error.status !== Status.UNAUTHORIZED && error.status !== Status.FORBIDDEN);

/**
 * Contexto da pessoa: empresas, permissões e empresa escolhida. 401 e 403 fazem o contexto ser relido, e a
 * cada 10 s com a aba visível, no foco e ao voltar à aba ele é relido para aplicar permissões alteradas.
 */
function useAccountContext(token: () => Promise<string>) {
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
        const current =
          next.companies.length === 1 ? next.companies[0] : rememberedCompany(next.accountId, next.companies);
        setSelected(current?.id ?? "");
        if (!current) forgetCompany(next.accountId);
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

type Picker = { context: Context; selected: string; choose: (id: string) => void };

function CompanyPicker({ context, selected, choose }: Readonly<Picker>) {
  return (
    <label className="company-picker">
      Trocar empresa{" "}
      <select value={selected} onChange={(e) => choose(e.target.value)}>
        <option value="" disabled>
          Escolha uma empresa
        </option>
        {context.companies.map((c) => (
          <option key={c.id} value={c.id}>
            {c.name}
          </option>
        ))}
      </select>
    </label>
  );
}

function SignOutIcon() {
  return (
    <svg
      aria-hidden="true"
      focusable="false"
      width="16"
      height="16"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.75"
      strokeLinecap="round"
      strokeLinejoin="round"
    >
      <path d="M10 4H5v16h5M9 12h12m-5-5 5 5-5 5" />
    </svg>
  );
}

/** Grupo da empresa escolhida (ou da primeira), a empresa e o botão Sair na mesma faixa. */
function Controls({
  context,
  company,
  picker,
  logout,
}: Readonly<{
  context: Context | null;
  company?: Company;
  picker: ReactNode;
  logout: () => void;
}>) {
  const groupName = (company ?? context?.companies[0])?.groupName;
  return (
    <div className="station-controls">
      {groupName !== undefined && (
        <div className="station-context">
          <dl>
            <div>
              <dt>Grupo</dt>
              <dd>{groupName}</dd>
            </div>
            {company && !picker && (
              <div>
                <dt>Empresa</dt>
                <dd>{company.name}</dd>
              </div>
            )}
          </dl>
          {company && picker}
        </div>
      )}
      <button type="button" onClick={logout}>
        <SignOutIcon />
        Sair
      </button>
    </div>
  );
}

function statusText(message: string, context: Context | null): string {
  if (message) return message;
  if (!context) return "Carregando…";
  return context.companies.length ? "Escolha uma empresa" : "Nenhuma empresa liberada";
}

export function AppShell({ token, logout }: Readonly<{ token: () => Promise<string>; logout: () => void }>) {
  const { api, context, selected, choose, message } = useAccountContext(token);
  const { route, navigate, replace } = useRoute();
  const company = context?.companies.find((c) => c.id === selected);
  const picker = context && context.companies.length > 1 && (
    <CompanyPicker
      context={context}
      selected={selected}
      choose={(id) => {
        choose(id);
        navigate({ page: "parties" });
      }}
    />
  );
  const controls = <Controls context={context} company={company} picker={picker} logout={logout} />;
  if (context && company) {
    return (
      <CompanyWorkspace
        // Uma permissão alterada remonta a empresa: descarta dados, detalhes e rascunhos, mas mantém a rota.
        key={context.accountId + "/" + company.id + "/" + JSON.stringify(company.actions)}
        session={{ company, accountId: context.accountId, api, navigate }}
        route={route}
        redirect={replace}
        controls={controls}
      />
    );
  }
  return (
    <>
      <StationHeader controls={controls} />
      <main className="workspace-content">
        <h1 key={message || (context ? "ready" : "loading")} className="workspace-status">
          {statusText(message, context)}
        </h1>
        {picker}
        {context?.companies.length === 0 && <p>Fale com o administrador para solicitar acesso.</p>}
      </main>
    </>
  );
}
