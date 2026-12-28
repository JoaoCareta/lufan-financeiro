import type { ReactElement } from "react";
import { render } from "@testing-library/react";
import { vi } from "vitest";
import type { ApiClient } from "../../packages/shared/src/api/http";
import {
  CompanySessionContext,
  type Action,
  type CompanySession,
} from "../../packages/shared/src/session/CompanySession";

type Options = {
  api: ApiClient | ((path: string, method?: string, body?: unknown, signal?: AbortSignal) => Promise<unknown>);
  actions?: Action[];
  timeZone?: string;
  accountId?: string;
  companyId?: string;
};

/** Renderiza uma tela de contexto dentro de uma empresa, com a navegação e o aviso espionados. */
export function renderWithCompany(ui: ReactElement, options: Options) {
  const navigate = vi.fn();
  const notify = vi.fn();
  const session: CompanySession = {
    company: {
      id: options.companyId ?? "company",
      name: "Matriz",
      groupName: "Grupo",
      timeZone: options.timeZone ?? "America/Sao_Paulo",
      actions: options.actions ?? [],
    },
    accountId: options.accountId ?? "account",
    api: options.api as ApiClient,
    navigate,
    notify,
  };
  const wrap = (node: ReactElement) => (
    <CompanySessionContext.Provider value={session}>{node}</CompanySessionContext.Provider>
  );
  const view = render(wrap(ui));
  return { ...view, navigate, notify, rerender: (next: ReactElement) => view.rerender(wrap(next)) };
}
