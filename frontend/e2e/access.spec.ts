import { test, expect, type Page } from "@playwright/test";
import { menu } from "../packages/app/src/menu";
import { checkNotNull } from "../tests/support/checkNotNull";
import { ACCOUNTS, companyPicker, fillLogin, openAdministration, signIn } from "./demo";

const status = async (page: Page, path: string, authorization: string) =>
  (await page.request.get("/api/" + path, { headers: { authorization } })).status();

/** O grupo e a empresa seguem um desenho só: lado a lado, com rótulos e valores na mesma linha, ou um sob o outro, na mesma coluna. */
async function checkContext(page: Page) {
  const context = page.getByRole("banner").locator(".app-context");
  const [group, name, company, select] = (
    await Promise.all(
      [context.locator("dl > div"), context.locator("dd"), context.locator(".company-picker"), companyPicker(page)].map(
        (part) => part.boundingBox(),
      ),
    )
  ).map((box) => checkNotNull(box, "caixa do grupo ou da empresa"));
  const stacked = company.y > group.y + group.height / 2;
  const middle = (box: { y: number; height: number }) => box.y + box.height / 2;
  const gaps = stacked
    ? [group.x - company.x, name.x - select.x]
    : [group.y - company.y, middle(name) - middle(select)];
  for (const gap of gaps) expect(Math.abs(gap)).toBeLessThanOrEqual(1);
}

/** O grupo, o Sair e o menu cabem na largura, sem um cobrir o outro nem rolar a página para o lado. */
async function checkHeader(page: Page) {
  const labels = menu.map((entry) => entry.label);
  const nav = page.getByRole("navigation", { name: "Menu principal" });
  const buttons = nav.getByRole("button");
  const banner = page.getByRole("banner");
  await expect(buttons).toHaveText(labels);
  for (const width of [320, 375, 736, 1572]) {
    await page.setViewportSize({ width, height: 800 });
    const [context, logout, navigation, content] = (
      await Promise.all([
        banner.locator(".app-context").boundingBox(),
        banner.getByRole("button", { name: "Sair" }).boundingBox(),
        nav.boundingBox(),
        page.getByRole("main").boundingBox(),
      ])
    ).map((box) => checkNotNull(box, "caixa do cabeçalho"));
    expect(Math.abs(context.y + context.height / 2 - logout.y - logout.height / 2)).toBeLessThanOrEqual(1);
    expect(logout.x).toBeGreaterThan(context.x + context.width);
    expect(logout.x + logout.width).toBeGreaterThan(width * 0.9);
    expect(navigation.y).toBeGreaterThanOrEqual(Math.max(context.y + context.height, logout.y + logout.height));
    expect(navigation.y + navigation.height).toBeLessThanOrEqual(content.y);
    await checkContext(page);
    expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
  }
}

test("o endereço antigo abre o sistema, com a política de segurança da página ativa", async ({ page }) => {
  const blocked: string[] = [];
  page.on("console", (message) => {
    if (message.text().includes("Content Security Policy")) blocked.push(message.text());
  });
  const response = await page.request.get("/lancamentos");
  expect(response.status()).toBe(200);
  const reached = ["'self'", process.env.LOGIN_ORIGIN].filter(Boolean).join(" ");
  expect(response.headers()["content-security-policy"]).toBe(
    `default-src 'self'; connect-src ${reached}; frame-ancestors 'none'; object-src 'none'; base-uri 'none'`,
  );
  await signIn(page, ACCOUNTS.otherGroup, "/lancamentos");
  await expect(page.getByRole("heading", { level: 1, name: "Painel" })).toBeVisible();
  await expect(page).toHaveURL("/");
  expect(blocked).toEqual([]);
});

test("com o login em outro endereço, o link direto volta à tela pedida, a sessão se renova e o Sair encerra", async ({
  page,
  baseURL,
}) => {
  test.slow(); // Dois logins no mesmo teste.
  const login = checkNotNull(process.env.LOGIN_ORIGIN, "LOGIN_ORIGIN, que o verify.ps1 define");
  const home = checkNotNull(baseURL, "endereço da página");
  expect(login).not.toBe(home);
  // O relógio da página: adiantado, o acesso de 5 minutos vence sem ninguém esperar por ele.
  await page.clock.install();
  await page.goto("/?page=parties", { waitUntil: "domcontentloaded" });
  await page.waitForURL((url) => url.origin === login);
  expect(new URL(page.url()).searchParams.get("redirect_uri")).toBe(home + "/");
  await fillLogin(page, ACCOUNTS.otherGroup);
  const parties = page.getByRole("heading", { level: 1, name: "Parceiros" });
  await expect(parties).toBeVisible();
  await expect(page).toHaveURL("/?page=parties");

  const renewal = page.waitForResponse(
    (response) =>
      response.url() === login + "/auth/realms/demonstracao/protocol/openid-connect/token" &&
      (response.request().postData() ?? "").includes("grant_type=refresh_token"),
  );
  await page.clock.fastForward("04:55");
  expect((await renewal).status()).toBe(200);
  await expect(parties).toBeVisible();

  await page.getByRole("button", { name: "Sair" }).click();
  await expect(page.locator("#username")).toBeVisible();
  // O Sair voltou à raiz, que pediu o login de novo, sem a tela de quem saiu.
  await fillLogin(page, ACCOUNTS.otherGroup);
  await expect(page.getByRole("heading", { level: 1, name: "Painel" })).toBeVisible();
  await expect(page).toHaveURL("/");
});

test("o cabeçalho cabe do celular ao monitor largo", async ({ page }) => {
  await openAdministration(page);
  await expect(page.locator("html")).toHaveCSS("color-scheme", "dark");
  // A barra de rolagem está sempre lá: o cabeçalho não anda entre telas, nem sobra uma faixa vazia no lugar dela.
  await expect(page.locator("html")).toHaveCSS("overflow-y", "scroll");
  await checkHeader(page);
});

test("quem só consulta entra na empresa, sem tela nem API de administração", async ({ page }) => {
  const authorization = await signIn(page, ACCOUNTS.viewer);
  await expect(page.getByRole("heading", { level: 1, name: "Painel" })).toBeVisible();
  await expect(page.getByRole("banner").locator('dt:text-is("Empresa") + dd')).toBeVisible();
  await expect(page.getByRole("button", { name: "Permissões" })).toHaveCount(0);
  const context = await page.request.get("/api/me/context", { headers: { authorization } });
  const { companies } = (await context.json()) as { companies: { id: string }[] };
  expect(await status(page, `companies/${companies[0].id}/administration`, authorization)).toBe(403);
});

test("quem não tem concessão entra na empresa e não vê tela nenhuma", async ({ page }) => {
  await signIn(page, ACCOUNTS.none);
  await expect(page.getByRole("heading", { name: "Nenhum módulo liberado" })).toBeVisible();
});

test("o administrador escolhe e retoma a empresa, e não alcança a do outro grupo", async ({ page, browser }) => {
  test.slow(); // Dois logins no mesmo teste.
  const authorization = await signIn(page, ACCOUNTS.admin);
  await expect(page.getByRole("heading", { name: "Escolha uma empresa" })).toBeVisible();
  const select = companyPicker(page);
  await expect(select.locator("option")).toHaveCount(3);
  for (const index of [1, 2]) {
    await select.selectOption({ index });
    await expect(page.getByRole("heading", { level: 1, name: "Painel" })).toBeVisible();
  }
  const chosen = await select.inputValue();
  await page.reload();
  await expect(select).toHaveValue(chosen);

  const other = await browser.newPage({ baseURL: test.info().project.use.baseURL });
  try {
    const foreign = await signIn(other, ACCOUNTS.otherGroup);
    expect(await status(other, `companies/${chosen}/administration`, foreign)).toBe(403);
    expect(await status(page, `companies/${chosen}/administration`, authorization)).toBe(200);
  } finally {
    await other.close();
  }
});

test("a troca de pessoa no mesmo computador não mostra nada da anterior", async ({ page }) => {
  test.slow(); // Dois logins no mesmo teste.
  await openAdministration(page);
  const chosen = await companyPicker(page).inputValue();
  const people = page.getByRole("navigation", { name: "Pessoas" });
  await expect(people).toBeVisible();
  await page.getByRole("button", { name: "Sair" }).click();
  await expect(page.locator("#username")).toBeVisible();
  const contextRequest = page.waitForRequest((r) => r.url().endsWith("/api/me/context"));
  await fillLogin(page, ACCOUNTS.none);
  const { authorization } = await (await contextRequest).allHeaders();
  const blocked = page.getByRole("heading", { name: "Nenhum módulo liberado" });
  await expect(blocked).toBeVisible();
  await page.goBack();
  // Voltar passa de novo pelo login, que devolve ao sistema com o código na URL: o goto só depois do estado final, ou ele
  // aborta a navegação que ainda corre.
  await page.waitForURL((url) => !url.pathname.startsWith("/auth/") && !url.href.includes("code="));
  await expect(blocked).toBeVisible();
  await expect(people).toHaveCount(0);
  await page.goto("/");
  await expect(blocked).toBeVisible();
  await page.reload();
  await expect(blocked).toBeVisible();
  await expect(people).toHaveCount(0);
  expect(await status(page, `companies/${chosen}/administration`, authorization)).toBe(403);
});
