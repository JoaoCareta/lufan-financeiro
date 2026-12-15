import React, { useEffect, useState } from "react";
import type { ApiClient } from "../api/http";
import { useRead } from "./useRead";

/** Página de uma lista do servidor, em ordem de nome: até 100 itens; `next` pede a seguinte e é nulo na última. */
export type Page<T> = { items: T[]; next: string | null };

function withCursor(path: string, cursor: string | undefined) {
  if (cursor === undefined) return path;
  const separator = path.includes("?") ? "&" : "?";
  return path + separator + "after=" + encodeURIComponent(cursor);
}

/** Navegação entre páginas: a pilha de cursores volta às páginas anteriores. */
function PageNav({
  cursors,
  next,
  go,
}: Readonly<{ cursors: string[]; next: string | null; go: (cursors: string[]) => void }>) {
  return (
    <div className="row">
      {cursors.length > 0 && (
        <button type="button" onClick={() => go(cursors.slice(0, -1))}>
          Anteriores
        </button>
      )}
      {next !== null && (
        <button type="button" onClick={() => go([...cursors, next])}>
          Próximos
        </button>
      )}
    </div>
  );
}

const refusedPage: Page<never> = { items: [], next: null };

/** Filtro recusado pelo servidor: a lista fica vazia com o motivo, e o resto da tela continua de pé. */
function shownPage<T>(read: { value: Page<T> | "error" | null; refusal: string | null }, shown: Page<T> | null) {
  if (read.refusal !== null) return refusedPage;
  return read.value ?? shown;
}

const isPage = <T,>(value: Page<T> | "error" | null): value is Page<T> => value !== null && value !== "error";

/** Lê uma lista paginada por cursor. A pilha de cursores permite voltar às páginas anteriores. */
export function usePagedRead<T>(api: ApiClient, path: string | null, refreshKey = 0) {
  const [state, setState] = useState<{ path: string | null; cursors: string[] }>({ path, cursors: [] });
  // Outra lista (filtro novo) começa da primeira página.
  const cursors = state.path === path ? state.cursors : [];
  const read = useRead<Page<T>>(api, path === null ? null : withCursor(path, cursors.at(-1)), refreshKey);
  // Filtro ou página nova mantém a última página na tela até a resposta: o campo digitado não some.
  const [shown, setShown] = useState<Page<T> | null>(null);
  if (isPage(read.value) && read.value !== shown) setShown(read.value);
  const value = shownPage(read, path === null ? null : shown);
  const page = isPage(value) ? value : null;
  const nav = (
    <>
      {read.refusal !== null && <p role="alert">{read.refusal}</p>}
      <PageNav cursors={cursors} next={page?.next ?? null} go={(next) => setState({ path, cursors: next })} />
    </>
  );
  return { ...read, items: page ? page.items : (value as null | "error"), nav };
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
