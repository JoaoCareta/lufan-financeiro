import { storeInTab, takeFromTab } from "@finance/shared/commands/tryStorage";
import { toSearch } from "@finance/shared/navigation/routes";
import { fromSearch } from "./navigation";

/**
 * O login volta sempre à raiz (ADR 0028): a tela pedida pelo endereço fica guardada na aba enquanto a pessoa entra. A tela
 * retomada é remontada pelas rotas da própria aplicação, então nenhum texto guardado leva a outro endereço.
 */
const LOGIN_ROUTE = "finance.login-route";
const asksPage = (search: string) => new URLSearchParams(search).has("page");

/** Guarda a tela do endereço antes de ir ao login. A volta dele, na raiz, não pede tela nenhuma e não apaga a guardada. */
export function rememberRoute() {
  const { search } = window.location;
  if (asksPage(search)) storeInTab(LOGIN_ROUTE, search);
}

/** Depois de entrar, devolve ao endereço a tela guardada, uma vez só. */
export function resumeRoute() {
  const stored = takeFromTab(LOGIN_ROUTE);
  if (stored && asksPage(stored)) window.history.replaceState(null, "", toSearch(fromSearch(stored)));
}
