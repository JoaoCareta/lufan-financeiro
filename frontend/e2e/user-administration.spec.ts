import { randomUUID } from "node:crypto";
import { expect, test, type Page } from "@playwright/test";
import { companyPicker, createProfile, fillLogin, firstSignIn, loseAnswer, openAdministration } from "./demo";

test("um administrador cadastra outro, que entra, deixa o papel com a tela aberta e recebe senha nova", async ({
  page,
  browser,
}) => {
  test.slow();
  const login = "teste-" + randomUUID();
  const initial = "Temporaria-" + randomUUID();
  const personal = "Pessoal-" + randomUUID();
  const name = "Administradora de teste " + login.slice(-8);
  const renamed = "edicao." + login.slice(-8);
  const detail = page.locator(".ua-detail");
  const button = (label: string) => page.getByRole("button", { name: label, exact: true });
  const choosePerson = (from: Page) =>
    from.getByRole("navigation", { name: "Pessoas" }).getByRole("button").filter({ hasText: renamed }).click();
  async function reopenRenamedPerson() {
    await page.reload();
    await choosePerson(page);
    await expect(detail.getByRole("heading", { name: renamed, exact: true })).toBeVisible();
  }
  await openAdministration(page);
  await button("Cadastrar pessoa").click();
  await page.getByLabel("Nome", { exact: true }).fill(name);
  await page.getByLabel("Login", { exact: true }).fill(login);
  await page.getByLabel(/^E-mail/).fill(login + "@demonstracao.test");
  await page.getByLabel(/^Senha temporária/).fill(initial);
  await page.getByLabel("Tipo de acesso").selectOption("admin");
  await button("Salvar pessoa").click();
  await expect(detail.getByRole("heading", { name, exact: true })).toBeVisible();
  await button("Editar pessoa").click();
  const editName = page.getByLabel("Nome", { exact: true });
  await editName.fill("   ");
  await button("Salvar alterações").click();
  await expect(page.getByText("Informe o nome da pessoa. Use até 128 caracteres.", { exact: true })).toBeInViewport();
  await editName.fill(renamed);
  // O servidor recusa mudar a conta ou o papel de outro administrador, e a tela não oferece.
  await expect(page.getByLabel("Tipo de acesso")).toBeDisabled();
  await expect(page.getByLabel("Login", { exact: true })).not.toBeEditable();
  // O servidor grava, mas a resposta não chega: salvar de novo confirma, em vez de dizer que o cadastro mudou.
  await loseAnswer(page, "**/administration/people/*");
  await button("Salvar alterações").click();
  const error = page.getByRole("alert");
  await expect(error).toContainText("O servidor não confirmou a operação.");
  await expect(error).toBeFocused();
  await expect(error).toBeInViewport();
  await expect(editName).toHaveValue(renamed);
  await button("Salvar alterações").click();
  await expect(page.getByText("Alterações confirmadas.", { exact: true })).toBeInViewport();
  await reopenRenamedPerson();
  await expect(detail.getByText(login + " · Administrador", { exact: true })).toBeVisible();

  const other = await browser.newPage({ baseURL: test.info().project.use.baseURL });
  try {
    await firstSignIn(other, login, initial, personal);
    // Com uma empresa só, a tela abre direto nela.
    await other.getByRole("button", { name: "Permissões", exact: true }).click();
    await expect(other.getByRole("button", { name: "Cadastrar pessoa", exact: true })).toBeVisible();
    const session = await other.evaluate(() => performance.timeOrigin);
    await choosePerson(other);
    await expect(other.locator(".ua-detail").getByRole("heading", { name: renamed, exact: true })).toBeVisible();
    await other.getByRole("button", { name: "Editar pessoa", exact: true }).click();
    await other.getByLabel("Tipo de acesso").selectOption("custom");
    await other.getByRole("button", { name: "Salvar alterações", exact: true }).click();
    // Sem recarregar a página, a tela sai de quem deixou de administrar.
    await expect(other.getByRole("heading", { name: /^Nenhum(a empresa liberada| módulo liberado)$/ })).toBeVisible({
      timeout: 20_000,
    });
    await expect(other.getByRole("button", { name: "Cadastrar pessoa", exact: true })).toHaveCount(0);
    expect(await other.evaluate(() => performance.timeOrigin)).toBe(session);
    await reopenRenamedPerson();
    await expect(detail.getByText(login + " · Sem perfil", { exact: true })).toBeVisible();

    await other.getByRole("button", { name: "Sair", exact: true }).click();
    await expect(other.locator("#username")).toBeVisible();
    const replacement = "Temporaria-" + randomUUID();
    await button("Editar pessoa").click();
    await page.getByLabel(/^Senha temporária/).fill(replacement);
    await button("Salvar alterações").click();
    await expect(button("Editar pessoa")).toBeVisible();
    await fillLogin(other, login, personal);
    await expect(other.locator('[id^="input-error"]').first()).toBeVisible();
    await fillLogin(other, login, replacement);
    await expect(other.locator("#password-new")).toBeVisible();
  } finally {
    await other.close();
  }
});

test("a pessoa com perfil entra só com o que ele concede e, excluída, perde o acesso com a tela aberta", async ({
  page,
  browser,
}) => {
  test.slow(); // Dois logins no mesmo teste.
  await openAdministration(page);
  const company = await companyPicker(page).inputValue();
  const name = "Perfil de teste " + randomUUID().slice(0, 8);
  // "Cadastrar e alterar" exige as outras duas: sem a tela marcar junto, o servidor recusaria o perfil.
  await createProfile(page, name, "Cadastrar e alterar");

  const login = "perfil-" + randomUUID();
  const password = "Temporaria-" + randomUUID();
  await page.getByRole("button", { name: "Voltar às pessoas" }).click();
  await page.getByRole("button", { name: "Cadastrar pessoa" }).click();
  await page.getByLabel("Nome", { exact: true }).fill("Pessoa " + login.slice(-8));
  await page.getByLabel("Login", { exact: true }).fill(login);
  await page.getByLabel(/^Senha temporária/).fill(password);
  await page.getByRole("combobox", { name: "Perfil", exact: true }).selectOption({ label: name });
  await page.getByRole("button", { name: "Salvar pessoa" }).click();
  await expect(page.locator(".ua-detail").getByText(`${login} · ${name}`, { exact: true })).toBeVisible();

  const person = await browser.newPage({ baseURL: test.info().project.use.baseURL });
  try {
    const authorization = await firstSignIn(person, login, password, "Pessoal-" + randomUUID());
    const status = async (path: string) =>
      (await person.request.get("/api/" + path, { headers: { authorization } })).status();
    const granted = person.getByRole("button", { name: "Cadastrar parceiro" });
    await expect(granted).toBeVisible();
    await expect(person.getByRole("navigation", { name: "Menu principal" }).getByRole("button")).toHaveText([
      "Parceiros",
    ]);
    expect(await status("me/context")).toBe(200);
    expect(await status(`companies/${company}/administration`)).toBe(403);
    await page.getByRole("button", { name: "Excluir pessoa" }).click();
    // A exclusão cuja resposta se perdeu também se confirma no reenvio.
    await loseAnswer(page, "**/administration/people/*");
    await page.getByRole("button", { name: "Confirmar exclusão" }).click();
    await expect(page.getByRole("alert")).toContainText("O servidor não confirmou a operação.");
    await page.getByRole("button", { name: "Confirmar exclusão" }).click();
    await expect(page.getByText("Exclusão confirmada.", { exact: true })).toBeVisible();
    await expect(page.getByRole("navigation", { name: "Pessoas" })).toBeVisible();
    // O mesmo token deixa de valer na hora, e a tela aberta fecha na conferência seguinte do contexto.
    expect(await status("me/context")).toBe(403);
    await person.bringToFront();
    await expect(person.getByText("Acesso negado")).toBeVisible({ timeout: 20_000 });
    await expect(granted).toHaveCount(0);
  } finally {
    await person.close();
  }
});
