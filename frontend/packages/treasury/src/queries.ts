import { urlPath } from "@finance/shared/api/http";

/** Todas as contas, com as inativas: é um cadastro pequeno, e vem de uma vez. */
export const FINANCIAL_ACCOUNTS_PATH = "treasury/accounts";

export const financialAccountPath = (id: string) => urlPath("treasury", "accounts", id);

/** O período do extrato, em dias civis. O que falta, o servidor escolhe. */
export type Period = { from?: string; until?: string };

export function statementPath(id: string, { from, until }: Period) {
  const query = new URLSearchParams({ ...(from && { from }), ...(until && { until }) }).toString();
  return urlPath("treasury", "accounts", id, "statement") + (query && "?" + query);
}

export const TRANSFERS_PATH = "treasury/transfers";

export const transferReversalPath = (id: string) => urlPath("treasury", "transfers", id, "reversal");
