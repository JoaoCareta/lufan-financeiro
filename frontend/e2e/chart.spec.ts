import { expect, test, type Page } from "@playwright/test";
import { ACCOUNTS, companyPicker, loseAnswer, signIn } from "./demo";

test.use({ contextOptions: { reducedMotion: "reduce" } });

const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
/** Os comandos de um grupo ou de uma conta, pelo nome dele. */
const actions = (page: Page, name: string) => page.getByRole("group", { name, exact: true });
/** O cartão de um grupo, com as contas dele. */
const card = (page: Page, name: string) =>
  page.locator("section").filter({ has: page.getByRole("heading", { level: 3, name, exact: true }) });
const done = (page: Page, text: string) => expect(page.getByText(text, { exact: true })).toBeFocused();

async function openChart(page: Page) {
  await signIn(page, ACCOUNTS.admin);
  await companyPicker(page).selectOption({ label: "Matriz" });
  await button(page, "Plano de contas").click();
  await expect(page.getByRole("heading", { level: 1, name: "Plano de contas" })).toBeVisible();
}

test("cria um grupo e uma conta com a resposta perdida no caminho, renomeia, inativa e reativa", async ({ page }) => {
  await openChart(page);
  await button(page, "Cadastrar grupo").click();
  await page.getByLabel("Natureza").selectOption("Despesas");
  const name = page.getByLabel("Nome");
  await name.fill("DESPESAS VARIAVEIS");
  await button(page, "Salvar grupo").click();
  // A recusa sai no campo de que ela fala: caixa e acento não fazem outro nome.
  await expect(name).toHaveAccessibleDescription("Já existe um grupo com este nome.");
  await expect(name).toBeFocused();
  await name.fill("Grupo da jornada");
  await button(page, "Salvar grupo").dblclick();
  await done(page, "Grupo cadastrado.");
  await expect(card(page, "Grupo da jornada")).toContainText("Nenhuma conta cadastrada.");

  // O servidor grava, mas a resposta não chega. A página recarregada ainda tem o envio, e reenviar não cadastra outra.
  await button(page, "Cadastrar conta").click();
  await page.getByLabel("Grupo").selectOption("Despesas · Grupo da jornada");
  await page.getByLabel("Código").fill("jor-01");
  await name.fill("Conta da jornada");
  await loseAnswer(page, "**/chart/accounts");
  await button(page, "Salvar conta").click();
  await expect(page.getByText(/Resultado pendente/)).toBeVisible();
  await page.reload();
  await expect(name).toHaveValue("Conta da jornada");
  await button(page, "Reenviar").dblclick();
  await done(page, "Conta cadastrada.");
  const rows = card(page, "Grupo da jornada").getByRole("listitem");
  await expect(rows).toHaveCount(1);
  await expect(rows).toContainText("JOR-01 · Conta da jornada");

  await actions(page, "JOR-01 · Conta da jornada").getByRole("button", { name: "Editar conta" }).click();
  await name.fill("Conta renomeada");
  await button(page, "Salvar alterações").click();
  await done(page, "Alterações salvas.");
  await actions(page, "Grupo da jornada").getByRole("button", { name: "Editar grupo" }).click();
  await name.fill("Grupo renomeado");
  await button(page, "Salvar alterações").click();
  await done(page, "Alterações salvas.");
  await expect(card(page, "Grupo renomeado").getByRole("listitem")).toContainText("JOR-01 · Conta renomeada");

  const dialog = page.getByRole("dialog");
  const change = async (record: string, command: string, text: string) => {
    await actions(page, record).getByRole("button", { name: command }).click();
    await dialog.getByRole("button", { name: command }).click();
    await done(page, text);
  };
  await change("JOR-01 · Conta renomeada", "Inativar conta", "Conta inativada.");
  await expect(card(page, "Grupo renomeado")).toContainText("Só há contas inativas.");
  await change("Grupo renomeado", "Inativar grupo", "Grupo inativado.");
  await expect(card(page, "Grupo renomeado")).toHaveCount(0);
  await page.getByRole("checkbox", { name: "Mostrar inativos" }).check();
  await expect(card(page, "Grupo renomeado")).toContainText("Grupo inativo");
  await change("JOR-01 · Conta renomeada", "Reativar conta", "Conta reativada.");
  await change("Grupo renomeado", "Reativar grupo", "Grupo reativado.");
  await expect(card(page, "Grupo renomeado")).not.toContainText("inativ");
});

test("quem só consulta vê o plano da empresa, sem nenhum comando", async ({ page }) => {
  await signIn(page, ACCOUNTS.viewer);
  await button(page, "Plano de contas").click();
  await expect(card(page, "Receita operacional").getByRole("listitem")).toHaveText([
    "1.01 · Vendas",
    "1.02 · Serviços",
  ]);
  await expect(page.getByRole("main").getByRole("button")).toHaveCount(0);
  // O endereço do formulário, digitado à mão, abre só a consulta.
  await page.goto("/?page=chart&form=account");
  await expect(card(page, "Receita operacional")).toBeVisible();
  await expect(page.getByRole("main").getByRole("button")).toHaveCount(0);
  await page.getByRole("checkbox", { name: "Mostrar inativos" }).check();
  await expect(card(page, "Despesas variáveis").getByRole("listitem").last()).toHaveText("Conta Antiga · Inativa");
});
