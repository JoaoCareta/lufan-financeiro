import { expect, test, type Locator } from "@playwright/test";
import { checkNotNull } from "../tests/support/checkNotNull";
import { openAdministration, openParties } from "./demo";

test.use({ contextOptions: { reducedMotion: "reduce" } });

async function verticalGap(above: Locator, below: Locator) {
  await expect(above).toBeVisible();
  await expect(below).toBeVisible();
  const first = checkNotNull(await above.boundingBox(), "caixa de cima");
  const next = checkNotNull(await below.boundingBox(), "caixa de baixo");
  return Math.round(next.y - (first.y + first.height));
}

test("as telas de acesso separam o título do conteúdo e cabem no celular", async ({ page }) => {
  await openAdministration(page);
  const button = (name: string) => page.getByRole("button", { name, exact: true });
  const heading = page.locator(".ua-heading").first();
  const screens = [
    { open: "Permissões", content: page.locator(".ua-directory") },
    { open: "Gerenciar perfis", content: page.locator(".ua-cards") },
    { open: "Histórico de acessos", content: page.locator(".table-scroll") },
  ];
  for (const { open, content } of screens) {
    // As duas outras telas abrem pela de pessoas, que o item do menu reabre.
    await button("Permissões").click();
    if (open !== "Permissões") await button(open).click();
    for (const width of [1440, 375]) {
      await page.setViewportSize({ width, height: 800 });
      expect(await verticalGap(heading, content), open).toBeGreaterThanOrEqual(16);
      expect(await page.evaluate(() => document.documentElement.scrollWidth), open).toBeLessThanOrEqual(width);
    }
  }
});

/** A primeira parcela da "Venda parcelada", da demonstração. */
const RECORD = "?page=receivables&titleId=00000000-0000-4000-8000-000000000503";

test("as telas de cadastro separam o título do conteúdo e cabem no celular, com os campos na largura toda", async ({
  page,
}) => {
  await openParties(page);
  const title = page.getByRole("heading", { level: 1 });
  const main = page.getByRole("main");
  const screens = [
    { address: "?page=parties", content: main.getByRole("button", { name: "Cadastrar parceiro" }) },
    { address: "?page=chart", content: main.getByRole("button", { name: "Cadastrar grupo" }) },
    { address: "?page=chart&form=group", content: main.locator(".entry-form") },
    { address: "?page=chart&form=account", content: main.locator(".entry-form") },
    { address: "?page=payables", content: main.getByRole("button", { name: "Lançar conta a pagar" }) },
    { address: "?page=receivables&form=title", content: main.locator(".entry-form") },
    { address: RECORD, content: main.getByRole("link", { name: "Voltar à lista" }) },
    { address: RECORD + "&form=settlement", content: main.locator(".entry-form") },
    { address: "?page=treasury", content: main.getByRole("button", { name: "Transferir" }) },
    { address: "?page=treasury&form=account", content: main.locator(".entry-form") },
    { address: "?page=treasury&form=transfer", content: main.locator(".entry-form") },
    {
      address: "?page=treasury&accountId=00000000-0000-4000-8000-000000000401",
      content: main.getByRole("link", { name: "Voltar às contas" }),
    },
    { address: "?page=dashboard", content: main.getByRole("search") },
    { address: "?page=incomeStatement", content: main.getByRole("group", { name: "Regime" }) },
    { address: "?page=cashFlow", content: main.getByRole("search") },
    { address: "?page=parties&editing=true", content: main.locator(".entry-form") },
  ];
  for (const { address, content } of screens) {
    await page.goto("/" + address);
    for (const width of [1440, 375]) {
      await page.setViewportSize({ width, height: 800 });
      expect(await verticalGap(title, content), address).toBeGreaterThanOrEqual(16);
      expect(await page.evaluate(() => document.documentElement.scrollWidth), address).toBeLessThanOrEqual(width);
    }
  }
  const name = checkNotNull(await page.getByLabel("Nome").boundingBox(), "campo do nome");
  const card = checkNotNull(await main.locator(".entry-form").boundingBox(), "cartão do formulário");
  expect(name.width).toBeGreaterThan(card.width * 0.85);
});

test("o estilo da tela vem depois do comum: sob o mouse, a pessoa escolhida mantém a cor, e o botão principal, o destaque", async ({
  page,
}) => {
  await openAdministration(page);
  const look = (target: Locator) =>
    target.evaluate((el) => {
      const { color, backgroundColor, borderColor } = getComputedStyle(el);
      return { over: el.matches(":hover"), color, backgroundColor, borderColor };
    });
  const chosen = page.locator('.ua-person-list button[aria-pressed="true"]');
  const { over, ...resting } = await look(chosen);
  expect(over).toBe(false);
  await chosen.hover();
  expect(await look(chosen)).toEqual({ over: true, ...resting });
  const main = page.getByRole("button", { name: "Cadastrar pessoa", exact: true });
  const { color } = await look(main);
  await main.hover();
  const lighter = "rgb(255, 218, 77)";
  expect(await look(main)).toEqual({ over: true, color, backgroundColor: lighter, borderColor: lighter });
  // Vale para a folha de qualquer contexto: a primeira regra da página é a do `base.css`, o único que abre com `:root`.
  const first = await page.evaluate(() => document.styleSheets[0].cssRules[0].cssText);
  expect(first).toMatch(/^:root/);
});
