import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { beforeEach, describe, expect, test, vi } from "vitest";
import { AppShell } from "../packages/app/src/AppShell";
import { exampleTable, quarter } from "./support/quarter";
import { refuse } from "./support/serverTexts";

const PAGE = "?page=incomeStatement";
type Answer = (path: string) => unknown;

/** O sistema aberto em [address]. O que [answer] não responde, o trimestre do exemplo responde, no regime pedido. */
async function open(address = PAGE, answer: Answer = () => undefined, actions = ["reports.open"], title = "DRE") {
  window.history.replaceState(null, "", "/" + address);
  const read: string[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string) => {
      const company = { id: "Matriz", name: "Matriz", groupName: "Grupo", timeZone: "America/Sao_Paulo", actions };
      if (url === "/api/me/context") return Response.json({ accountId: "a", companies: [company] });
      const path = url.replace(/^\/api\/companies\/\w+\//, "");
      read.push(path);
      const answered = await answer(path);
      if (answered instanceof Response) return answered;
      if (!path.startsWith("reports")) return Response.json({ items: [], total: null });
      return Response.json(answered ?? quarter[path.includes("regime=cash") ? "cash" : "accrual"]);
    }),
  );
  render(<AppShell token={async () => "jwt"} logout={() => undefined} />);
  await screen.findByRole("heading", { level: 1, name: title });
  return { read };
}

const plain = (text: string | null) => (text ?? "").replace(/\s/g, " ");
const button = (name: string) => screen.findByRole("button", { name });
const click = async (name: string) => {
  const target = await button(name);
  await act(async () => void fireEvent.click(target));
};
const type = async (label: string, value: string) =>
  fireEvent.change(await screen.findByLabelText(label), { target: { value } });
const table = () => screen.findByRole("region", { name: /^DRE por/ });
/** Cada linha da tabela: o nome dela e os valores. */
const lines = async () =>
  Object.fromEntries(
    within(await table())
      .getAllByRole("row")
      .slice(1)
      .map((row) => [
        plain(within(row).getByRole("rowheader").textContent),
        within(row)
          .getAllByRole("cell")
          .map((cell) => plain(cell.textContent)),
      ]),
  );
const columns = async () =>
  within(await table())
    .getAllByRole("columnheader")
    .map((header) => header.textContent);
const heading = () => plain(screen.getByRole("heading", { level: 2 }).textContent);
const openGroups = async (...names: string[]) => {
  for (const name of names) await click(name);
};

beforeEach(() => void vi.useFakeTimers({ toFake: ["Date"], now: new Date("2026-12-15T15:00:00Z") }));

describe("DRE", () => {
  test.each([
    ["competência", PAGE, "DRE por competência", "Competência"],
    ["caixa", PAGE + "&regime=cash", "DRE por caixa", "Caixa"],
  ])("por %s, todo número é o do exemplo conferido à mão", async (_, address, title, regime) => {
    await open(address);
    const groups = ["Outras receitas", "Receita operacional", "Despesas fixas", "Despesas variáveis"];
    await table();
    await openGroups(...groups.filter((name) => screen.queryByRole("button", { name })));
    // No exemplo, o total vem depois das partes dele.
    const names: Record<string, string> = { "Total das receitas": "Receitas", "Total das despesas": "Despesas" };
    const expected = Object.entries(exampleTable(title)).map(([name, cells]) => [names[name] ?? name, cells]);
    expect(expected.length).toBeGreaterThan(10);
    expect(await lines()).toEqual(Object.fromEntries(expected));
    expect(await columns()).toEqual(["Conta", "10/2026", "11/2026", "12/2026", "Total"]);
    expect((await button(regime)).getAttribute("aria-pressed")).toBe("true");
  });

  test("começa por competência, no ano corrente, e a troca do regime fica no endereço", async () => {
    const { read } = await open();
    await table();
    const path = "reports/income-statement?regime=";
    expect(read).toEqual([path + "accrual&from=2026-01&until=2026-12"]);
    expect(heading()).toBe("DRE por competência em 2026");
    expect((await button("Caixa")).getAttribute("aria-pressed")).toBe("false");
    await click("Caixa");
    expect(window.location.search).toBe(PAGE + "&regime=cash");
    await table();
    expect(read.at(-1)).toBe(path + "cash&from=2026-01&until=2026-12");
    expect(heading()).toBe("DRE por caixa em 2026");
    expect(screen.getByText(/no mês em que o dinheiro se moveu/)).toBeTruthy();
    await click("Competência");
    expect(window.location.search).toBe(PAGE);
    expect(heading()).toBe("DRE por competência em 2026");
  });

  test("enquanto o outro regime não chega, nenhum número do anterior fica na tela", async () => {
    let answer = () => {};
    const late = new Promise<void>((resolve) => (answer = resolve));
    await open(PAGE, (path) => (path.includes("cash") ? late.then(() => quarter.cash) : undefined));
    await table();
    await click("Caixa");
    expect(screen.getByText("Consultando o DRE…").closest("[role=status]")).toBeTruthy();
    expect(screen.queryByRole("table")).toBeNull();
    await act(async () => answer());
    expect((await lines()).Resultado).toEqual(["313,33", "-1.000,00", "54,00", "-632,67"]);
  });

  test("os grupos começam fechados, abrem e fecham, e continuam como estavam no outro regime", async () => {
    await open();
    expect(Object.keys(await lines())).toEqual([
      "Receitas",
      "Outras receitas",
      "Receita operacional",
      "Juros e multas recebidos",
      "Descontos obtidos",
      "Despesas",
      "Despesas fixas",
      "Despesas variáveis",
      "Juros e multas pagos",
      "Descontos concedidos",
      "Resultado",
    ]);
    const group = await button("Despesas fixas");
    expect(group.getAttribute("aria-expanded")).toBe("false");
    await click("Despesas fixas");
    expect(group.getAttribute("aria-expanded")).toBe("true");
    const names = Object.keys(await lines());
    expect(names.slice(names.indexOf("Despesas fixas"), names.indexOf("Despesas variáveis"))).toEqual([
      "Despesas fixas",
      "2.01 Aluguel",
      "2.02 Internet",
    ]);
    await click("Caixa");
    expect((await lines())["2.01 Aluguel"]).toEqual(["0,00", "1.200,00", "1.200,00", "2.400,00"]);
    await click("Despesas fixas");
    expect(Object.keys(await lines())).not.toContain("2.01 Aluguel");
  });

  test("a conta sem código aparece só com o nome", async () => {
    const { revenues, ...rest } = quarter.accrual;
    const [group] = revenues.groups;
    const accounts = group.accounts.map((account) => ({ ...account, code: null }));
    await open(PAGE, () => ({ ...rest, revenues: { ...revenues, groups: [{ ...group, accounts }] } }));
    await click("Outras receitas");
    expect(Object.keys(await lines())).toContain("Locação de equipamentos");
  });

  test("um grupo de receita e um de despesa com o mesmo nome abrem cada um por si", async () => {
    const { revenues, expenses, ...rest } = quarter.accrual;
    const same = (groups: typeof revenues.groups) => [{ ...groups[0], name: "Diversos" }];
    await open(PAGE, () => ({
      ...rest,
      revenues: { ...revenues, groups: same(revenues.groups) },
      expenses: { ...expenses, groups: same(expenses.groups) },
    }));
    const [first, second] = await screen.findAllByRole("button", { name: "Diversos" });
    await act(async () => void fireEvent.click(first));
    expect(Object.keys(await lines())).toContain("1.10 Locação de equipamentos");
    expect(second.getAttribute("aria-expanded")).toBe("false");
  });

  test("o mês é escolhido no filtro, fica no endereço e não repete a coluna do total", async () => {
    const month = {
      ...quarter.accrual,
      months: ["2026-11"],
      revenues: { groups: [], financial: [], totals: ["2700.00"], total: "2700.00" },
      expenses: { groups: [], financial: [], totals: ["1495.50"], total: "1495.50" },
      result: ["1204.50"],
      total: "1204.50",
    };
    const { read } = await open(PAGE, (path) => (path.includes("until=2026-11") ? month : undefined));
    await table();
    expect((await screen.findByLabelText<HTMLInputElement>("Ano")).value).toBe("2026");
    await type("Ver por", "month");
    expect((await screen.findByLabelText<HTMLInputElement>("Mês")).value).toBe("2026-12");
    await type("Mês", "2026-11");
    expect(read).toHaveLength(1);
    await click("Mostrar período");
    expect(window.location.search).toBe(PAGE + "&period=2026-11");
    expect(await lines()).toEqual({
      Receitas: ["2.700,00"],
      Despesas: ["1.495,50"],
      Resultado: ["1.204,50"],
    });
    expect(await columns()).toEqual(["Conta", "11/2026"]);
    expect(heading()).toBe("DRE por competência em 11/2026");
    expect(read.at(-1)).toBe("reports/income-statement?regime=accrual&from=2026-11&until=2026-11");
    // O regime troca sem perder o mês, e o ano do mês volta inteiro.
    await click("Caixa");
    expect(window.location.search).toBe(PAGE + "&regime=cash&period=2026-11");
    await type("Ver por", "year");
    expect((await screen.findByLabelText<HTMLInputElement>("Ano")).value).toBe("2026");
    await click("Mostrar período");
    expect(window.location.search).toBe(PAGE + "&regime=cash&period=2026");
  });

  test("escolher o período não é um cadastro por salvar: sair não pergunta nada", async () => {
    await open(PAGE, undefined, ["reports.open", "treasury.open"]);
    await table();
    await type("Ano", "2025");
    await type("Ver por", "month");
    await click("Tesouraria");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(await screen.findByRole("heading", { level: 1, name: "Tesouraria" })).toBeTruthy();
  });

  test.each(["Informe um período entre 2000 e 2100.", "Dados inválidos."])(
    "o período recusado diz o motivo no filtro, sem número nenhum: %s",
    async (message) => {
      await open(PAGE, (path) => (path.includes("1999") ? refuse(400, message) : undefined));
      await table();
      await type("Ano", "1999");
      await click("Mostrar período");
      expect((await screen.findByRole("alert")).textContent).toBe(message);
      const field = screen.getByLabelText<HTMLInputElement>("Ano");
      expect([field.value, field.getAttribute("aria-invalid")]).toEqual(["1999", "true"]);
      expect(screen.queryByRole("table")).toBeNull();
      expect(screen.queryByRole("button", { name: "Tentar novamente" })).toBeNull();
      expect(screen.queryByText(/^Nenhuma receita/)).toBeNull();
    },
  );

  test("o ano negativo é recusado como ano, e não como um mês vazio", async () => {
    await open(PAGE, (path) => (path.includes("=-5") ? refuse(400, "Dados inválidos.") : undefined));
    await table();
    await type("Ano", "-5");
    await click("Mostrar período");
    expect((await screen.findByRole("alert")).textContent).toBe("Dados inválidos.");
    expect(screen.getByLabelText<HTMLInputElement>("Ano").value).toBe("-5");
  });

  test("a tabela rola na própria caixa, pelo teclado também, e cada valor tem a linha e o mês dele", async () => {
    await open();
    const region = await table();
    expect(region.className).toBe("table-scroll");
    expect(region.tabIndex).toBe(0);
    const headers = within(region).getAllByRole("columnheader");
    expect(headers.map((header) => header.getAttribute("scope"))).toEqual(Array(5).fill("col"));
    expect(headers[1].querySelector("time")?.dateTime).toBe("2026-10");
    for (const header of within(region).getAllByRole("rowheader")) expect(header.getAttribute("scope")).toBe("row");
  });

  test("o valor negativo tem o sinal e um estilo próprio, que se vê mesmo com o sinal sob o nome da conta", async () => {
    await open(PAGE + "&regime=cash");
    const cells = within(await table()).getAllByRole("cell");
    const negative = cells.filter((cell) => cell.textContent?.startsWith("-"));
    expect(negative.length).toBeGreaterThan(0);
    expect(cells.filter((cell) => cell.classList.contains("report-negative"))).toEqual(negative);
  });

  test("a moeda é dita uma vez, junto da tabela e na descrição dela, e não em cada valor", async () => {
    await open();
    const region = await table();
    expect(screen.getByText("Valores em reais")).toBeTruthy();
    expect(within(region).getByRole("table", { description: "Valores em reais" }).textContent).not.toContain("R$");
  });

  test("a empresa sem lançamento vê os zeros e lê que não houve nada", async () => {
    const none = { groups: [], financial: [], totals: ["0.00", "0.00"], total: "0.00" };
    const empty = {
      regime: "accrual",
      months: ["2026-01", "2026-02"],
      revenues: none,
      expenses: none,
      result: ["0.00", "0.00"],
      total: "0.00",
    };
    await open(PAGE, () => empty);
    const status = (await screen.findByText("Nenhuma receita nem despesa neste período.")).closest("[role=status]");
    expect(status?.className).toBe("empty");
    const zeros = ["0,00", "0,00", "0,00"];
    expect(await lines()).toEqual({ Receitas: zeros, Despesas: zeros, Resultado: zeros });
  });

  test("a leitura que falha não mostra número nenhum e tenta de novo, sem perder o foco", async () => {
    let up = false;
    await open(PAGE, () => (up ? undefined : refuse(500)));
    expect((await screen.findByRole("alert")).textContent).toContain("DRE indisponível.");
    expect(screen.queryByRole("table")).toBeNull();
    up = true;
    const retry = await button("Tentar novamente");
    retry.focus();
    await click("Tentar novamente");
    await waitFor(async () => expect((await lines()).Resultado).toHaveLength(4));
    expect(screen.queryByRole("alert")).toBeNull();
    expect(document.activeElement).not.toBe(document.body);
  });
});

test("o DRE aparece no menu só de quem consulta os relatórios, e o endereço dele não abre para os outros", async () => {
  const { read } = await open(PAGE, undefined, ["treasury.open"], "Tesouraria");
  expect(screen.queryByRole("button", { name: "DRE" })).toBeNull();
  expect(read.filter((path) => path.startsWith("reports"))).toEqual([]);
});
