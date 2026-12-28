import { expect, test, type Page } from "@playwright/test";
import { ACCOUNTS, companyPicker, loseAnswer, signIn } from "./demo";

test.use({ contextOptions: { reducedMotion: "reduce" } });

const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
const field = (page: Page, name: string) => page.getByLabel(name, { exact: true });
const done = (page: Page, text: string) => expect(page.getByText(text, { exact: true })).toBeFocused();
/** A linha de uma conta na lista, ou a de um movimento no extrato. */
const row = (page: Page, text: string) => page.getByRole("row").filter({ hasText: text });
const lines = (page: Page) => page.getByRole("region", { name: "Movimentos" }).getByRole("row");

/** Cadastra uma conta e volta à lista. */
async function register(page: Page, name: string, kind: string, opening: string) {
  await button(page, "Cadastrar conta").click();
  await field(page, "Nome").fill(name);
  await field(page, "Tipo").selectOption(kind);
  if (kind === "Conta em banco") await page.getByLabel("Banco", { exact: false }).first().fill("Banco Exemplo");
  await field(page, "Data do saldo inicial").fill("2026-10-01");
  await field(page, "Saldo inicial").fill(opening);
  await button(page, "Salvar conta").dblclick();
  await done(page, "Conta cadastrada.");
}

test("cria duas contas, transfere com a resposta perdida no caminho, confere os saldos e o extrato, e estorna", async ({
  page,
}) => {
  await signIn(page, ACCOUNTS.admin);
  await companyPicker(page).selectOption({ label: "Matriz" });
  await button(page, "Tesouraria").click();
  await register(page, "Banco da jornada", "Conta em banco", "1.500,00");
  await register(page, "Cofre da jornada", "Dinheiro em caixa", "0,00");
  await expect(row(page, "Banco da jornada")).toContainText("R$ 1.500,00");

  // O servidor grava, mas a resposta não chega. A página recarregada ainda tem o envio, e reenviar não transfere outra vez.
  await button(page, "Transferir").click();
  await field(page, "De qual conta").selectOption("Banco da jornada");
  await field(page, "Para qual conta").selectOption("Banco da jornada");
  await field(page, "Valor").fill("120,50");
  await field(page, "Descrição").fill("Troco da jornada");
  await button(page, "Transferir").click();
  await expect(field(page, "Para qual conta")).toHaveAccessibleDescription("Escolha duas contas diferentes.");
  await field(page, "Para qual conta").selectOption("Cofre da jornada");
  await loseAnswer(page, "**/treasury/transfers");
  await button(page, "Transferir").click();
  await expect(page.getByText(/Resultado pendente/)).toBeVisible();
  await page.reload();
  await expect(field(page, "Descrição")).toHaveValue("Troco da jornada");
  await button(page, "Reenviar").dblclick();
  await done(page, "Transferência registrada.");
  await expect(row(page, "Banco da jornada")).toContainText("R$ 1.379,50");
  await expect(row(page, "Cofre da jornada")).toContainText("R$ 120,50");

  await page.getByRole("link", { name: "Banco da jornada" }).click();
  await expect(lines(page)).toHaveCount(2);
  await expect(row(page, "Troco da jornada")).toContainText("Transferência-R$ 120,50R$ 1.379,50");
  await button(page, "Estornar Troco da jornada").click();
  await button(page, "Estornar transferência").click();
  const dialog = page.getByRole("dialog");
  await expect(dialog).toContainText("voltam para Banco da jornada");
  await dialog.getByRole("button", { name: "Estornar transferência" }).click();
  await done(page, "Transferência estornada.");
  await expect(lines(page)).toHaveCount(3);
  await expect(lines(page).nth(1)).toContainText("Estornada");
  await expect(lines(page).nth(2)).toContainText("EstornoR$ 120,50R$ 1.500,00");
  await expect(page.getByRole("button", { name: /^Estornar/ })).toHaveCount(0);

  // O período anterior ao saldo inicial é recusado junto do filtro, e o link volta à lista.
  await field(page, "De").fill("2026-01-01");
  await field(page, "Até").fill("2026-01-31");
  await button(page, "Mostrar período").click();
  await expect(page.getByRole("alert")).toHaveText("O período é anterior ao saldo inicial da conta.");
  await page.getByRole("link", { name: "Voltar às contas" }).click();
  await expect(row(page, "Banco da jornada")).toContainText("R$ 1.500,00");
  await expect(row(page, "Cofre da jornada")).toContainText("R$ 0,00");

  await row(page, "Cofre da jornada").getByRole("button", { name: "Inativar conta" }).click();
  await dialog.getByRole("button", { name: "Inativar conta" }).click();
  await done(page, "Conta inativada.");
  await expect(row(page, "Cofre da jornada")).toHaveCount(0);
});

test("quem não vê os saldos lê os nomes das contas sem os valores, e a tela diz por quê", async ({ page }) => {
  await signIn(page, ACCOUNTS.clerk);
  await button(page, "Tesouraria").click();
  await expect(page.getByText("Sem permissão para ver saldos e extratos.")).toBeVisible();
  await expect(row(page, "Banco Modelo")).toBeVisible();
  const main = page.getByRole("main");
  await expect(main).not.toContainText("R$");
  await expect(main.getByRole("button")).toHaveCount(0);
  // O endereço do extrato, digitado à mão, abre só a lista.
  await page.goto("/?page=treasury&accountId=00000000-0000-4000-8000-000000000401");
  await expect(row(page, "Banco Modelo")).toBeVisible();
  await expect(main).not.toContainText("R$");
});
