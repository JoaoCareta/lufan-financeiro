import React, { useEffect, useMemo, useState } from "react";
import { companyClient } from "@finance/shared/api/http";
import type { Page, Route } from "@finance/shared/navigation/routes";
import { CompanySessionContext, type CompanySession } from "@finance/shared/session/CompanySession";
import { allowedRoute, menu, visibleMenu } from "./menu";
import { toSearch } from "./navigation";
import { screens } from "./pages";
import { UnsavedDialog, useUnsavedEdits } from "./ReloadGuard";

export function StationHeader({
  controls,
  children,
}: Readonly<{ controls: React.ReactNode; children?: React.ReactNode }>) {
  return (
    <header className="station-header">
      <div className="station-bar">
        <div className="station-identity">
          <div className="station-brand">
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
function NothingReleased() {
  return (
    <>
      <h1>Nenhum módulo liberado</h1>
      <p>Nenhuma tela desta empresa está disponível para você. Fale com o administrador para solicitar acesso.</p>
    </>
  );
}

/**
 * Tela de uma empresa: menu pelas permissões e a rota atual. Cada tela lê a sessão por contexto React.
 * Clicar no item do menu da tela aberta a recarrega (remonta e relê tudo); em outro item, troca de tela. Com algo não
 * salvo, as duas perguntam antes.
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
  controls: React.ReactNode;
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
  const edits = useUnsavedEdits();
  const [reloads, setReloads] = useState(0);
  const [asking, setAsking] = useState<Page | null>(null);
  /** A aba aberta remonta e relê tudo; outra aba troca de tela. As duas descartam o que não foi salvo. */
  function go(target: Page) {
    edits.forget();
    navigate({ page: target });
    if (target === page) setReloads((n) => n + 1);
  }
  function open(target: Page) {
    if (edits.pending()) setAsking(target);
    else go(target);
  }
  return (
    <CompanySessionContext.Provider value={value}>
      <StationHeader controls={controls}>
        {entries.length > 0 && (
          <nav className="station-nav" aria-label="Menu principal">
            {entries.map((entry) => (
              <button
                key={entry.page}
                type="button"
                aria-current={entry.page === page ? "page" : undefined}
                onClick={() => open(entry.page)}
              >
                {entry.label}
              </button>
            ))}
          </nav>
        )}
      </StationHeader>
      {asking && <UnsavedDialog leaving={asking !== page} proceed={() => go(asking)} close={() => setAsking(null)} />}
      <main className="workspace-content" key={JSON.stringify(current) + "#" + reloads} {...edits.watch}>
        {page ? <h1>{label}</h1> : <NothingReleased />}
        {page && screens[page]?.()}
      </main>
    </CompanySessionContext.Provider>
  );
}
