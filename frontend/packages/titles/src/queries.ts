import { urlPath } from "@finance/shared/api/http";
import { filterQuery, kinds, type TitleFilter, type TitleKind } from "./domain/title";

export const titlesPath = (kind: TitleKind) => kinds[kind].page;

/** A lista, só com os filtros preenchidos. */
export function titleListPath(kind: TitleKind, filter: TitleFilter) {
  const query = filterQuery(filter);
  return titlesPath(kind) + (query && "?" + query);
}

export const titlePath = (kind: TitleKind, id: string) => urlPath(titlesPath(kind), id);
export const cancellationPath = (kind: TitleKind, id: string) => urlPath(titlesPath(kind), id, "cancellation");
export const settlementsPath = (kind: TitleKind, id: string) => urlPath(titlesPath(kind), id, "settlements");
export const settlementReversalPath = (kind: TitleKind, id: string, settlement: string) =>
  urlPath(titlesPath(kind), id, "settlements", settlement, "reversal");
