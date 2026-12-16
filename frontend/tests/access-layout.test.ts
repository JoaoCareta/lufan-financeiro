import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { expect, test } from "vitest";

const css = readFileSync(resolve(__dirname, "../packages/access/src/administration.css"), "utf8").replace(/\s+/g, " ");

test("o nome longo sem espaço quebra dentro do cartão e do formulário, sem esticar a página", () => {
  expect(css).toContain(".ua-card, .ua-form { min-width: 0; overflow-wrap: anywhere;");
});

test("no histórico, a data não quebra da hora e as sete colunas não se espremem", () => {
  expect(css).toContain(".ua-history { min-width: 64rem; }");
  expect(css).toContain(".ua-history td:first-child { white-space: nowrap; }");
});

test("o formulário tem a largura das outras telas", () => {
  expect(/\.ua-form \{[^}]*max-width/.test(css)).toBe(false);
});

test("a lista Pessoas tem coluna larga: palavra curta nunca parte", () => {
  expect(css).toContain(".ua-person-list { grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); }");
});
