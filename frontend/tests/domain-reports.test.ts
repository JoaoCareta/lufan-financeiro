import { expect, test } from "vitest";
import {
  amountsOf,
  isEmpty,
  isMonthly,
  monthlyPeriod,
  periodText,
  regimeOptions,
  regimeTexts,
  yearlyPeriod,
  type IncomeStatement,
} from "../packages/reports/src/domain/incomeStatement";
import { incomeStatementPath } from "../packages/reports/src/queries";
import { quarter } from "./support/quarter";

test("cada regime tem o nome por extenso, e a competência vem primeiro", () => {
  expect(regimeOptions).toEqual([
    { value: "accrual", label: "Competência" },
    { value: "cash", label: "Caixa" },
  ]);
  expect(regimeTexts.accrual.title).toBe("DRE por competência");
  expect(regimeTexts.cash.title).toBe("DRE por caixa");
  expect(regimeTexts.accrual.explanation).toBe(
    "Cada título conta inteiro no mês a que pertence, pago ou não. Juros, multas e descontos contam no mês da liquidação ou do estorno.",
  );
  expect(regimeTexts.cash.explanation).toBe(
    "Conta o principal do que foi recebido e pago, no mês em que o dinheiro se moveu. Juros, multas e descontos têm linhas próprias: o desconto concedido não diminui a receita, conta como despesa. O estorno diminui o mês em que foi feito.",
  );
});

test("o ano pede os doze meses dele, e o mês, só ele", () => {
  const path = "reports/income-statement?regime=";
  expect(incomeStatementPath("accrual", "2026")).toBe(path + "accrual&from=2026-01&until=2026-12");
  expect(incomeStatementPath("cash", "2026-11")).toBe(path + "cash&from=2026-11&until=2026-11");
  expect(periodText("2026")).toBe("2026");
  expect(periodText("2026-11")).toBe("11/2026");
});

test("de um ano para o mês, vai ao mês corrente se é o ano dele, ou a janeiro; de um mês para o ano, ao ano dele", () => {
  expect(monthlyPeriod("2026", "2026-12-29")).toBe("2026-12");
  expect(monthlyPeriod("2025", "2026-12-29")).toBe("2025-01");
  expect(monthlyPeriod("2025-03", "2026-12-29")).toBe("2025-03");
  expect(yearlyPeriod("2025-03")).toBe("2025");
  expect(yearlyPeriod("2025")).toBe("2025");
});

test("só está vazio o DRE sem nenhum grupo e nenhuma linha financeira", () => {
  const none = { groups: [], financial: [], totals: ["0.00"], total: "0.00" };
  const line = { code: "1.01", name: "Vendas", amounts: ["0.00"], total: "0.00" };
  const group = { name: "Receitas", accounts: [line], totals: ["0.00"], total: "0.00" };
  type Part = Partial<IncomeStatement["revenues"]>;
  const statement = (revenues: Part, expenses: Part) => ({
    revenues: { ...none, ...revenues },
    expenses: { ...none, ...expenses },
  });
  expect(isEmpty(statement({}, {}))).toBe(true);
  // A conta que soma zero teve lançamento, e o relatório não está vazio.
  for (const part of [{ groups: [group] }, { financial: [line] }, { groups: [group], financial: [line] }]) {
    expect(isEmpty(statement(part, {}))).toBe(false);
    expect(isEmpty(statement({}, part))).toBe(false);
  }
});

test("os valores do DRE são os de toda linha, também os das contas de um grupo fechado", () => {
  const inside: string[] = [];
  JSON.stringify(quarter.accrual, (key, value: unknown) => {
    if (typeof value === "string" && /^-?\d+\.\d{2}$/.test(value) && key !== "code") inside.push(value);
    return value;
  });
  expect([...amountsOf(quarter.accrual)].sort()).toEqual(inside.sort());
});

test("só o ano com o mês é um mês; o resto fica no campo do ano, com a recusa do servidor", () => {
  expect(isMonthly("2026-11")).toBe(true);
  for (const other of ["2026", "-5", "2026-1", "12026-11", "2026-111", "2026-"])
    expect(isMonthly(other), other).toBe(false);
});
