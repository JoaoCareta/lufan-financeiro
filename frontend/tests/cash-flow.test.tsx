import { act, fireEvent, screen, waitFor, within } from "@testing-library/react";
import { beforeEach, describe, expect, test, vi } from "vitest";
import { exampleFlow, flows } from "./support/cashFlow";
import { click, openReport, plain, type } from "./support/openReport";
import { refuse } from "./support/serverTexts";

const PAGE = "?page=cashFlow";
const ACROSS = PAGE + "&from=2026-11-01&until=2026-12-31";
const PAST = PAGE + "&from=2026-10-01&until=2026-11-30";
const FUTURE = PAGE + "&from=2027-01-01&until=2027-01-31";
const TODAY = PAGE + "&from=2026-12-15&until=2026-12-15";
const ALL = ["reports.open", "treasury.open", "treasury.data.balances"];

/** A tela aberta em [address], com o fluxo que o exemplo dá para o período pedido. */
const open = (address = ACROSS, answer: (path: string) => unknown = () => undefined, actions = ALL) =>
  openReport({
    address,
    title: "Fluxo de caixa",
    actions,
    answer: (path) => {
      const example: Record<string, unknown> = {
        "2026-11-01": flows.acrossToday,
        "2026-10-01": flows.past,
        "2027-01-01": flows.future,
        "2026-12-15": flows.onlyToday,
      };
      const from = new URLSearchParams(path.split("?")[1]).get("from");
      return (
        answer(path) ?? (path.startsWith("reports/cash-flow") ? (example[from ?? ""] ?? flows.onlyToday) : undefined)
      );
    },
  });

const table = () => screen.findByRole("region", { name: "Fluxo de caixa dia a dia" });
/** Cada linha da tabela: o nome dela e as células. */
const lines = async () =>
  within(await table())
    .getAllByRole("row")
    .slice(1)
    .map((row) => [...row.children].map((cell) => plain(cell.textContent)));
const columns = async () =>
  within(await table())
    .getAllByRole("columnheader")
    .map((header) => header.textContent);
const heading = async () => plain((await screen.findByRole("heading", { level: 2 })).textContent);
const highlight = () => plain(screen.getByText(/^Saldo (previsto|final) em/).textContent);
/** Os números ao lado do saldo destacado, com o nome de cada um. */
const beside = () =>
  within(screen.getByRole("main"))
    .queryAllByRole("term")
    .map((term) => [term.textContent, plain(term.nextElementSibling?.textContent)]);

beforeEach(() => void vi.useFakeTimers({ toFake: ["Date"], now: new Date("2026-12-15T15:00:00Z") }));

describe("fluxo de caixa", () => {
  test("o período que atravessa hoje é o do exemplo, linha por linha, com o vencido a pagar logo depois de hoje", async () => {
    await open();
    expect(await heading()).toBe("Fluxo de caixa de 01/11/2026 a 31/12/2026");
    expect(screen.getByText(/^Por caixa: /).textContent).toContain(
      "O estorno não muda o valor original: no dia em que foi feito, o de um recebimento é uma saída, e o de um pagamento, uma entrada.",
    );
    expect(await columns()).toEqual(["Dia", "Entradas", "Saídas", "Saldo"]);
    expect((await lines())[3][0]).toBe("16/11/2026 RealizadoSaldo inicial de contas novas: 2.000,00");
    expect(await lines()).toEqual([
      ["Saldo inicial", "", "", "10.813,33"],
      ...exampleFlow("Fluxo de caixa que atravessa hoje"),
      ["Saldo previsto", "", "", "11.975,17"],
    ]);
  });

  test("o saldo previsto vem em destaque, com os atrasados embaixo dele e fora dele", async () => {
    await open();
    await table();
    expect(highlight()).toBe("Saldo previsto em 31/12/2026R$ 11.975,17");
    expect(beside()).toEqual([
      ["Vencido a receber", "R$ 900,00"],
      ["Saldo se os atrasados pagarem", "R$ 12.875,17"],
    ]);
  });

  test("sem vencido a receber, há um saldo só", async () => {
    const flow = { ...flows.acrossToday, overdueReceivable: "0.00", closingIfCollected: "11975.17" };
    await open(ACROSS, (path) => (path.startsWith("reports") ? flow : undefined));
    await table();
    expect(highlight()).toBe("Saldo previsto em 31/12/2026R$ 11.975,17");
    expect(beside()).toEqual([]);
    expect(screen.queryByText(/atrasados/)).toBeNull();
  });

  test("o período que já acabou tem um saldo final, e nada nele é previsto", async () => {
    await open(PAST);
    expect(await lines()).toEqual([
      ["Saldo inicial", "", "", "10.500,00"],
      ...exampleFlow("Fluxo de caixa só no passado"),
      ["Saldo final", "", "", "11.813,33"],
    ]);
    expect(highlight()).toBe("Saldo final em 30/11/2026R$ 11.813,33");
    expect(beside()).toEqual([]);
    expect(screen.queryByText(/previsto/i)).toBeNull();
  });

  test("no período que começa depois de hoje, o saldo inicial diz que já vem sem o vencido a pagar", async () => {
    await open(FUTURE);
    expect(await lines()).toEqual([
      ["Saldo inicialJá descontado o vencido a pagar: 545,50", "", "", "11.975,17"],
      ...exampleFlow("Fluxo de caixa só no futuro"),
      ["Saldo previsto", "", "", "11.375,17"],
    ]);
    expect(beside()).toEqual([
      ["Vencido a receber", "R$ 900,00"],
      ["Saldo se os atrasados pagarem", "R$ 12.275,17"],
    ]);
  });

  test("no período que termina hoje, o saldo previsto é o do servidor, e o vencido a pagar explica a diferença", async () => {
    await open(TODAY);
    expect(await lines()).toEqual([
      ["Saldo inicial", "", "", "10.567,33"],
      ["15/12/2026, hoje Realizado", "1.300,00", "0,00", "11.867,33"],
      ["15/12/2026, hoje Previsto", "500,00", "0,00", "12.367,33"],
      ["Vencido a pagar Previsto", "0,00", "545,50", "11.821,83"],
      ["Saldo previsto", "", "", "11.821,83"],
    ]);
    expect(highlight()).toBe("Saldo previsto em 15/12/2026R$ 11.821,83");
  });

  test("o menu abre o mês corrente, e o período escolhido fica no endereço", async () => {
    const { read } = await open(PAGE);
    await table();
    expect(read).toEqual(["reports/cash-flow?from=2026-12-01&until=2026-12-31"]);
    expect(screen.getByLabelText<HTMLInputElement>("De").value).toBe("2026-12-01");
    expect(screen.getByLabelText<HTMLInputElement>("Até").value).toBe("2026-12-31");
    expect(screen.getByLabelText<HTMLInputElement>("Até").required).toBe(true);
    await type("De", "2026-10-01");
    await type("Até", "2026-11-30");
    expect(read).toHaveLength(1);
    await click("Mostrar período");
    expect(await heading()).toBe("Fluxo de caixa de 01/10/2026 a 30/11/2026");
    expect(window.location.search).toBe(PAST);
    expect(read.at(-1)).toBe("reports/cash-flow?from=2026-10-01&until=2026-11-30");
  });

  test("escolher o período não é um cadastro por salvar: sair não pergunta nada", async () => {
    await open(ACROSS, undefined, [...ALL, "chart.open"]);
    await table();
    await type("De", "2026-10-01");
    await click("Plano de contas");
    expect(screen.queryByRole("dialog")).toBeNull();
    expect(await screen.findByRole("heading", { level: 1, name: "Plano de contas" })).toBeTruthy();
  });

  test.each([
    "A data inicial não pode ser posterior à data final.",
    "Informe um período entre 2000 e 2100.",
    "O período máximo é de 12 meses.",
    "Dados inválidos.",
  ])("o período recusado diz o motivo no filtro, sem número nenhum: %s", async (message) => {
    await open(ACROSS, (path) => (path.startsWith("reports") ? refuse(400, message) : undefined));
    expect((await screen.findByRole("alert")).textContent).toBe(message);
    for (const label of ["De", "Até"]) expect(screen.getByLabelText(label).getAttribute("aria-invalid")).toBe("true");
    expect(screen.queryByRole("table")).toBeNull();
    expect(screen.queryByText(/^Saldo/)).toBeNull();
    expect(screen.queryByRole("button", { name: "Tentar novamente" })).toBeNull();
  });

  test("o período sem valor nenhum diz isso e mostra o saldo", async () => {
    const flow = { ...flows.past, days: [], closing: "10500.00", closingIfCollected: "10500.00" };
    await open(PAST, (path) => (path.startsWith("reports") ? flow : undefined));
    expect(await screen.findByText("Nenhum valor neste período.")).toBeTruthy();
    expect(await lines()).toEqual([
      ["Saldo inicial", "", "", "10.500,00"],
      ["Saldo final", "", "", "10.500,00"],
    ]);
  });

  test("a leitura que falha não mostra número nenhum e tenta de novo, sem perder o foco", async () => {
    let up = false;
    await open(ACROSS, (path) => (path.startsWith("reports") && !up ? refuse(500) : undefined));
    expect(await screen.findByText("Fluxo de caixa indisponível.")).toBeTruthy();
    expect(screen.queryByRole("table")).toBeNull();
    up = true;
    const retry = screen.getByRole("button", { name: "Tentar novamente" });
    retry.focus();
    await act(async () => void fireEvent.click(retry));
    expect((await table()).closest(".stack")).toBe(document.activeElement);
  });

  test("quem não vê os saldos lê por quê, e a tela não pede o que o servidor recusaria", async () => {
    const { read } = await open(PAGE, undefined, ["reports.open", "treasury.open"]);
    expect(await screen.findByText("Sem permissão para ver saldos e extratos.")).toBeTruthy();
    expect(read).toEqual([]);
    expect(screen.queryByRole("search")).toBeNull();
  });

  test("quem deixa de ver os saldos com a tela aberta lê o mesmo, e não que o relatório falhou", async () => {
    let denied = false;
    const { allow } = await open(ACROSS, (path) => (denied && path.startsWith("reports") ? refuse(403) : undefined));
    await table();
    denied = true;
    allow(["reports.open", "treasury.open"]);
    await type("De", "2026-10-01");
    await click("Mostrar período");
    expect(await screen.findByText("Sem permissão para ver saldos e extratos.")).toBeTruthy();
    await waitFor(() => expect(screen.queryByText("Fluxo de caixa indisponível.")).toBeNull());
    expect(screen.queryByRole("table")).toBeNull();
  });

  test("a tabela rola na própria caixa, pelo teclado também, e diz a moeda uma vez", async () => {
    await open();
    const region = await table();
    expect([region.className, region.tabIndex]).toEqual(["table-scroll", 0]);
    expect(within(region).getByRole("table", { description: "Valores em reais" }).textContent).not.toContain("R$");
    for (const header of within(region).getAllByRole("columnheader")) expect(header.getAttribute("scope")).toBe("col");
    for (const header of within(region).getAllByRole("rowheader")) expect(header.getAttribute("scope")).toBe("row");
  });
});

test("sem consultar os relatórios, o fluxo não está no menu, e o endereço dele abre a primeira tela liberada", async () => {
  await openReport({
    address: PAGE,
    title: "Tesouraria",
    actions: ["treasury.open", "treasury.data.balances"],
    answer: () => undefined,
  });
  expect(screen.queryByRole("button", { name: "Fluxo de caixa" })).toBeNull();
  expect(window.location.search).toBe("?page=treasury");
});
