import { urlPath } from "@finance/shared/api/http";
import type { PartyFilter } from "./domain/party";

/** A lista, só com os filtros preenchidos. */
export function partyListPath(filter: PartyFilter): string {
  const chosen = Object.entries(filter)
    .map(([name, value]) => [name, value.trim()])
    .filter(([, value]) => value !== "");
  return chosen.length > 0 ? "parties?" + new URLSearchParams(chosen).toString() : "parties";
}

export const partyPath = (id: string) => urlPath("parties", id);
