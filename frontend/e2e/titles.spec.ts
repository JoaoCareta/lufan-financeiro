import { expect, test, type Page } from "@playwright/test";
import { ACCOUNTS, companyPicker, loseAnswer, signIn } from "./demo";

test.use({ contextOptions: { reducedMotion: "reduce" } });

const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
const field = (page: Page, name: string) => page.getByLabel(name, { exact: true });
const done = (page: Page, text: string) => expect(page.getByText(text, { exact: true })).toBeFocused();
const row = (page: Page, text: string) => page.getByRole("row").filter({ hasText: text });
/** O texto das linhas de uma tabela, sem o cabeçalho. */
const lines = async (page: Page, region: string) =>
  (await page.getByRole("region", { name: region }).getByRole("row").allInnerTexts())
    .slice(1)
    .map((text) => text.replace(/\s+/g, " ").trim());
const balance = (page: Page) =>
  page.locator("dl.details > div").filter({ has: page.getByText("Saldo", { exact: true }) });

/** O saldo do Banco Modelo na Tesouraria, em centavos, e a volta à ficha. */
async function bankBalance(page: Page, record: string) {
  await button(page, "Tesouraria").click();
  const text = await row(page, "Banco Modelo").getByRole("cell").nth(1).innerText();
  await page.goto(record);
  await expect(page.getByRole("heading", { name: "Venda da jornada" })).toBeVisible();
  return Number(text.replace(/[^\d-]/g, ""));
}

test("lança em 3 vezes, liquida em parte, confere o caixa, estorna e cancela uma parcela", async ({ page }) => {
  await signIn(page, ACCOUNTS.admin);
  await companyPicker(page).selectOption({ label: "Matriz" });
  await button(page, "Contas a receber").click();
  await button(page, "Lançar conta a receber").click();
  await field(page, "Cliente").selectOption({ index: 1 });
  await field(page, "Conta do plano").selectOption({ index: 1 });
  await field(page, "Descrição").fill("Venda da jornada");
  await field(page, "Valor").fill("100,00");
  await field(page, "Primeiro vencimento").fill("2027-01-31");
  await field(page, "Parcelas").fill("3");
  await expect(page.getByRole("region", { name: "Prévia das parcelas" })).toBeVisible();
  const preview = await lines(page, "Prévia das parcelas");
  expect(preview).toEqual(["1 de 3 31/01/2027 R$ 33,33", "2 de 3 28/02/2027 R$ 33,33", "3 de 3 31/03/2027 R$ 33,34"]);
  // O servidor grava, mas a resposta não chega: o reenvio, depois de recarregar, não lança de novo.
  await loseAnswer(page, "**/receivables");
  await button(page, "Lançar").click();
  await expect(page.getByText(/Resultado pendente/)).toBeVisible();
  await page.reload();
  await button(page, "Reenviar").dblclick();
  await done(page, "3 parcelas lançadas.");
  // A mensagem aparece antes de a ficha ser lida.
  await expect(page.getByRole("region", { name: "Parcelas", exact: true })).toBeVisible();
  const issued = (await lines(page, "Parcelas")).map((line) =>
    line.replace(" (esta)", "").replace(/ Em aberto (R\$ \S+) \1$/, " $1"),
  );
  expect(issued).toEqual(preview);

  const record = page.url();
  const before = await bankBalance(page, record);
  await button(page, "Liquidar").click();
  await field(page, "Conta").selectOption("Banco Modelo");
  await field(page, "Meio de pagamento").selectOption("Pix");
  await field(page, "Principal").fill("20,00");
  await expect(page.getByText("Entra no caixa: R$ 20,00")).toBeVisible();
  await button(page, "Liquidar").dblclick();
  await done(page, "Liquidação registrada.");
  await expect(balance(page)).toContainText("R$ 13,33");
  await expect(button(page, "Cancelar título")).toHaveCount(0);
  expect((await bankBalance(page, record)) - before).toBe(2000);

  await page.getByRole("button", { name: /^Estornar a liquidação/ }).click();
  await field(page, "Motivo").fill("Conta errada");
  await button(page, "Estornar liquidação").click();
  const dialog = page.getByRole("dialog");
  await expect(dialog).toContainText("saem de Banco Modelo");
  await dialog.getByRole("button", { name: "Estornar liquidação" }).click();
  await done(page, "Liquidação estornada.");
  await expect(balance(page)).toContainText("R$ 33,33");
  await expect(row(page, "Estornada em")).toContainText("Conta errada");
  expect(await bankBalance(page, record)).toBe(before);

  await page.getByRole("link", { name: "3 de 3" }).click();
  await button(page, "Cancelar título").click();
  await field(page, "Motivo").fill("Desistência do cliente");
  await button(page, "Cancelar título").click();
  await expect(dialog).toContainText("As outras parcelas não mudam.");
  await dialog.getByRole("button", { name: "Cancelar título" }).click();
  await done(page, "Título cancelado.");
  await expect(row(page, "3 de 3 (esta)")).toContainText("Cancelado");
  await expect(row(page, "2 de 3")).toContainText("Em aberto");
  await page.getByRole("link", { name: "Voltar à lista" }).click();
  // A lista abre nos títulos em aberto: a parcela cancelada saiu dela.
  await expect(row(page, "Venda da jornada")).toHaveCount(2);
});

test("quem só consulta vê as contas a pagar e a receber sem nenhum comando", async ({ page }) => {
  await signIn(page, ACCOUNTS.viewer);
  await button(page, "Contas a pagar").click();
  await expect(row(page, "Conta de internet")).toBeVisible();
  const main = page.getByRole("main");
  await expect(main.getByRole("button")).toHaveCount(0);
  await page.getByRole("link", { name: "Conta de internet" }).click();
  await expect(page.getByRole("heading", { name: "Conta de internet" })).toBeVisible();
  await expect(main.getByRole("button")).toHaveCount(0);
  // O endereço de um formulário, digitado à mão, abre só a lista.
  await page.goto("/?page=receivables&form=title");
  await expect(row(page, "Venda parcelada")).toHaveCount(3);
  await expect(main.locator(".entry-form")).toHaveCount(0);
});
