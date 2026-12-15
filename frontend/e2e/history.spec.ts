import { randomUUID } from "node:crypto";
import { test, expect } from "@playwright/test";
import { ACCOUNTS, createProfile, openAdministration, signIn } from "./demo";

test("o histórico guarda quem fez o quê, com a tentativa negada", { tag: "@sozinho" }, async ({ page, browser }) => {
  test.slow(); // Dois logins no mesmo teste.
  await openAdministration(page);
  const company = await page.getByLabel("Trocar empresa").inputValue();
  const profile = "Perfil do histórico " + randomUUID().slice(0, 8);
  await createProfile(page, profile, "Consultar");

  const viewer = await browser.newPage({ baseURL: test.info().project.use.baseURL });
  try {
    const authorization = await signIn(viewer, ACCOUNTS.viewer);
    const denied = await viewer.request.get(`/api/companies/${company}/administration`, { headers: { authorization } });
    expect(denied.status()).toBe(403);
  } finally {
    await viewer.close();
  }

  await page.reload();
  await page.getByRole("button", { name: "Histórico de acessos" }).click();
  const created = page.getByRole("row").filter({ hasText: "Criou perfil" }).filter({ hasText: profile });
  await expect(created).toHaveCount(1);
  await expect(page.locator("tr.ua-denied").first()).toBeVisible();
});
