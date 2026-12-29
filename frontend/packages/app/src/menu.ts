import type { Page, Route } from "@finance/shared/navigation/routes";
import type { Action, Company } from "@finance/shared/session/CompanySession";

/** Entrada do menu: o rótulo da tela e a permissão que a abre. A ordem é a do menu. */
type Entry = { page: Page; label: string; action: Action };

export const menu: Entry[] = [
  { page: "dashboard", label: "Painel", action: "reports.open" },
  { page: "payables", label: "Contas a pagar", action: "payables.open" },
  { page: "receivables", label: "Contas a receber", action: "receivables.open" },
  { page: "treasury", label: "Tesouraria", action: "treasury.open" },
  { page: "incomeStatement", label: "DRE", action: "reports.open" },
  { page: "cashFlow", label: "Fluxo de caixa", action: "reports.open" },
  { page: "parties", label: "Parceiros", action: "parties.open" },
  { page: "chart", label: "Plano de contas", action: "chart.open" },
  { page: "access", label: "Permissões", action: "admin.open" },
];

export function visibleMenu(company: Company): Entry[] {
  return menu.filter((entry) => company.actions.includes(entry.action));
}

/**
 * Uma rota sem permissão na empresa volta à primeira tela liberada, inclusive após revogação ou troca de empresa. `null`
 * quando nenhum módulo está liberado.
 */
export function allowedRoute(route: Route, company: Company): Route | null {
  const entries = visibleMenu(company);
  if (entries.some((entry) => entry.page === route.page)) return route;
  return entries.length ? { page: entries[0].page } : null;
}
