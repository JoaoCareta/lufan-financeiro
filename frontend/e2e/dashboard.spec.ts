import { expect, test, type Page } from "@playwright/test";
import { ACCOUNTS, signIn } from "./demo";
import { cutValues } from "./cutValues";
import { useWideFont } from "./wideFont";

test.use({ contextOptions: { reducedMotion: "reduce" } });

const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
const block = (page: Page, name: string) => page.getByRole("region", { name, exact: true });
/** Os números do alto do painel, cada um com o seu nome. */
const figures = async (page: Page) => {
  const main = page.getByRole("main");
  const names = await main.getByRole("term").allInnerTexts();
  const values = await main.getByRole("definition").allInnerTexts();
  return Object.fromEntries(names.map((name, at) => [name, values[at].replace(/\s+/g, " ")]));
};

/** O serviço recebido e a parte paga do frete são os únicos movimentos de novembro na demonstração. */
test("o painel é a primeira tela: confere um mês que acabou, abre o endereço dele e lê por que outro foi recusado", async ({
  page,
}) => {
  await signIn(page, ACCOUNTS.viewer);
  await expect(page.getByRole("heading", { level: 1, name: "Painel" })).toBeVisible();
  await expect(button(page, "Painel")).toHaveAttribute("aria-current", "page");
  const month = page.getByLabel("Mês", { exact: true });
  await month.fill("2026-11");
  await button(page, "Mostrar mês").click();
  await expect(page.getByRole("heading", { name: "Painel de 11/2026" })).toBeVisible();
  expect(await figures(page)).toMatchObject({ Recebido: "R$ 800,00", Pago: "R$ 150,00", Resultado: "R$ 650,00" });
  await expect(page.getByRole("img", { name: /^Gráfico do recebido e do pago/ })).toBeVisible();
  const lastMonth = block(page, "Recebido e pago em cada mês").getByRole("row").last();
  await expect(lastMonth.locator("th, td")).toHaveText(["11/2026", "800,00", "150,00", "650,00"]);
  await expect(block(page, "Receitas por grupo").getByRole("row").last()).toContainText(/Receita operacional.*800,00/);
  await expect(block(page, "Despesas por grupo").getByRole("row").last()).toContainText(/Despesas variáveis.*150,00/);
  await page.reload();
  await expect(page.getByRole("heading", { name: "Painel de 11/2026" })).toBeVisible();

  await month.fill("1999-01");
  await button(page, "Mostrar mês").click();
  await expect(page.getByRole("alert")).toHaveText("Informe um período entre 2000 e 2100.");
  await expect(page.getByRole("table")).toHaveCount(0);
});

test("quem não vê os saldos não encontra o bloco deles no painel, e o resto está lá", async ({ page }) => {
  await signIn(page, ACCOUNTS.clerk, "/?page=dashboard&month=2026-11");
  await expect(block(page, "Clientes que mais pagaram")).toBeVisible();
  await expect(page.getByRole("heading", { name: "Saldo das contas hoje" })).toHaveCount(0);
});

for (const [reader, width, letter] of [
  ["no celular", 375, "16px"],
  ["com a letra em dobro na tela mais estreita", 320, "32px"],
] as const)
  test(`${reader}, o painel cabe na largura, e nenhum valor grande das tabelas para cortado`, async ({ page }) => {
    await page.setViewportSize({ width, height: 812 });
    await page.route("**/reports/dashboard?*", async (route) => {
      const response = await route.fetch();
      await route.fulfill({ response, body: (await response.text()).replace(/"-?\d+\.\d{2}"/g, '"-1234567.89"') });
    });
    await signIn(page, ACCOUNTS.viewer, "/?page=dashboard&month=2026-11");
    await expect(page.getByText("-R$ 1.234.567,89").first()).toBeVisible();
    await page.evaluate((size) => document.documentElement.style.setProperty("font-size", size), letter);
    await useWideFont(page);
    const tables = await page.locator(".table-scroll").all();
    expect(tables.length).toBeGreaterThan(3);
    for (const table of tables)
      for (const left of [0, 61, 130, 100_000]) {
        await table.evaluate((el, x) => el.scrollTo({ left: x }), left);
        await expect(async () => expect(await cutValues(table)).toEqual([])).toPass({ timeout: 5_000 });
      }
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
  });
