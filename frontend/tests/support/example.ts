import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { checkNotNull } from "./checkNotNull";

const EXAMPLE = resolve(import.meta.dirname, "../../../docs/qa/fase-2-exemplo.md");

/** As linhas da primeira tabela da seção de título [title] do exemplo conferido à mão, cada uma com as suas células. */
export function exampleRows(title: string): string[][] {
  const [, after] = readFileSync(EXAMPLE, "utf8").split(`. ${title}`);
  const lines = checkNotNull(after, title)
    .slice(after.indexOf("|"))
    .split(/\r?\n(?!\|)/)[0]
    .split(/\r?\n/);
  return lines.slice(2).map((text) =>
    text
      .replaceAll("*", "")
      .split("|")
      .slice(1, -1)
      .map((cell) => cell.trim()),
  );
}
