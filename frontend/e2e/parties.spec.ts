import { expect, test, type Page } from "@playwright/test";
import { checkNotNull } from "../tests/support/checkNotNull";
import { ACCOUNTS, companyPicker, loseAnswer, openParties, signIn } from "./demo";

test.use({ contextOptions: { reducedMotion: "reduce" } });

const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
const search = (page: Page) => page.getByRole("searchbox");
const row = (page: Page, name: string) => page.getByRole("row").filter({ hasText: name });

test("cadastra com a resposta perdida no caminho, edita, inativa e reativa um parceiro", async ({ page }) => {
  const name = "Parceiro da jornada";
  await openParties(page);
  await button(page, "Cadastrar parceiro").click();
  await page.getByLabel("Nome").fill(name);
  const document = page.getByLabel("CPF ou CNPJ");
  await document.fill("11.222.333/0001-81");
  await page.getByRole("checkbox", { name: "Cliente" }).check();
  await button(page, "Salvar parceiro").click();
  // A recusa sai no campo de que ela fala, e o que foi digitado fica.
  await expect(document).toHaveAccessibleDescription("Já existe um parceiro com este documento.");
  await expect(document).toBeFocused();
  await expect(page.getByLabel("Nome")).toHaveValue(name);

  // O servidor grava, mas a resposta não chega. A página recarregada ainda tem o envio, e reenviar não cadastra outro.
  await document.fill("529.982.247-25");
  await loseAnswer(page, "**/parties");
  await button(page, "Salvar parceiro").click();
  const pending = page.getByText(/Resultado pendente/);
  await expect(pending).toBeVisible();
  await page.reload();
  await expect(page.getByLabel("Nome")).toHaveValue(name);
  await button(page, "Reenviar").dblclick();
  await expect(page.getByText("Parceiro cadastrado.", { exact: true })).toBeFocused();

  await button(page, "Editar parceiro").click();
  await page.getByLabel("Telefone").fill("(11) 5555-0199");
  // Na edição também: reenviar confirma o que já foi gravado, em vez de dizer que o cadastro mudou.
  await loseAnswer(page, "**/parties/*");
  await button(page, "Salvar alterações").click();
  await expect(pending).toBeVisible();
  await button(page, "Reenviar").click();
  await expect(page.getByText("Alterações salvas.", { exact: true })).toBeFocused();
  await expect(page.getByText("(11) 5555-0199")).toBeVisible();

  const dialog = page.getByRole("dialog");
  for (const [command, done] of [
    ["Inativar parceiro", "Parceiro inativado."],
    ["Reativar parceiro", "Parceiro reativado."],
  ]) {
    await button(page, command).click();
    await dialog.getByRole("button", { name: command }).click();
    await expect(page.getByText(done, { exact: true })).toBeFocused();
    await page.getByRole("link", { name: "Voltar à lista" }).click();
    await search(page).fill("52998224725");
    await expect(page.locator("tbody tr")).toHaveText([
      name + "Cliente529.982.247-25" + (command.startsWith("Inativar") ? "Inativo" : "Ativo"),
    ]);
    await page.getByRole("link", { name, exact: true }).click();
  }

  // A pessoa sai da ficha e volta antes de reenviar: ela já mostra o parceiro inativo, e o reenvio confirma.
  await loseAnswer(page, "**/parties/*");
  await button(page, "Inativar parceiro").click();
  await dialog.getByRole("button", { name: "Inativar parceiro" }).click();
  await expect(pending).toBeVisible();
  await page.getByRole("link", { name: "Voltar à lista" }).click();
  await page.getByRole("link", { name, exact: true }).click();
  await button(page, "Reenviar").click();
  await expect(page.getByText("Parceiro inativado.", { exact: true })).toBeFocused();
  await expect(button(page, "Reativar parceiro")).toBeVisible();
});

test("a busca e os filtros levam à ficha, e continuam depois do Voltar", async ({ page }) => {
  await openParties(page);
  await search(page).fill("12abc34501de35");
  await expect(page.locator("tbody tr")).toHaveText(["Cliente ExemploCliente12.ABC.345/01DE-35Ativo"]);
  await search(page).fill("");
  await page.getByLabel("Situação").selectOption("Inativos");
  await expect(row(page, "Fornecedor Antigo")).toBeVisible();
  await expect(row(page, "Papelaria Modelo")).toHaveCount(0);
  // Só pelo teclado: o nome recebe o foco e o Enter abre a ficha.
  const link = page.getByRole("link", { name: "Fornecedor Antigo" });
  await link.focus();
  await page.keyboard.press("Enter");
  await expect(page.getByRole("heading", { level: 2, name: "Fornecedor Antigo" })).toBeVisible();
  await page.goBack();
  await expect(page.getByLabel("Situação")).toHaveValue("false");
  await expect(row(page, "Fornecedor Antigo")).toBeVisible();
  await search(page).fill("ninguém com este nome");
  await expect(page.getByText("Nenhum parceiro encontrado com estes filtros.")).toBeVisible();
  await button(page, "Limpar filtros").click();
  await expect(row(page, "Papelaria Modelo")).toBeVisible();
});

test("quem não vê os contatos consulta o parceiro sem eles, e a tela diz por quê", async ({ page }) => {
  const hidden = page.getByText("Sem permissão para ver documento e contatos.");
  await signIn(page, ACCOUNTS.clerk, "/?page=parties");
  await expect(hidden).toBeVisible();
  await expect(page.getByRole("columnheader")).toHaveText(["Nome", "Papéis", "Situação"]);
  // Achar pelo documento o revelaria.
  await search(page).fill("11222333000181");
  await expect(page.getByText("Nenhum parceiro encontrado com estes filtros.")).toBeVisible();
  await search(page).fill("papelaria");
  await page.getByRole("link", { name: "Papelaria Modelo" }).click();
  await expect(page.getByRole("heading", { level: 2, name: "Papelaria Modelo" })).toBeVisible();
  await expect(hidden).toBeVisible();
  await expect(page.getByRole("term").filter({ hasText: /CPF|E-mail|Telefone/ })).toHaveCount(0);
  // O endereço do formulário, digitado à mão, abre só a consulta.
  await page.goto(page.url() + "&editing=true");
  await expect(hidden).toBeVisible();
  await expect(page.getByRole("main").getByRole("button")).toHaveCount(0);
});

test("com o formulário alterado, o Voltar, o menu e a troca de empresa perguntam antes de descartar", async ({
  page,
}) => {
  await openParties(page);
  await button(page, "Cadastrar parceiro").click();
  const name = page.getByLabel("Nome");
  await name.fill("Rascunho");
  const dialog = page.getByRole("dialog", { name: "Sair desta tela?" });
  for (const leave of [
    () => button(page, "Permissões").click(),
    () => companyPicker(page).selectOption({ label: "Filial" }),
    () => page.evaluate(() => window.history.back()),
  ]) {
    await leave();
    await dialog.getByRole("button", { name: "Continuar editando" }).click();
    await expect(name).toHaveValue("Rascunho");
    await expect(companyPicker(page).locator("option:checked")).toHaveText("Matriz");
    await expect(page).toHaveURL(/editing=true$/);
  }
  await page.evaluate(() => window.history.back());
  await dialog.getByRole("button", { name: "Sair e descartar" }).click();
  await expect(button(page, "Cadastrar parceiro")).toBeVisible();
  await button(page, "Cadastrar parceiro").click();
  await expect(name).toHaveValue("");
});

test("o cadastro que mudou enquanto se editava avisa, e recarregar mostra o que está gravado", async ({ page }) => {
  const { api, headers } = await openParties(page);
  await page.getByRole("link", { name: "Transportadora Fictícia" }).click();
  await button(page, "Editar parceiro").click();
  const address = page.getByLabel("Endereço");
  await address.fill("Rua de quem edita, 1");

  const id = checkNotNull(new URL(page.url()).searchParams.get("partyId"), "parceiro aberto");
  const stored = (await (await page.request.get(`${api}/${id}`, { headers })).json()) as object;
  const elsewhere = { ...stored, address: "Rua da outra pessoa, 2" };
  expect((await page.request.put(`${api}/${id}`, { headers, data: elsewhere })).status()).toBe(200);

  await button(page, "Salvar alterações").click();
  await expect(page.getByText(/Este cadastro mudou; recarregue antes de salvar\./)).toBeVisible();
  await expect(address).toHaveValue("Rua de quem edita, 1");
  await button(page, "Recarregar cadastro").click();
  await page.getByRole("dialog").getByRole("button", { name: "Recarregar e descartar" }).click();
  await expect(address).toHaveValue("Rua da outra pessoa, 2");
});
