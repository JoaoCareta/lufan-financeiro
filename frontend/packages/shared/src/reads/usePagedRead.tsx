import React, { useEffect, useState } from "react";
import type { ApiClient } from "../api/http";
import { takeLostFocus } from "../ui/takeLostFocus";
import { useRead } from "./useRead";

/** Página de uma lista do servidor, na ordem dele: até 100 itens; `next` pede a seguinte e é nulo na última. */
export type Page<T> = { items: T[]; next: string | null };

function withCursor(path: string, cursor: string | undefined) {
  if (cursor === undefined) return path;
  const separator = path.includes("?") ? "&" : "?";
  return path + separator + "after=" + encodeURIComponent(cursor);
}

/** A última resposta, com os itens das páginas anteriores a ela. */
type Shown<T, P> = { page: P; items: T[] };

/** O que vem abaixo da lista: o botão que pede a página seguinte, ele de novo quando ela falha ou o fim. */
type Rest = "more" | "failed" | "end" | null;

/** O que fica na tela: nada na recusa, as páginas que já estavam nela quando a seguinte falha ou a última resposta. */
function visible<T, P extends Page<T>>(
  result: { failed: boolean; refusal: string | null },
  grown: boolean,
  last: Shown<T, P> | null,
) {
  if (result.refusal !== null) return { items: [] as T[], page: null, rest: null };
  if (result.failed && !grown) return { items: "error" as const, page: null, rest: null };
  if (!last) return { items: null, page: null, rest: null };
  if (result.failed) return { ...last, rest: "failed" as const };
  if (last.page.next) return { ...last, rest: "more" as const };
  return { ...last, rest: grown ? ("end" as const) : null };
}

/** Sem rolar: as linhas novas entram onde o botão estava, e o fim fica abaixo delas. */
const takeFocusInPlace = (end: HTMLElement | null) => takeLostFocus(end, { preventScroll: true });

type NavProps = {
  /** A lista recomeçou sozinha, e a primeira página nova já está na tela. */
  restarted: boolean;
  refusal: string | null;
  rest: Rest;
  loading: boolean;
  more: () => void;
};

function ListNav({ restarted, refusal, rest, loading, more }: Readonly<NavProps>) {
  const problem = rest === "failed" ? "Não foi possível mostrar mais. Tente de novo." : refusal;
  return (
    <>
      {/* Fica na tela também calada: o leitor de tela só anuncia o que muda numa região que já estava lá. */}
      <p aria-live="polite" tabIndex={-1} ref={restarted ? takeFocusInPlace : null}>
        {restarted && "A lista mudou e recomeçou do início."}
      </p>
      {problem && (
        <p role="alert" className="field-refusal">
          {problem}
        </p>
      )}
      {(rest === "more" || rest === "failed") && (
        // Continua no lugar durante a leitura, para não levar o foco; até a resposta, o clique não pede nada.
        <button type="button" aria-disabled={loading} onClick={() => !loading && more()}>
          Mostrar mais
        </button>
      )}
      {rest === "end" && (
        <p tabIndex={-1} ref={takeFocusInPlace}>
          Fim da lista.
        </p>
      )}
    </>
  );
}

/** Se a página recebida continua as anteriores: [items] são todos, até os dela. */
type Fits<T, P> = (items: T[], page: P) => boolean;

/** Os itens de todas as páginas, com os da recebida no lugar dos que mudaram para ela; nulo quando ela não continua as outras. */
function joined<T extends { id: string }, P extends Page<T>>(before: T[], page: P, fits?: Fits<T, P>) {
  const read = new Set(page.items.map(({ id }) => id));
  const items = [...before.filter(({ id }) => !read.has(id)), ...page.items];
  return before.length === 0 || !fits || fits(items, page) ? items : null;
}

/** A última resposta que serviu, com os itens que [join] dá a ela. A que não serve pede o recomeço, e a de antes continua. */
function useShown<T, P>(answer: P | null, join: (page: P) => T[] | null, restart: () => void) {
  const [last, setLast] = useState<Shown<T, P> | null>(null);
  if (answer && answer !== last?.page) {
    const items = join(answer);
    if (items) setLast({ page: answer, items });
    else restart();
  }
  return last;
}

/** A página que se pede da lista [list], e o que já veio antes dela. */
function useCursor<T>(list: string) {
  const first = { list, before: [] as T[], cursor: undefined as string | undefined, restarted: false };
  const [asked, setAsked] = useState(first);
  // Senão, voltar a um filtro anterior continuaria da última página que ele mostrou.
  if (asked.list !== list) setAsked(first);
  const { before, cursor, restarted } = asked.list === list ? asked : first;
  const ask = (read: T[], next: string | null) => setAsked({ ...first, before: read, cursor: next ?? undefined });
  // A primeira página não tem cursor: recusada, ela mostra o motivo, e a lista não recomeça sem fim.
  const restart = () => {
    if (cursor !== undefined) setAsked({ ...first, restarted: true });
  };
  return { before, cursor, restarted, ask, restart };
}

/**
 * Lê uma lista paginada por cursor, que cresce por "Mostrar mais". Filtro novo, ou um comando confirmado ([refreshKey]),
 * começa da primeira página. Enquanto uma resposta não chega ([loading]), a lista anterior continua na tela: o campo digitado
 * não some. O filtro que o servidor recusa deixa a lista vazia, com o motivo ([refusal]) no [nav]; a página seguinte que ele
 * recusa, ou que não continua as anteriores ([fits]), faz a lista recomeçar da primeira, e o [nav] diz isso. O registro que
 * mudou de página entre uma leitura e outra aparece uma vez, como veio na última. [page] é a última página recebida, com o que
 * ela traz além dos itens; é nula quando não há nenhuma, ou quando a lista foi recusada ou falhou.
 */
export function usePagedRead<T extends { id: string }, P extends Page<T> = Page<T>>(
  api: ApiClient,
  path: string | null,
  refreshKey = 0,
  fits?: Fits<T, P>,
) {
  const list = path + "#" + refreshKey;
  const { before, cursor, restarted, ask, restart } = useCursor<T>(list);
  const { value, refusal, reload } = useRead<P>(api, path && withCursor(path, cursor), refreshKey);
  const failed = value === "error";
  const last = useShown<T, P>(failed ? null : value, (page) => joined(before, page, fits), restart);
  if (refusal !== null) restart();
  const loading = path !== null && value === null;
  const { items, page, rest } = visible({ failed, refusal }, before.length > 0, path === null ? null : last);
  const follow = () => last && ask(last.items, last.page.next);
  const nav = (
    <ListNav
      restarted={restarted && !loading && page !== null}
      refusal={refusal}
      rest={rest}
      loading={loading}
      more={failed ? reload : follow}
    />
  );
  return { items, page, more: rest === "more", loading, refusal, reload, nav };
}

/** O valor só muda depois de [ms] sem novas mudanças: a busca digitada não consulta a cada tecla. */
export function useDebounced<T>(value: T, ms = 300): T {
  const [settled, setSettled] = useState(value);
  useEffect(() => {
    const timer = window.setTimeout(() => setSettled(value), ms);
    return () => window.clearTimeout(timer);
  }, [value, ms]);
  return settled;
}
