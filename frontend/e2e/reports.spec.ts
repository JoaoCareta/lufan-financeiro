import { expect, test, type Page } from "@playwright/test";
import { ACCOUNTS, signIn } from "./demo";

test.use({ contextOptions: { reducedMotion: "reduce" } });

const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
const statement = (page: Page, regime: string) => page.getByRole("region", { name: "DRE por " + regime });
/** O texto de cada linha da tabela, sem o cabeçalho. */
const lines = async (page: Page, regime: string) =>
  (await statement(page, regime).getByRole("row").allInnerTexts())
    .slice(1)
    .map((text) => text.replace(/\s+/g, " ").trim());

/** Os títulos da demonstração são de novembro e dezembro de 2026. As outras jornadas não lançam nada em novembro. */
test("confere o DRE de um mês por competência e por caixa, abre um grupo e lê por que um ano foi recusado", async ({
  page,
}) => {
  await signIn(page, ACCOUNTS.viewer);
  await button(page, "DRE").click();
  await expect(button(page, "Competência")).toHaveAttribute("aria-pressed", "true");
  await page.getByLabel("Ver por").selectOption("Mês");
  await page.getByLabel("Mês", { exact: true }).fill("2026-11");
  await button(page, "Mostrar período").click();
  await expect(page.getByRole("heading", { name: "DRE por competência em 11/2026" })).toBeVisible();
  // Conta o que foi lançado em novembro, pago ou não: a venda em três parcelas entra inteira, e o título cancelado, não.
  expect(await lines(page, "competência")).toEqual([
    "Receitas R$ 900,00",
    "Receita operacional R$ 900,00",
    "Despesas R$ 370,00",
    "Despesas fixas R$ 120,00",
    "Despesas variáveis R$ 250,00",
    "Resultado R$ 530,00",
  ]);
  await button(page, "Receita operacional").click();
  expect((await lines(page, "competência")).slice(1, 4)).toEqual([
    "Receita operacional R$ 900,00",
    "1.01 Vendas R$ 100,00",
    "1.02 Serviços R$ 800,00",
  ]);

  // Por caixa, só o que se moveu em novembro: o serviço recebido e a parte paga do frete de dezembro.
  await button(page, "Caixa").click();
  await expect(page.getByRole("heading", { name: "DRE por caixa em 11/2026" })).toBeVisible();
  expect(await lines(page, "caixa")).toEqual([
    "Receitas R$ 800,00",
    "Receita operacional R$ 800,00",
    "1.02 Serviços R$ 800,00",
    "Despesas R$ 150,00",
    "Despesas variáveis R$ 150,00",
    "Resultado R$ 650,00",
  ]);
  await page.reload();
  await expect(page.getByRole("heading", { name: "DRE por caixa em 11/2026" })).toBeVisible();

  await page.getByLabel("Ver por").selectOption("Ano");
  await page.getByLabel("Ano", { exact: true }).fill("1999");
  await button(page, "Mostrar período").click();
  await expect(page.getByRole("alert")).toHaveText("Informe um período entre 2000 e 2100.");
  await expect(page.getByRole("table")).toHaveCount(0);
});

test("no celular, o DRE do ano rola na própria caixa, com o nome da conta à vista", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 });
  await signIn(page, ACCOUNTS.viewer, "/?page=incomeStatement&period=2026");
  const box = statement(page, "competência");
  const name = box.getByRole("rowheader", { name: "Resultado" });
  const total = box.getByRole("columnheader", { name: "Total" });
  await expect(total).not.toBeInViewport();
  await box.evaluate((el) => el.scrollTo({ left: el.scrollWidth }));
  // Inteiros, a menos da fração de pixel que a rolagem arredonda.
  await expect(total).toBeInViewport({ ratio: 0.99 });
  await expect(name).toBeInViewport({ ratio: 0.99 });
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(375);
});
