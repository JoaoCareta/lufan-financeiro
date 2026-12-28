import { urlPath } from "@finance/shared/api/http";

/** O plano inteiro, com os inativos: é um cadastro pequeno, e vem de uma vez. */
export const CHART_PATH = "chart";

export const chartGroupPath = (id: string) => urlPath(CHART_PATH, "groups", id);

export const chartAccountPath = (id: string) => urlPath(CHART_PATH, "accounts", id);
