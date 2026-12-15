import { useState } from "react";
import { loaded } from "@finance/shared/reads/useRead";
import { useDebounced, usePagedRead } from "@finance/shared/reads/usePagedRead";
import { useApi } from "@finance/shared/session/CompanySession";
import { administrationPaths } from "../api";
import type { PersonEntry } from "../domain/administration";

/** O limite da busca no servidor (`Search.MAX`). */
const SEARCH_MAX = 100;
const TOO_LONG = `Busque com até ${SEARCH_MAX} caracteres.`;

/**
 * A busca de pessoas, paginada por nome. Acima do limite do servidor, a tela recusa com o motivo dele e o campo marcado
 * (`refusal`), sem enviar o pedido nem dizer que ninguém foi encontrado; conta também a busca ainda à espera dos 300 ms,
 * para que ela nunca saia. `nobody` só vale com a lista sem busca já respondida: ao limpar uma busca sem resultado, a lista
 * na tela ainda é a dela, e a empresa não ficou sem ninguém.
 */
export function usePeopleSearch(refreshKey: number) {
  const [search, setSearch] = useState("");
  const query = useDebounced(search);
  const tooLong = [search, query].some((text) => text.trim().length > SEARCH_MAX);
  const list = usePagedRead<PersonEntry>(useApi(), tooLong ? null : administrationPaths.people(query), refreshKey);
  const refused = tooLong ? { items: [], refusal: TOO_LONG, nav: <p role="alert">{TOO_LONG}</p> } : {};
  const nobody = !query.trim() && loaded(list.value)?.items.length === 0;
  return { search, setSearch, nobody, list: { ...list, ...refused } };
}
