import { randomUUID } from "node:crypto";
import { test, expect } from "@playwright/test";
import { checkNotNull } from "../tests/support/checkNotNull";
import { ACCOUNTS, companyPicker, createProfile, openAdministration, signIn } from "./demo";

const FORGED = "203.0.113.66";

test("o histórico guarda quem fez o quê, com a tentativa negada", { tag: "@sozinho" }, async ({ page, browser }) => {
  test.slow(); // Dois logins no mesmo teste.
  const administrator = await openAdministration(page);
  const company = await companyPicker(page).inputValue();
  const profile = "Perfil do histórico " + randomUUID().slice(0, 8);
  await createProfile(page, profile, "Consultar");

  const viewer = await browser.newPage({ baseURL: test.info().project.use.baseURL });
  try {
    const authorization = await signIn(viewer, ACCOUNTS.viewer);
    const headers = { authorization, "X-Forwarded-For": FORGED };
    const denied = await viewer.request.get(`/api/companies/${company}/administration`, { headers });
    expect(denied.status()).toBe(403);
  } finally {
    await viewer.close();
  }

  // O endereço gravado é o da conexão que chegou ao proxy, e não o que o pedido disse.
  const history = await page.request.get(`/api/companies/${company}/administration/history`, {
    headers: { authorization: administrator },
  });
  const { entries } = (await history.json()) as {
    entries: { result: string; ip: string | null; occurrences: number }[];
  };
  const attempt = checkNotNull(
    entries.find((entry) => entry.result === "denied"),
    "negativa no histórico",
  );
  expect(attempt.ip).toBeTruthy();
  expect(attempt.occurrences).toBe(1);
  expect(entries.map((entry) => entry.ip)).not.toContain(FORGED);

  await page.reload();
  await page.getByRole("button", { name: "Histórico de acessos" }).click();
  const created = page.getByRole("row").filter({ hasText: "Criou perfil" }).filter({ hasText: profile });
  await expect(created).toHaveCount(1);
  await expect(page.locator("tr.ua-denied").first()).toBeVisible();
});
