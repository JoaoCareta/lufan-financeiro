import { expect, test, type Locator } from "@playwright/test";
import { exampleRows } from "../tests/support/example";
import { ACCOUNTS, signIn } from "./demo";
import { recordExample } from "./exampleQuarter";

/** O texto de cada célula de cada linha, sem o cabeçalho. */
const cells = async (table: Locator) => {
  const rows = await table.locator("tbody tr").all();
  return Promise.all(
    rows.map(async (row) =>
      (await row.locator("th, td").allInnerTexts()).map((text) => text.replace(/\s+/g, " ").trim()),
    ),
  );
};

/** No exemplo, o total vem depois das partes dele, com outro nome. */
const TOTALS: Record<string, string> = { "Total das receitas": "Receitas", "Total das despesas": "Despesas" };

/**
 * O exemplo de `docs/qa/fase-2-exemplo.md` inteiro, do lançamento à tela. Tudo nele aconteceu até 15/12/2026: os dois DREs do
 * trimestre e o fluxo que já passou são os mesmos em qualquer dia depois desse. O painel, o vencido e o previsto dependem de hoje e
 * ficam com os testes que mudam o relógio.
 */
test("o trimestre do exemplo, lançado pela API, dá nos relatórios os números conferidos à mão", async ({ page }) => {
  test.slow(); // São mais de cinquenta comandos antes da primeira tela.
  const authorization = await signIn(page, ACCOUNTS.otherGroup);
  await recordExample(page, authorization, "outra");

  for (const [regime, address] of [
    ["competência", "/?page=incomeStatement"],
    ["caixa", "/?page=incomeStatement&regime=cash"],
  ]) {
    await page.goto(address + "&period=2026");
    const table = page.getByRole("region", { name: "DRE por " + regime });
    await expect(table).toBeVisible();
    // Cada clique tira um grupo da lista dos fechados.
    const closed = table.getByRole("button", { expanded: false });
    while (await closed.count()) await closed.first().click();
    const example = exampleRows("DRE por " + regime);
    expect(example.length).toBeGreaterThan(10);
    // A tela mostra o ano. O total dele é o do trimestre só por caixa: por competência, o título A é de setembro.
    const columns = regime === "caixa" ? 4 : 3;
    expect(
      Object.fromEntries((await cells(table)).map(([name, ...amounts]) => [name, amounts.slice(9, 9 + columns)])),
    ).toEqual(
      Object.fromEntries(example.map(([name, ...amounts]) => [TOTALS[name] ?? name, amounts.slice(0, columns)])),
    );
  }

  await page.goto("/?page=cashFlow&from=2026-10-01&until=2026-11-30");
  await expect(page.getByText(/^Saldo final em 30\/11\/2026/)).toContainText("11.813,33");
  const flow = await cells(page.getByRole("region", { name: "Fluxo de caixa dia a dia" }));
  expect(flow).toEqual([
    ["Saldo inicial", "", "", "10.500,00"],
    ...exampleRows("Fluxo de caixa só no passado").map(([day, , opened, inflow, outflow, balance]) => [
      `${day} Realizado${opened === "0,00" ? "" : " Saldo inicial de contas novas: " + opened}`,
      inflow,
      outflow,
      balance,
    ]),
    ["Saldo final", "", "", "11.813,33"],
  ]);
});
