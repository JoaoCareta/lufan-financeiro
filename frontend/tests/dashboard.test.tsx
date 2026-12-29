import { act, fireEvent, screen, within } from "@testing-library/react";
import { beforeEach, describe, expect, test, vi } from "vitest";
import { checkNotNull } from "./support/checkNotNull";
import {
  december,
  exampleAccounts,
  exampleCustomers,
  exampleFigures,
  exampleGroups,
  exampleMonths,
  nothing,
} from "./support/dashboard";
import { click, openReport, plain, type } from "./support/openReport";
import { refuse } from "./support/serverTexts";

const PAGE = "?page=dashboard";
const ALL = ["reports.open", "treasury.open", "treasury.data.balances", "parties.open"];

/** O painel aberto em [address], com o que [answer] der ou, se não der nada, com o do exemplo. */
const open = (answer: (path: string) => unknown = () => undefined, address = PAGE, actions = ALL) =>
  openReport({
    address,
    title: "Painel",
    actions,
    answer: (path) => answer(path) ?? (path.startsWith("reports/dashboard") ? december : undefined),
  });
const openWith = (dashboard: object) => open((path) => (path.startsWith("reports") ? dashboard : undefined));

const table = (name: string) => screen.findByRole("region", { name });
/** As linhas de uma tabela, sem o cabeçalho: o nome e os valores. */
const lines = async (name: string) =>
  within(await table(name))
    .getAllByRole("row")
    .slice(1)
    .map((row) => [...row.children].map((cell) => plain(cell.textContent)));
/** Os números fora das tabelas, com o nome de cada um. */
const figures = () =>
  Object.fromEntries(
    within(screen.getByRole("main"))
      .getAllByRole("term")
      .map((term) => [term.textContent, plain(term.nextElementSibling?.textContent)]),
  );
/** Onde a barra começa e quanto ela mede, em centésimos da escala do gráfico. */
const placeOf = (bar: Element | null) => {
  const { style } = checkNotNull(bar as HTMLElement | null, "barra");
  return [style.getPropertyValue("--from"), style.getPropertyValue("--size")].map(Number);
};
const barOf = async (name: string, line: string) =>
  placeOf(
    within(await table(name))
      .getByRole("rowheader", { name: line })
      .querySelector(".chart-bar"),
  );

beforeEach(() => void vi.useFakeTimers({ toFake: ["Date"], now: new Date("2026-12-15T15:00:00Z") }));

describe("painel", () => {
  test("todo número é o do exemplo conferido à mão, com o regime por extenso", async () => {
    await open();
    expect(plain((await screen.findByRole("heading", { level: 2 })).textContent)).toBe("Painel de 12/2026");
    expect(screen.getByText(/^Por caixa: /)).toBeTruthy();
    const reais = (name: string) => checkNotNull(exampleFigures[name], name).replace(/^(-?)/, "$1R$ ");
    expect(figures()).toEqual({
      Recebido: reais("Recebido"),
      Pago: reais("Pago"),
      Resultado: reais("Resultado"),
      "A receber no mês": reais("A receber no período"),
      "A pagar no mês": reais("A pagar no período"),
      "Vencido a receber": reais("Vencido a receber"),
      "Vencido a pagar": reais("Vencido a pagar"),
    });
    expect(await lines("Recebido e pago em cada mês")).toEqual(exampleMonths);
    expect(await lines("Receitas por grupo")).toEqual(exampleGroups("Receita"));
    expect(await lines("Despesas por grupo")).toEqual(exampleGroups("Despesa"));
    expect(await lines("Clientes que mais pagaram")).toEqual(exampleCustomers);
    expect(await lines("Saldo das contas")).toEqual(exampleAccounts);
  });

  test("o vencido e os saldos são os de hoje em qualquer mês, e a tela avisa que o vencido não se soma ao do mês", async () => {
    await open(
      (path) => (path.startsWith("reports") ? { ...december, month: "2026-10" } : undefined),
      PAGE + "&month=2026-10",
    );
    expect(await screen.findByRole("heading", { name: "Vencido até hoje" })).toBeTruthy();
    expect(screen.getByRole("heading", { name: "Saldo das contas hoje" })).toBeTruthy();
    expect(
      screen.getByText(
        "De qualquer mês: não muda com o mês escolhido. O título que vence no mês e já passou do dia está também em " +
          "“Em aberto no mês”, e por isso os dois não se somam.",
      ),
    ).toBeTruthy();
  });

  test("o gráfico dos meses tem o recebido e o pago de cada um, na mesma escala, com nome além da cor", async () => {
    await open();
    const chart = await screen.findByRole("img", { name: /^Gráfico do recebido e do pago em cada mês/ });
    const months = [...chart.querySelectorAll(".chart-month")];
    expect(months).toHaveLength(12);
    // De 0 a 3 mil: outubro recebeu 733,33 e pagou 420,00.
    expect([...months[9].querySelectorAll(".chart-bar")].map(placeOf)).toEqual([
      [0, 24.44],
      [0, 14],
    ]);
    expect(plain(months[10].getAttribute("title"))).toBe(
      "11/2026: recebido R$ 1.050,00, pago R$ 2.050,00, resultado -R$ 1.000,00",
    );
    const legend = checkNotNull(chart.closest("figure")?.querySelector("figcaption"), "legenda");
    expect([...legend.children].map((entry) => entry.textContent)).toEqual(["Recebido", "Pago"]);
  });

  test("o mês em que os estornos passam do recebido tem a barra para baixo do zero", async () => {
    const evolution = december.evolution.map((line) =>
      line.month === "2026-12" ? { ...line, received: "-500.00", paid: "1500.00", result: "-2000.00" } : line,
    );
    await openWith({ ...december, evolution });
    const chart = await screen.findByRole("img");
    const [received, paid] = checkNotNull([...chart.querySelectorAll(".chart-month")].at(-1), "mês").querySelectorAll(
      ".chart-bar",
    );
    // De -1 mil a 3 mil: o zero está a um quarto da altura.
    expect([placeOf(received), placeOf(paid)]).toEqual([
      [12.5, 12.5],
      [25, 37.5],
    ]);
    expect([received, paid].map((bar) => bar.classList.contains("chart-below"))).toEqual([true, false]);
  });

  test("a barra de cada grupo e de cada cliente sai do zero para o lado do sinal", async () => {
    await open();
    // As receitas e as despesas usam a mesma escala, de -1 mil a 1,5 mil.
    expect(await barOf("Receitas por grupo", "Receita operacional")).toEqual([40, 21.33]);
    expect(await barOf("Despesas por grupo", "Despesas fixas")).toEqual([40, 48]);
    expect(await barOf("Despesas por grupo", "Despesas variáveis")).toEqual([12, 28]);
    expect(await barOf("Clientes que mais pagaram", "Cliente Bromélia")).toEqual([5, 28.33]);
  });

  test("os grupos além dos seis maiores são a linha Demais, no fim, também negativa", async () => {
    const group = (name: string | null, amount: string) => ({ name, amount });
    await openWith({ ...december, revenueByGroup: [group("Demais", "10.00"), group(null, "-4.00")] });
    expect(await lines("Receitas por grupo")).toEqual([
      ["Demais", "10,00"],
      ["Demais", "-4,00"],
    ]);
  });

  test("sem a permissão dos saldos ou dos clientes, o bloco não aparece", async () => {
    await openWith({ ...december, balances: null, customers: null });
    await table("Receitas por grupo");
    expect(screen.queryByRole("heading", { name: /Saldo|Clientes/ })).toBeNull();
    expect(screen.queryByRole("region", { name: /Saldo|Clientes/ })).toBeNull();
    expect(screen.queryByText(/Nenhum/)).toBeNull();
  });

  test("a empresa sem lançamento vê zeros e lê o que falta em cada bloco, sem gráfico", async () => {
    await openWith(nothing);
    expect(await lines("Recebido e pago em cada mês")).toEqual(
      december.evolution.map(({ month }) => [month.split("-").reverse().join("/"), "0,00", "0,00", "0,00"]),
    );
    expect(Object.values(figures())).toEqual(Array.from({ length: 7 }, () => "R$ 0,00"));
    for (const text of [
      "Nenhum valor recebido nem pago nestes doze meses.",
      "Nenhuma receita recebida neste mês.",
      "Nenhuma despesa paga neste mês.",
      "Nenhum cliente pagou neste mês.",
      "Nenhuma conta na tesouraria.",
    ])
      expect(screen.getByText(text)).toBeTruthy();
    expect(screen.queryByRole("img")).toBeNull();
    expect(screen.getAllByRole("table")).toHaveLength(1);
  });

  test("a conta inativa entra no total e diz que está inativa", async () => {
    const [first, ...others] = december.balances.items;
    const items = [{ ...first, account: { ...first.account, active: false } }, ...others];
    await openWith({ ...december, balances: { ...december.balances, items } });
    expect((await lines("Saldo das contas"))[0]).toEqual(["Banco Exemplo Inativa", "7.877,33"]);
  });

  test("o menu abre o mês corrente, e o mês escolhido fica no endereço", async () => {
    const { read } = await open();
    await table("Receitas por grupo");
    expect(read).toEqual(["reports/dashboard?month=2026-12"]);
    expect(screen.getByLabelText<HTMLInputElement>("Mês").value).toBe("2026-12");
    await type("Mês", "2026-11");
    expect(read).toHaveLength(1);
    await click("Mostrar mês");
    expect(window.location.search).toBe(PAGE + "&month=2026-11");
    expect(read.at(-1)).toBe("reports/dashboard?month=2026-11");
  });

  test.each(["Informe um período entre 2000 e 2100.", "Dados inválidos."])(
    "o mês recusado diz o motivo no filtro, sem número nenhum: %s",
    async (message) => {
      await open((path) => (path.startsWith("reports") ? refuse(400, message) : undefined), PAGE + "&month=1999-01");
      expect((await screen.findByRole("alert")).textContent).toBe(message);
      expect(screen.getByLabelText("Mês").getAttribute("aria-invalid")).toBe("true");
      expect(within(screen.getByRole("main")).queryByRole("term")).toBeNull();
      expect(screen.queryByRole("table")).toBeNull();
    },
  );

  test("a leitura que falha não mostra número nenhum e tenta de novo, sem perder o foco", async () => {
    let up = false;
    await open((path) => (path.startsWith("reports") && !up ? refuse(500) : undefined));
    expect(await screen.findByText("Painel indisponível.")).toBeTruthy();
    expect(screen.queryByRole("table")).toBeNull();
    up = true;
    const retry = screen.getByRole("button", { name: "Tentar novamente" });
    retry.focus();
    await act(async () => void fireEvent.click(retry));
    await table("Receitas por grupo");
    expect(document.activeElement?.className).toBe("stack");
  });
});

test("sem consultar os relatórios, o painel não está no menu, e o endereço dele abre a primeira tela liberada", async () => {
  await openReport({ address: PAGE, title: "Tesouraria", actions: ["treasury.open"], answer: () => undefined });
  expect(screen.queryByRole("button", { name: "Painel" })).toBeNull();
  expect(window.location.search).toBe("?page=treasury");
});
