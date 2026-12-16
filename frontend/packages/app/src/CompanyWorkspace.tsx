import React, { useEffect, useMemo, useState } from "react";
import { companyClient } from "@finance/shared/api/http";
import type { Page, Route } from "@finance/shared/navigation/routes";
import { CompanySessionContext, type CompanySession } from "@finance/shared/session/CompanySession";
import { allowedRoute, menu, visibleMenu } from "./menu";
import { toSearch } from "./navigation";
import { Notice } from "./Notice";
import { screens } from "./pages";
import { UnsavedDialog, useUnsavedEdits } from "./ReloadGuard";

/** Faz o que tira a pessoa da tela: na hora ou, com algo não salvo, depois da confirmação. */
export type Leave = (proceed: () => void) => void;

export function AppHeader({
  controls,
  children,
}: Readonly<{ controls?: React.ReactNode; children?: React.ReactNode }>) {
  return (
    <header className="app-header">
      <div className="app-bar">
        <div className="app-identity">
          <div className="app-brand">
            <strong>Lufan Financeiro</strong>
          </div>
          {controls}
        </div>
        {children}
      </div>
    </header>
  );
}

/** A pessoa entra, mas nenhuma tela do acesso dela existe no menu. */
const NOTHING_RELEASED = {
  title: "Nenhum módulo liberado",
  hint: "Nenhuma tela desta empresa está disponível para você. Fale com o administrador para solicitar acesso.",
};

/**
 * Tela de uma empresa: menu pelas permissões e a rota atual. Cada tela lê a sessão por contexto React.
 * Clicar no item do menu da tela aberta a recarrega (remonta e relê tudo); em outro item, troca de tela. Com algo não
 * salvo, as duas perguntam antes, e também a troca de empresa e o Sair dos [controls]. A pergunta mora aqui para sair da
 * tela junto com a empresa.
 */
export function CompanyWorkspace({
  session,
  route,
  redirect,
  controls,
}: Readonly<{
  session: CompanySession;
  route: Route;
  /** Troca a rota pedida pela aberta, inclusive no endereço, sem entrada nova no histórico. */
  redirect: (from: Route, to: Route) => void;
  controls: (leave: Leave) => React.ReactNode;
}>) {
  const { company, api: rootApi, accountId, navigate } = session;
  const api = useMemo(() => companyClient(rootApi, company.id), [rootApi, company.id]);
  const value = useMemo(() => ({ company, accountId, api, navigate }), [company, accountId, api, navigate]);
  const current = allowedRoute(route, company);
  // A tela proibida (pelo endereço ou por uma revogação) dá lugar à primeira liberada também no endereço, para o link
  // compartilhado abrir o que se vê.
  useEffect(() => {
    const opened = allowedRoute(route, company);
    if (opened && toSearch(opened) !== toSearch(route)) redirect(route, opened);
  }, [route, company, redirect]);
  const entries = visibleMenu(company);
  const page = current?.page;
  const label = menu.find((entry) => entry.page === page)?.label;
  const [reloads, setReloads] = useState(0);
  const edits = useUnsavedEdits();
  /** O que espera a confirmação, por haver algo não salvo: sair da tela ou só recarregá-la. */
  const [asking, setAsking] = useState<{ leaving: boolean; proceed: () => void } | null>(null);
  function ask(proceed: () => void, leaving = true) {
    if (edits.pending()) setAsking({ leaving, proceed });
    else proceed();
  }
  /** A aba aberta remonta e relê tudo; outra aba troca de tela. As duas descartam o que não foi salvo. */
  function go(target: Page) {
    edits.forget();
    navigate({ page: target });
    if (target === page) setReloads((n) => n + 1);
  }
  return (
    <CompanySessionContext.Provider value={value}>
      <AppHeader controls={controls(ask)}>
        {entries.length > 0 && (
          <nav className="app-nav" aria-label="Menu principal">
            {entries.map((entry) => (
              <button
                key={entry.page}
                type="button"
                aria-current={entry.page === page ? "page" : undefined}
                onClick={() => ask(() => go(entry.page), entry.page !== page)}
              >
                {entry.label}
              </button>
            ))}
          </nav>
        )}
      </AppHeader>
      {asking && <UnsavedDialog {...asking} close={() => setAsking(null)} />}
      <main className="workspace-content" key={JSON.stringify(current) + "#" + reloads} {...edits.watch}>
        {page ? <h1>{label}</h1> : <Notice {...NOTHING_RELEASED} />}
        {page && screens[page]?.()}
      </main>
    </CompanySessionContext.Provider>
  );
}
