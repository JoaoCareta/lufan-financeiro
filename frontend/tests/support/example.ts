import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { checkNotNull } from "./checkNotNull";

const EXAMPLE = resolve(import.meta.dirname, "../../../docs/qa/fase-2-exemplo.md");

const cellsOf = (row: string) =>
  row
    .replaceAll("*", "")
    .split("|")
    .slice(1, -1)
    .map((cell) => cell.trim());

/** As linhas de cada tabela da seção de título [title] do exemplo conferido à mão, cada uma com as suas células. */
export function exampleTables(title: string): string[][][] {
  const [, after] = readFileSync(EXAMPLE, "utf8").split(`. ${title}`);
  const [section] = checkNotNull(after, title).split(/\r?\n## /);
  const tables = section.match(/(?:^\|.*(?:\r?\n|$))+/gm) ?? [];
  // As duas primeiras linhas são o cabeçalho e o traço embaixo dele.
  return tables.map((table) => table.trim().split(/\r?\n/).slice(2).map(cellsOf));
}

/** A primeira tabela da seção. */
export const exampleRows = (title: string) => checkNotNull(exampleTables(title)[0], title);
