import { useDebounced, usePagedRead } from "@finance/shared/reads/usePagedRead";
import { useApi, usePermission } from "@finance/shared/session/CompanySession";
import type { Party, PartyRole } from "../domain/party";
import { partyListPath } from "../queries";

type PartyOptions = {
  /** `null` enquanto nenhuma resposta chegou, quando a leitura falha ou é recusada e para quem não consulta Parceiros. */
  options: { value: string; label: string }[] | null;
  /** Há parceiros além destes: só a busca os alcança. */
  more: boolean;
  failed: boolean;
  /** Na falha, o motivo que o servidor deu, como a busca longa demais. Sem ele, vale tentar de novo. */
  refusal: string | null;
  reload: () => void;
};

/**
 * Até 100 parceiros ativos de cada papel, juntos e sem repetir, em ordem alfabética, para outra tela escolher um. Durante a
 * busca, as opções anteriores ficam até a resposta. Para um filtro ([all]), também os inativos, marcados: o que já se gravou com
 * eles continua lá.
 */
export function usePartyOptions(roles: readonly [PartyRole, PartyRole?], search: string, all = false): PartyOptions {
  const api = useApi();
  const opens = usePermission("parties.open");
  const asked = useDebounced(search);
  const path = (role?: PartyRole) =>
    opens && role ? partyListPath({ search: asked, role, active: all ? "" : "true" }) : null;
  const first = usePagedRead<Party>(api, path(roles[0]));
  const second = usePagedRead<Party>(api, path(roles[1]));
  const lists = roles[1] ? [first, second] : [first];
  const refusal = lists.find((list) => list.refusal !== null)?.refusal ?? null;
  // A leitura recusada vem com a lista vazia, que não quer dizer que ninguém foi encontrado.
  const read = lists.flatMap(({ items }) => (Array.isArray(items) && refusal === null ? [items] : []));
  const names = new Map(read.flat().map(({ id, name, active }) => [id, name + (active ? "" : " (inativo)")]));
  const options = [...names]
    .map(([value, label]) => ({ value, label }))
    .sort((a, b) => a.label.localeCompare(b.label, "pt-BR"));
  return {
    options: read.length === lists.length ? options : null,
    more: lists.some(({ more }) => more),
    failed: refusal !== null || lists.some(({ items }) => items === "error"),
    refusal,
    reload: () => lists.forEach((list) => list.reload()),
  };
}
