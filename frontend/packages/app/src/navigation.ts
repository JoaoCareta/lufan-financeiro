import { useCallback, useEffect, useState } from "react";
import { toSearch, type Navigate, type Page, type Route } from "@finance/shared/navigation/routes";

/**
 * Rotas na query string (`/?page=parties&partyId=...`). O caminho é sempre `/`, então recarregar a tela não depende de
 * reescrita no servidor, e o fragmento fica livre para o retorno do login OIDC. Um endereço antigo (`/lancamentos`) perde o
 * caminho ao abrir.
 */
type Read = (key: string) => string | undefined;

/** A lista, a ficha de um título, ou um formulário: o de lançar não tem título, e os outros são de um. */
const titles = (page: "payables" | "receivables") => (text: Read) => {
  const [titleId, form, settlementId] = [text("titleId"), text("form"), text("settlementId")];
  if (form === "title") return { page, titleId, form } as const;
  if (!titleId) return { page };
  if (form === "settlement" || form === "cancellation") return { page, titleId, form } as const;
  if (form === "reversal" && settlementId) return { page, titleId, form, settlementId } as const;
  return { page, titleId };
};

/** Cada página lê só os seus parâmetros; os demais são ignorados. */
const parsers: Record<Page, (text: Read) => Route> = {
  dashboard: (text) => ({ page: "dashboard", month: text("month") }),
  parties: (text) => ({ page: "parties", partyId: text("partyId"), editing: text("editing") === "true" || undefined }),
  chart: (text) => {
    const form = text("form");
    return form === "group" || form === "account" ? { page: "chart", form, id: text("id") } : { page: "chart" };
  },
  payables: titles("payables"),
  receivables: titles("receivables"),
  treasury: (text) => {
    const [accountId, form, transferId] = [text("accountId"), text("form"), text("transferId")];
    if (form === "transfer") return { page: "treasury", form };
    if (form === "account") return { page: "treasury", form, accountId };
    if (!accountId) return { page: "treasury" };
    const period = { from: text("from"), until: text("until") };
    if (form === "reversal" && transferId) return { page: "treasury", accountId, form, transferId, ...period };
    return { page: "treasury", accountId, ...period };
  },
  incomeStatement: (text) => ({
    page: "incomeStatement",
    regime: text("regime") === "cash" ? "cash" : undefined,
    period: text("period"),
  }),
  cashFlow: (text) => ({ page: "cashFlow", from: text("from"), until: text("until") }),
  access: () => ({ page: "access" }),
};

/** Lê a rota da URL. Uma página ausente ou desconhecida pede o painel, e o menu a troca pela primeira liberada. */
export function fromSearch(search: string): Route {
  const params = new URLSearchParams(search);
  const page = params.get("page") ?? "";
  const parse = Object.hasOwn(parsers, page) ? parsers[page as Page] : parsers.dashboard;
  return parse((key) => params.get(key) || undefined);
}

let held: (() => boolean) | null = null;

/**
 * [hold] responde ao Voltar do navegador antes de a tela trocar, e com verdadeiro ela fica. Devolve como soltá-lo. O histórico é
 * um só na página, e quem o segura também.
 */
export function holdBack(hold: () => boolean) {
  held = hold;
  return () => {
    held = null;
  };
}

/** Estado da rota sincronizado com o histórico do navegador, inclusive o botão Voltar. */
export function useRoute() {
  const [route, setRoute] = useState<Route>(() => fromSearch(window.location.search));
  useEffect(() => {
    const { pathname, search } = window.location;
    if (pathname !== "/") window.history.replaceState(null, "", "/" + search);
    const restore = () => {
      if (!held?.()) setRoute(fromSearch(window.location.search));
    };
    window.addEventListener("popstate", restore);
    return () => window.removeEventListener("popstate", restore);
  }, []);
  const navigate: Navigate = useCallback((next, replace = false) => {
    const search = toSearch(next);
    if (replace) window.history.replaceState(null, "", search);
    else if (search !== window.location.search) window.history.pushState(null, "", search);
    setRoute(next);
  }, []);
  /**
   * A tela aberta no lugar da pedida ([from], proibida): o endereço passa a ser o dela, sem entrada nova no histórico. Se
   * o endereço já pede outra tela (um clique no menu chegou antes do efeito que redireciona), nada muda.
   */
  const replace = useCallback((from: Route, next: Route) => {
    if (toSearch(fromSearch(window.location.search)) !== toSearch(from)) return;
    window.history.replaceState(null, "", toSearch(next));
    setRoute(next);
  }, []);
  return { route, navigate, replace };
}
