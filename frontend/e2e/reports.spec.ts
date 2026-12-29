import { expect, test, type Page } from "@playwright/test";
import { ACCOUNTS, signIn } from "./demo";
import { cutValues } from "./cutValues";
import { useWideFont } from "./wideFont";

test.use({ contextOptions: { reducedMotion: "reduce" } });

const button = (page: Page, name: string) => page.getByRole("button", { name, exact: true });
const statement = (page: Page, regime: string) => page.getByRole("region", { name: "DRE por " + regime });
/** O texto de cada linha da tabela, sem o cabeçalho. */
const lines = async (page: Page, regime: string) =>
  (await statement(page, regime).getByRole("row").allInnerTexts())
    .slice(1)
    .map((text) => text.replace(/\s+/g, " ").trim());

/** Os títulos da demonstração são de novembro e dezembro de 2026. As outras jornadas não lançam nada em novembro. */
test("confere o DRE de um mês por competência e por caixa, abre um grupo e lê por que um ano foi recusado", async ({
  page,
}) => {
  await signIn(page, ACCOUNTS.viewer);
  await button(page, "DRE").click();
  await expect(button(page, "Competência")).toHaveAttribute("aria-pressed", "true");
  await page.getByLabel("Ver por").selectOption("Mês");
  await page.getByLabel("Mês", { exact: true }).fill("2026-11");
  await button(page, "Mostrar período").click();
  await expect(page.getByRole("heading", { name: "DRE por competência em 11/2026" })).toBeVisible();
  // Conta o que foi lançado em novembro, pago ou não: a venda em três parcelas entra inteira, e o título cancelado, não.
  expect(await lines(page, "competência")).toEqual([
    "Receitas 900,00",
    "Receita operacional 900,00",
    "Despesas 370,00",
    "Despesas fixas 120,00",
    "Despesas variáveis 250,00",
    "Resultado 530,00",
  ]);
  await button(page, "Receita operacional").click();
  expect((await lines(page, "competência")).slice(1, 4)).toEqual([
    "Receita operacional 900,00",
    "1.01 Vendas 100,00",
    "1.02 Serviços 800,00",
  ]);

  // Por caixa, só o que se moveu em novembro: o serviço recebido e a parte paga do frete de dezembro.
  await button(page, "Caixa").click();
  await expect(page.getByRole("heading", { name: "DRE por caixa em 11/2026" })).toBeVisible();
  expect(await lines(page, "caixa")).toEqual([
    "Receitas 800,00",
    "Receita operacional 800,00",
    "1.02 Serviços 800,00",
    "Despesas 150,00",
    "Despesas variáveis 150,00",
    "Resultado 650,00",
  ]);
  await page.reload();
  await expect(page.getByRole("heading", { name: "DRE por caixa em 11/2026" })).toBeVisible();

  await page.getByLabel("Ver por").selectOption("Ano");
  await page.getByLabel("Ano", { exact: true }).fill("1999");
  await button(page, "Mostrar período").click();
  await expect(page.getByRole("alert")).toHaveText("Informe um período entre 2000 e 2100.");
  await expect(page.getByRole("table")).toHaveCount(0);
});

test("no celular, o DRE do ano rola na própria caixa, com o nome da conta à vista", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 });
  await signIn(page, ACCOUNTS.viewer, "/?page=incomeStatement&period=2026");
  const box = statement(page, "competência");
  const name = box.getByRole("rowheader", { name: "Receitas" });
  const total = box.getByRole("columnheader", { name: "Total" });
  // A altura do menu muda com as telas que a pessoa abre: a tabela vem para a vista antes de rolar de lado.
  await name.scrollIntoViewIfNeeded();
  await expect(total).not.toBeInViewport();
  await box.evaluate((el) => el.scrollTo({ left: el.scrollWidth }));
  await expect(total).toBeInViewport({ ratio: 0.99 });
  await expect(name).toBeInViewport({ ratio: 0.99 });
  expect(await cutValues(box)).toEqual([]);
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(375);
});

test("no celular, nenhum valor para com um pedaço embaixo do nome da conta, por maior que seja", async ({ page }) => {
  await page.setViewportSize({ width: 375, height: 812 });
  // A resposta é a do servidor, com um valor negativo grande no lugar de cada um; o código da conta (`1.01`) não é valor.
  await page.route("**/reports/income-statement?*", async (route) => {
    const response = await route.fetch();
    const body = (await response.text()).replace(/(?<!"code":)"-?\d+\.\d{2}"/g, '"-1234567.89"');
    await route.fulfill({ response, body });
  });
  await signIn(page, ACCOUNTS.viewer, "/?page=incomeStatement&period=2026");
  const box = statement(page, "competência");
  await expect(box.getByText("-1.234.567,89").first()).toBeVisible();
  for (const left of [0, 130, 333, 100_000]) {
    await box.evaluate((el, x) => el.scrollTo({ left: x }), left);
    // A caixa pode ainda estar se ajustando à coluna.
    await expect(async () => expect(await cutValues(box)).toEqual([])).toPass({ timeout: 5_000 });
  }
});

const flow = (page: Page) => page.getByRole("region", { name: "Fluxo de caixa dia a dia" });

/**
 * Quem escolheu outra fonte no navegador, ou a letra em dobro, vê o valor maior do que a tela foi desenhada para ter. O espaço
 * entre as letras alarga o texto como uma fonte mais larga, e não depende das que a máquina tem.
 */
for (const [reader, width, property, value] of [
  ["com uma fonte mais larga", 375, "letter-spacing", "0.1rem"],
  ["com a letra em dobro na tela mais estreita", 320, "font-size", "32px"],
] as const)
  test(`${reader}, nenhum valor do DRE nem do fluxo de caixa para cortado, e sempre há um inteiro à vista`, async ({
    page,
  }) => {
    await page.setViewportSize({ width, height: 812 });
    await page.route("**/reports/*?*", async (route) => {
      const response = await route.fetch();
      const body = (await response.text()).replace(/(?<!"code":)"-?\d+\.\d{2}"/g, '"-1234567.89"');
      await route.fulfill({ response, body });
    });
    await signIn(page, ACCOUNTS.viewer, "/?page=incomeStatement&period=2026");
    for (const [address, box] of [
      ["/?page=incomeStatement&period=2026", statement(page, "competência")],
      ["/?page=cashFlow&from=2026-11-01&until=2026-11-30", flow(page)],
    ] as const) {
      await page.goto(address);
      const sample = box.getByText("-1.234.567,89").first();
      await expect(sample).toBeVisible();
      const textWidth = () =>
        sample.evaluate((el) => {
          const range = document.createRange();
          range.selectNodeContents(el);
          return range.getBoundingClientRect().width;
        });
      const usual = await textWidth();
      // A letra muda com a tabela já pronta, como a fonte que termina de carregar depois dela.
      await page.evaluate(([name, to]) => document.documentElement.style.setProperty(name, to), [property, value]);
      expect(await textWidth()).toBeGreaterThan(usual * 1.1);
      for (const left of [0, 61, 130, 333, 100_000]) {
        await box.evaluate((el, x) => el.scrollTo({ left: x }), left);
        await expect(async () => expect(await cutValues(box)).toEqual([])).toPass({ timeout: 5_000 });
      }
    }
  });
/** As linhas do fluxo, do saldo inicial ao final: o nome, as entradas, as saídas e o saldo de cada uma. */
const flowLines = async (page: Page) => {
  const rows = await flow(page).getByRole("row").all();
  return Promise.all(rows.slice(1).map((row) => row.locator("th, td").allInnerTexts()));
};

/** O serviço recebido e a parte paga do frete são os únicos movimentos de novembro na demonstração. */
test("confere o fluxo de caixa de um mês que acabou e o do mês corrente, e lê por que um período foi recusado", async ({
  page,
}) => {
  await signIn(page, ACCOUNTS.viewer);
  await button(page, "Fluxo de caixa").click();
  // O mês corrente: os atrasados da demonstração venceram, e o que falta pagar sai do saldo logo depois de hoje.
  await expect(page.getByText(/^Saldo previsto em/)).toBeVisible();
  await expect(page.getByText("Vencido a receber", { exact: true })).toBeVisible();
  await expect(page.getByText("Saldo se os atrasados pagarem", { exact: true })).toBeVisible();
  await expect(flow(page).getByRole("rowheader", { name: "Vencido a pagar Previsto" })).toBeVisible();

  await page.getByLabel("De", { exact: true }).fill("2026-11-01");
  await page.getByLabel("Até", { exact: true }).fill("2026-11-30");
  await button(page, "Mostrar período").click();
  await expect(page.getByRole("heading", { name: "Fluxo de caixa de 01/11/2026 a 30/11/2026" })).toBeVisible();
  await expect(page.getByText(/^Saldo final em 30\/11\/2026/)).toBeVisible();
  await expect(page.getByText("Vencido a receber", { exact: true })).toHaveCount(0);
  const lines = await flowLines(page);
  expect(lines.map((cells) => cells.slice(0, 3))).toEqual([
    ["Saldo inicial", "", ""],
    ["16/11/2026 Realizado", "800,00", "0,00"],
    ["20/11/2026 Realizado", "0,00", "150,00"],
    ["Saldo final", "", ""],
  ]);
  expect(lines[3][3]).toBe(lines[2][3]);
  await page.reload();
  await expect(page.getByRole("heading", { name: "Fluxo de caixa de 01/11/2026 a 30/11/2026" })).toBeVisible();

  await page.getByLabel("Até", { exact: true }).fill("2027-11-30");
  await button(page, "Mostrar período").click();
  await expect(page.getByRole("alert")).toHaveText("O período máximo é de 12 meses.");
  await expect(page.getByRole("table")).toHaveCount(0);
});

test("no celular, o fluxo de caixa mostra o saldo sem rolar, e um valor grande nunca para coberto", async ({
  page,
}) => {
  await page.setViewportSize({ width: 375, height: 812 });
  await signIn(page, ACCOUNTS.viewer, "/?page=cashFlow&from=2026-11-01&until=2026-11-30");
  const balance = flow(page).getByRole("columnheader", { name: "Saldo" });
  const day = flow(page).getByRole("rowheader").locator("time").first();
  const seesBalance = async () => {
    await balance.scrollIntoViewIfNeeded();
    await expect(balance).toBeInViewport({ ratio: 0.99 });
    expect(await flow(page).evaluate((el) => el.scrollLeft)).toBe(0);
    // O dia fica inteiro numa linha: partido em dois, a coluna do nome caberia em qualquer lugar.
    expect(await day.evaluate((el) => el.getClientRects().length)).toBe(1);
  };
  await seesBalance();
  await useWideFont(page);
  await expect(seesBalance).toPass({ timeout: 5_000 });

  await page.route("**/reports/cash-flow?*", async (route) => {
    const response = await route.fetch();
    await route.fulfill({ response, body: (await response.text()).replace(/"-?\d+\.\d{2}"/g, '"-1234567.89"') });
  });
  await page.reload();
  await expect(flow(page).getByText("-1.234.567,89").first()).toBeVisible();
  for (const left of [0, 61, 130, 100_000]) {
    await flow(page).evaluate((el, x) => el.scrollTo({ left: x }), left);
    await expect(async () => expect(await cutValues(flow(page))).toEqual([])).toPass({ timeout: 5_000 });
  }
  expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(375);
});

test("quem não vê os saldos lê no fluxo de caixa por que ele não aparece", async ({ page }) => {
  await signIn(page, ACCOUNTS.clerk, "/?page=cashFlow");
  await expect(page.getByText("Sem permissão para ver saldos e extratos.")).toBeVisible();
  await expect(page.getByRole("table")).toHaveCount(0);
});
