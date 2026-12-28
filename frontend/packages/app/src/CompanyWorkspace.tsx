import React, { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { companyClient } from "@finance/shared/api/http";
import { toSearch, type Page, type Route } from "@finance/shared/navigation/routes";
import { CompanySessionContext, type CompanySession } from "@finance/shared/session/CompanySession";
import { takeLostFocus } from "@finance/shared/ui/takeLostFocus";
import { allowedRoute, menu, visibleMenu } from "./menu";
import { Notice } from "./Notice";
import { Screen } from "./pages";
import { useUnsavedEdits, type Ask } from "./ReloadGuard";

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

/** O aviso e a quem ele pertence: só aparece com a empresa dele aberta. */
export type CompanyNotice = { accountId: string; companyId: string; text: string };

/** O aviso da empresa, acima da tela aberta. Não pega o foco: quem o recebe já está fazendo outra coisa. */
function NoticeBar({ text, close }: Readonly<{ text: string; close: () => void }>) {
  return (
    <div className="company-notice">
      <div className="feedback" role="alert">
        {text}
        <button type="button" onClick={close}>
          Fechar aviso
        </button>
      </div>
    </div>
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
 * tela junto com a empresa. Da lista para um registro a página é a mesma, e o que a tela guarda, como a busca, continua.
 */
export function CompanyWorkspace({
  session,
  route,
  redirect,
  controls,
  notice,
  setNotice,
}: Readonly<{
  session: Omit<CompanySession, "notify">;
  route: Route;
  /** Troca a rota pedida pela aberta, inclusive no endereço, sem entrada nova no histórico. */
  redirect: (from: Route, to: Route) => void;
  controls: (ask: Ask) => React.ReactNode;
  /** O último aviso. Mora fora daqui para ficar quando uma permissão alterada remonta a empresa. */
  notice: CompanyNotice | null;
  setNotice: (notice: CompanyNotice | null) => void;
}>) {
  const { company, api: rootApi, accountId, navigate } = session;
  const api = useMemo(() => companyClient(rootApi, company.id), [rootApi, company.id]);
  const notify = useCallback(
    (text: string) => setNotice({ accountId, companyId: company.id, text }),
    [setNotice, accountId, company.id],
  );
  const noticeHere = notice?.accountId === accountId && notice.companyId === company.id;
  const value = useMemo(
    () => ({ company, accountId, api, navigate, notify }),
    [company, accountId, api, navigate, notify],
  );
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
  const address = toSearch(current ?? route);
  const { watch, ask, dialog } = useUnsavedEdits(address);
  // A tela que troca leva o foco de quem clicou num link dela: ele volta ao título, e a leitura e a rolagem, ao começo.
  const title = useRef<HTMLHeadingElement>(null);
  const opened = useRef(address);
  useEffect(() => {
    if (opened.current !== address) takeLostFocus(title.current);
    opened.current = address;
  }, [address]);
  /** O botão sai da tela com o foco, que vai para o título sem rolar: quem está no meio de uma lista continua nele. */
  function closeNotice() {
    setNotice(null);
    title.current?.focus({ preventScroll: true });
  }
  /** A aba aberta remonta e relê tudo; outra aba troca de tela. */
  function go(target: Page) {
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
      {dialog}
      {noticeHere && <NoticeBar text={notice.text} close={closeNotice} />}
      <main className="workspace-content" key={page + "#" + reloads} {...watch}>
        {current ? (
          <>
            <h1 ref={title} tabIndex={-1}>
              {label}
            </h1>
            <Screen route={current} />
          </>
        ) : (
          <Notice {...NOTHING_RELEASED} />
        )}
      </main>
    </CompanySessionContext.Provider>
  );
}
