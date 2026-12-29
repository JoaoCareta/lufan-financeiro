import { expect, test } from "vitest";
import { flowRows, isPast, monthOf, openingWithoutOverdue } from "../packages/reports/src/domain/cashFlow";
import { cashFlowPath } from "../packages/reports/src/queries";
import { flows } from "./support/cashFlow";

test("sem período no endereço, vale o mês corrente inteiro, também o de fevereiro e o de dezembro", () => {
  expect(monthOf("2026-12-15")).toEqual({ from: "2026-12-01", until: "2026-12-31" });
  expect(monthOf("2027-02-28")).toEqual({ from: "2027-02-01", until: "2027-02-28" });
  expect(monthOf("2028-02-01")).toEqual({ from: "2028-02-01", until: "2028-02-29" });
});

test("a leitura leva as duas datas", () => {
  expect(cashFlowPath({ from: "2026-11-01", until: "2026-12-31" })).toBe(
    "reports/cash-flow?from=2026-11-01&until=2026-12-31",
  );
});

test("o vencido a pagar vem logo depois das linhas de hoje, e o saldo dele explica a diferença", () => {
  const rows = flowRows(flows.acrossToday);
  expect(rows).toHaveLength(flows.acrossToday.days.length + 1);
  expect(rows.slice(11, 14)).toEqual([
    flows.acrossToday.days[11],
    {
      date: null,
      forecast: true,
      opened: "0.00",
      inflow: "0.00",
      outflow: "545.50",
      balance: "11821.83",
    },
    flows.acrossToday.days[12],
  ]);
  expect(flowRows(flows.onlyToday).at(-1)?.balance).toBe(flows.onlyToday.closing);
});

test("sem vencido a pagar, no passado e no futuro, as linhas são só os dias", () => {
  expect(flowRows({ ...flows.acrossToday, overduePayable: "0.00" })).toBe(flows.acrossToday.days);
  for (const flow of [flows.past, flows.future, { ...flows.past, overduePayable: "545.50" }])
    expect(flowRows(flow)).toBe(flow.days);
});

test("o saldo inicial só vem sem o vencido a pagar no período que começa depois de hoje", () => {
  const next = { from: "2026-12-16", until: "2026-12-31" };
  expect(openingWithoutOverdue(flows.future, next)).toBe(true);
  expect(openingWithoutOverdue({ ...flows.future, overduePayable: "0.00" }, next)).toBe(false);
  expect(openingWithoutOverdue(flows.onlyToday, { from: "2026-12-15", until: "2026-12-15" })).toBe(false);
});

test("o período que termina hoje ainda é previsão; o que terminou ontem, não", () => {
  expect(isPast(flows.onlyToday, { from: "2026-12-15", until: "2026-12-15" })).toBe(false);
  expect(isPast(flows.past, { from: "2026-12-01", until: "2026-12-14" })).toBe(true);
});
