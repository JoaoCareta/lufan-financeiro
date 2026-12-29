import type { components } from "@finance/shared/api/schema";
import { formatMonth } from "@finance/shared/format/dates";
import { currentMonth } from "./dashboard";

type Schemas = components["schemas"];
/** Como o relatório conta: por competência (`accrual`) ou por caixa (`cash`). */
export type Regime = Schemas["Regime"];
export type IncomeStatement = Schemas["IncomeStatement"];
export type StatementSection = Schemas["IncomeStatementSection"];
export type StatementGroup = Schemas["IncomeStatementGroup"];

type RegimeTexts = { name: string; title: string; explanation: string };

/** O regime novo do contrato não compila até ter nome aqui. */
export const regimeTexts: Record<Regime, RegimeTexts> = {
  accrual: {
    name: "Competência",
    title: "DRE por competência",
    explanation:
      "Cada título conta inteiro no mês a que pertence, pago ou não. " +
      "Juros, multas e descontos contam no mês da liquidação ou do estorno.",
  },
  cash: {
    name: "Caixa",
    title: "DRE por caixa",
    explanation:
      "Conta o principal do que foi recebido e pago, no mês em que o dinheiro se moveu. " +
      "Juros, multas e descontos têm linhas próprias: o desconto concedido não diminui a receita, conta como despesa. " +
      "O estorno diminui o mês em que foi feito.",
  },
};

export const regimeOptions = (Object.keys(regimeTexts) as Regime[]).map((value) => ({
  value,
  label: regimeTexts[value].name,
}));

/** O período é um mês, `2026-11`, ou um ano, `2026`. */
export const isMonthly = (period: string) => /^\d{4}-\d{2}$/.test(period);

export const periodText = formatMonth;

export const yearlyPeriod = (period: string) => period.split("-")[0];

/** O mês em que se passa a ver o ano [period]: o de [today], se é o ano dele, ou janeiro. */
export function monthlyPeriod(period: string, today: string) {
  if (isMonthly(period)) return period;
  return today.startsWith(period) ? currentMonth(today) : period + "-01";
}

/** Todo valor do DRE, também os das contas de um grupo fechado: a largura das colunas não muda quando ele abre. */
export function amountsOf({ revenues, expenses, result, total }: IncomeStatement): string[] {
  const ofSection = ({ groups, financial, totals, total }: StatementSection) => [
    ...totals,
    total,
    ...groups.flatMap((group) => [...group.totals, group.total]),
    ...[...groups.flatMap(({ accounts }) => accounts), ...financial].flatMap((line) => [...line.amounts, line.total]),
  ];
  return [...result, total, ...ofSection(revenues), ...ofSection(expenses)];
}

/** Nenhum lançamento no período: a conta que soma zero, de um pagamento estornado, ainda é um. */
export const isEmpty = ({ revenues, expenses }: Pick<IncomeStatement, "revenues" | "expenses">) =>
  [revenues, expenses].every(({ groups, financial }) => groups.length + financial.length === 0);
