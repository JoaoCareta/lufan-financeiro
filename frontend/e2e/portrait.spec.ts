import { existsSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { dirname, resolve } from "node:path";
import { isDeepStrictEqual } from "node:util";
import { test, expect, type Page } from "@playwright/test";
import { menu } from "../packages/app/src/menu";
import { checkNotNull } from "../tests/support/checkNotNull";
import { ACCOUNTS, companyPicker, signIn } from "./demo";

type Screen = { headings: string[]; texts: string[]; buttons: string[]; columns: string[]; fields: string[] };
type Portrait = Record<string, { menu: string[]; pages: Record<string, Screen> }>;

const FILE = resolve("e2e/portrait/ui-portrait.json");

/**
 * Onde só há dados: linhas de tabela, itens de lista, opções, datas, contadores (`<data>`), mensagens de estado, a lista de
 * pessoas e o nome da pessoa aberta. Nada dentro deles entra no retrato. Todo o resto é texto da tela e entra inteiro, com os
 * números dele ("Use até 128 caracteres").
 */
const VALUES = "input, select, textarea, time, data, output";
const DATA_AREAS =
  "tbody, li, option, time, data, output, [role=status], [aria-live], .ua-person-list button, .ua-detail .ua-heading h3";

function structure(texts: string[]): string[] {
  const kept = texts.map((text) => text.replace(/\s+/g, " ").trim()).filter((text) => text);
  return [...new Set(kept)].sort((a, b) => a.localeCompare(b, "pt-BR"));
}

/** Lê a tela uma vez: textos da estrutura fora das áreas de dados, só do que está visível. */
async function readScreen(page: Page): Promise<Screen & { loading: boolean }> {
  const root = (await page.locator("main").count()) ? page.locator("main") : page.locator("body");
  const raw = await root.evaluate(
    (scope, [dataAreas, values]) => {
      const shown = (el: Element) => el.checkVisibility() && !el.closest(dataAreas);
      const text = (el: Element) => {
        const copy = el.cloneNode(true) as Element;
        copy.querySelectorAll(values).forEach((child) => child.remove());
        return copy.textContent ?? "";
      };
      const name = (el: Element) => {
        const aria = el.getAttribute("aria-label");
        if (aria) return aria;
        const labels = (el as HTMLInputElement).labels;
        if (labels?.length) return text(labels[0]);
        return el instanceof HTMLButtonElement || el.getAttribute("role") === "button" ? text(el) : "";
      };
      const all = (selector: string, read: (el: Element) => string) =>
        Array.from(scope.querySelectorAll(selector)).filter(shown).map(read);
      return {
        headings: all("h1, h2, h3, h4, h5, h6, [role=heading]", text),
        texts: all("p, a, dt, legend, summary", text),
        buttons: all("button, [role=button]", name),
        columns: all("thead th, [role=columnheader]", text),
        fields: all("input:not([type=hidden]), select, textarea", name),
        loading: /Consultando|Carregando/.test((scope as HTMLElement).innerText),
      };
    },
    [DATA_AREAS, VALUES] as const,
  );
  return {
    headings: structure(raw.headings),
    texts: structure(raw.texts),
    buttons: structure(raw.buttons),
    columns: structure(raw.columns),
    fields: structure(raw.fields),
    loading: raw.loading,
  };
}

/** Espera a tela terminar de consultar e ficar igual em duas leituras seguidas, com 400 ms entre elas. */
async function stableScreen(page: Page): Promise<Screen> {
  let previous: Screen | undefined;
  let screen: Screen | undefined;
  await expect(async () => {
    const { loading, ...current } = await readScreen(page);
    const before = previous;
    previous = loading ? undefined : current;
    expect(loading).toBe(false);
    expect(current).toEqual(before);
    screen = current;
  }).toPass({ intervals: [400], timeout: 20_000 });
  return checkNotNull(screen, "leitura da tela");
}

test("retrato das telas por perfil", { tag: "@sozinho" }, async ({ browser }) => {
  test.setTimeout(600_000);
  const portrait: Portrait = {};
  for (const profile of Object.values(ACCOUNTS)) {
    const context = await browser.newContext({ baseURL: test.info().project.use.baseURL });
    const page = await context.newPage();
    await signIn(page, profile);
    const nav = page.getByRole("navigation", { name: "Menu principal" });
    await expect(page.getByRole("main")).toBeVisible();
    await expect(page.getByRole("heading", { name: "Carregando…" })).toHaveCount(0);
    // Com mais de uma empresa, a tela pergunta qual: a primeira opção é o convite para escolher.
    const picker = companyPicker(page);
    if (await picker.count()) await picker.selectOption({ index: 1 });
    const pages: Record<string, Screen> = {};
    const labels = (await nav.count()) ? await nav.getByRole("button").allInnerTexts() : [];
    // Sem menu, o retrato é o da tela que explica a falta de acesso.
    if (labels.length === 0) pages.inicial = await stableScreen(page);
    for (const label of labels) {
      const entry = checkNotNull(
        menu.find((item) => item.label === label.trim()),
        "item do menu",
      );
      const item = nav.getByRole("button", { name: entry.label, exact: true });
      await item.click();
      await expect(item).toHaveAttribute("aria-current", "page");
      pages[entry.page] = await stableScreen(page);
    }
    portrait[profile] = { menu: structure(labels), pages };
    await context.close();
  }

  const recorded: unknown = existsSync(FILE) ? JSON.parse(readFileSync(FILE, "utf8")) : undefined;
  // O verify.ps1 -Stage Portraits -Update pede o retrato atual por cima do comitado; a revisão fica com a diferença no git.
  if (
    recorded === undefined ||
    (process.env.FINANCE_PORTRAIT_UPDATE === "true" && !isDeepStrictEqual(recorded, portrait))
  ) {
    mkdirSync(dirname(FILE), { recursive: true });
    writeFileSync(FILE, JSON.stringify(portrait, null, 2) + "\n");
    if (recorded !== undefined) return;
    throw new Error("Retrato gravado em " + FILE + ". Revise o arquivo (só estrutura, nenhum dado) e rode de novo.");
  }
  expect(
    portrait,
    "O texto de uma tela mudou. Se foi de propósito, rode ./scripts/verify.ps1 -Stage Portraits -Update e confira a diferença no git",
  ).toEqual(recorded);
});
