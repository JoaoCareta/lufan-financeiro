import { createContext, useContext } from "react";
import type { ApiClient } from "../api/http";
import type { components } from "../api/schema";
import { COMMAND_PREFIX } from "../commands/useIdempotentCommand";
import type { Navigate } from "../navigation/routes";

/**
 * Permissão anunciada pela empresa, conferida pelo servidor em cada pedido; a tela só esconde o que não será aceito. O tipo
 * vem do `docs/openapi.json`.
 */
export type Action = components["schemas"]["PermissionKey"];

/** Empresa em que a pessoa trabalha, com tudo o que vale para ela ali, inclusive os campos protegidos. */
export type Company = components["schemas"]["WorkCompany"];

export type CompanySession = {
  company: Company;
  accountId: string;
  /** Cliente já prefixado com a empresa. */
  api: ApiClient;
  navigate: Navigate;
  /** Mostra um aviso nesta empresa. Ele sobrevive à troca de tela: fica até ser fechado ou até o seguinte. */
  notify: (text: string) => void;
};

export const CompanySessionContext = createContext<CompanySession | null>(null);

export function useCompanySession(): CompanySession {
  const session = useContext(CompanySessionContext);
  if (!session) throw new Error("Tela fora de uma empresa");
  return session;
}

export function useApi(): ApiClient {
  return useCompanySession().api;
}

export function usePermission(action: Action): boolean {
  return useCompanySession().company.actions.includes(action);
}

/** Fuso da empresa para datas e para o calendário. */
export function useTimeZone(): string {
  return useCompanySession().company.timeZone;
}

/** Chave de armazenamento de um comando, isolada por pessoa e empresa; sair da conta a apaga. */
export function useCommandKey(command: string): string {
  const { accountId, company } = useCompanySession();
  return COMMAND_PREFIX + JSON.stringify([accountId, company.id, command]);
}
