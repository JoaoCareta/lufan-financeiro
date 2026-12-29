import { expect, type Page } from "@playwright/test";

/** As contas da demonstração local (`seed/demo` e `infra/realm.json`), pelo login de cada uma. */
export const ACCOUNTS = {
  /** Administra as duas empresas do primeiro grupo. */
  admin: "administrador",
  viewer: "consulta",
  /** Consulta os parceiros sem ver documentos e contatos. */
  clerk: "cadastro",
  /** Participa de uma empresa sem nenhuma permissão. */
  none: "sem-concessao",
  /** Administra a única empresa do segundo grupo. */
  otherGroup: "administrador-outro",
};
const PASSWORD = "demo-financeiro";

/** Preenche o login do Keycloak, já aberto na página. */
export async function fillLogin(page: Page, user: string, password = PASSWORD) {
  await page.locator("#username").fill(user);
  await page.locator("#password").fill(password);
  await page.locator("#kc-login").click();
}

/** Entra por [path] e devolve a autorização que a tela usa na API. */
export async function signIn(page: Page, user: string, path = "/"): Promise<string> {
  const context = page.waitForRequest((request) => request.url().endsWith("/api/me/context"));
  await page.goto(path, { waitUntil: "domcontentloaded" });
  await fillLogin(page, user);
  const { authorization } = await (await context).allHeaders();
  expect(authorization).toBeTruthy();
  return authorization;
}

/** O primeiro acesso de quem foi cadastrado com a senha [temporary]: o login exige a senha pessoal antes de entrar. */
export async function firstSignIn(page: Page, user: string, temporary: string, personal: string): Promise<string> {
  await page.goto("/", { waitUntil: "domcontentloaded" });
  await fillLogin(page, user, temporary);
  await page.locator("#password-new").fill(personal);
  await page.locator("#password-confirm").fill(personal);
  const context = page.waitForRequest((request) => request.url().endsWith("/api/me/context"));
  await page.locator('button[type="submit"], input[type="submit"]').first().click();
  return (await (await context).allHeaders()).authorization;
}

/** A resposta do próximo pedido a [url] se perde: o servidor grava, e a tela não fica sabendo. */
export const loseAnswer = (page: Page, url: string) =>
  page.route(
    url,
    async (route) => {
      await route.fetch();
      await route.abort();
    },
    { times: 1 },
  );

export const companyPicker = (page: Page) => page.getByRole("combobox", { name: "Empresa", exact: true });

/** Entra como administrador, abre a primeira empresa dele e, pelo menu, a tela de permissões. */
export async function openAdministration(page: Page): Promise<string> {
  const authorization = await signIn(page, ACCOUNTS.admin);
  // A primeira opção é o convite para escolher.
  await companyPicker(page).selectOption({ index: 1 });
  await page.getByRole("button", { name: "Permissões", exact: true }).click();
  await expect(page.getByRole("heading", { level: 1, name: "Permissões" })).toBeVisible();
  return authorization;
}

/** Entra como administrador na matriz, abre Parceiros pelo menu e devolve a autorização e o endereço do cadastro na API. */
export async function openParties(page: Page) {
  const authorization = await signIn(page, ACCOUNTS.admin);
  await companyPicker(page).selectOption({ label: "Matriz" });
  const listing = page.waitForResponse((response) => response.url().endsWith("/parties"));
  await page.getByRole("button", { name: "Parceiros", exact: true }).click();
  const api = (await listing).url();
  await expect(page.getByRole("heading", { level: 1, name: "Parceiros" })).toBeVisible();
  return { api, headers: { authorization } };
}

/** Cria, a partir da lista de pessoas, o perfil [name] com a permissão [action] de Parceiros e fica na lista de perfis. */
export async function createProfile(page: Page, name: string, action: string) {
  await page.getByRole("button", { name: "Gerenciar perfis" }).click();
  await page.getByRole("button", { name: "Criar perfil" }).click();
  await page.getByLabel("Nome do perfil").fill(name);
  await page.locator("summary").filter({ hasText: "Parceiros" }).click();
  await page.getByRole("checkbox", { name: "Parceiros · " + action }).check();
  await page.getByRole("button", { name: "Salvar perfil" }).click();
  await expect(page.getByRole("heading", { name, exact: true })).toBeVisible();
}
