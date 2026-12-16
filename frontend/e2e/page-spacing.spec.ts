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
