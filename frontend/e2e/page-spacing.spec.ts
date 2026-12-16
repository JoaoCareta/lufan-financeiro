import { expect, test, type Locator } from "@playwright/test";
import { checkNotNull } from "../tests/support/checkNotNull";
import { openAdministration } from "./demo";

test.use({ contextOptions: { reducedMotion: "reduce" } });

async function verticalGap(above: Locator, below: Locator) {
  await expect(above).toBeVisible();
  await expect(below).toBeVisible();
  const first = checkNotNull(await above.boundingBox(), "caixa de cima");
  const next = checkNotNull(await below.boundingBox(), "caixa de baixo");
  return Math.round(next.y - (first.y + first.height));
}

test("as telas de acesso separam o título do conteúdo e cabem no celular", async ({ page }) => {
  await openAdministration(page);
  const button = (name: string) => page.getByRole("button", { name, exact: true });
  const heading = page.locator(".ua-heading").first();
  const screens = [
    { open: "Permissões", content: page.locator(".ua-directory") },
    { open: "Gerenciar perfis", content: page.locator(".ua-cards") },
    { open: "Histórico de acessos", content: page.locator(".table-scroll") },
  ];
  for (const { open, content } of screens) {
    // As duas outras telas abrem pela de pessoas, que o item do menu reabre.
    await button("Permissões").click();
    if (open !== "Permissões") await button(open).click();
    for (const width of [1440, 375]) {
      await page.setViewportSize({ width, height: 800 });
      expect(await verticalGap(heading, content), open).toBeGreaterThanOrEqual(16);
      expect(await page.evaluate(() => document.documentElement.scrollWidth), open).toBeLessThanOrEqual(width);
    }
  }
});

test("o estilo da tela vem depois do comum: sob o mouse, o botão principal e a pessoa escolhida mantêm a cor", async ({
  page,
}) => {
  await openAdministration(page);
  const chosen = page.locator('.ua-person-list button[aria-pressed="true"]');
  for (const target of [page.getByRole("button", { name: "Cadastrar pessoa", exact: true }), chosen]) {
    const look = () =>
      target.evaluate((el) => {
        const { color, backgroundColor, borderColor } = getComputedStyle(el);
        return { over: el.matches(":hover"), color, backgroundColor, borderColor };
      });
    const { over, ...resting } = await look();
    expect(over).toBe(false);
    await target.hover();
    expect(await look()).toEqual({ over: true, ...resting });
  }
  // Vale para a folha de qualquer contexto: a primeira regra da página é a do `base.css`, o único que abre com `:root`.
  const first = await page.evaluate(() => document.styleSheets[0].cssRules[0].cssText);
  expect(first).toMatch(/^:root/);
});
