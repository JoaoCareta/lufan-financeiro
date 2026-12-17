import { urlPath, type ApiClient } from "@finance/shared/api/http";
import type { components } from "@finance/shared/api/schema";
import type { DirectoryKind } from "./domain/administration";

export type AuditPage = components["schemas"]["AuditPage"];

const administration = "administration";

export const administrationPaths = {
  directory: administration,
  people: (search: string) =>
    urlPath(administration, "people") + (search.trim() ? `?q=${encodeURIComponent(search.trim())}` : ""),
  person: (id: string) => urlPath(administration, "people", id),
  history: (before?: number) => urlPath(administration, "history") + (before === undefined ? "" : `?before=${before}`),
};

/**
 * Cria (POST com a chave de reenvio), altera (PUT com a revisão no corpo) ou exclui (DELETE com a revisão no endereço: um
 * proxy pode descartar o corpo de um DELETE).
 */
export function saveDirectoryEntry(
  api: ApiClient,
  command: { kind: DirectoryKind; mode: "create" | "edit" | "delete"; id: string; body?: object; revision?: number },
) {
  const { kind, mode, id, body, revision } = command;
  if (mode === "create") return api(urlPath(administration, kind), "POST", { ...body, id });
  const path = urlPath(administration, kind, id);
  if (mode === "delete") return api(`${path}?revision=${revision}`, "DELETE");
  return api(path, "PUT", body);
}
