import type { components } from "@finance/shared/api/schema";
import { difference, minorUnits } from "@finance/shared/format/money";

type Schemas = components["schemas"];
export type CashFlow = Schemas["CashFlowReport"];
type Day = Schemas["CashFlowReportDay"];

/** O período pedido, do primeiro ao último dia. */
export type Period = { from: string; until: string };

/** Uma linha do fluxo: a de um dia ou, sem data, a do vencido a pagar. */
export type FlowRow = Omit<Day, "date"> & { date: string | null };

/** O mês do dia [today], do primeiro ao último dia. */
export function monthOf(today: string): Period {
  const [year, month] = today.split("-");
  const last = new Date(Date.UTC(Number(year), Number(month), 0)).toISOString();
  return { from: `${year}-${month}-01`, until: last.split("T")[0] };
}

/** Só no período que já acabou o saldo do fim é um fato; nos outros, é previsão. */
export const isPast = ({ today }: CashFlow, { until }: Period) => until < today;

/** O saldo inicial do período que só começa depois de hoje já vem sem o vencido a pagar. */
export const openingWithoutOverdue = ({ today, overduePayable }: CashFlow, { from }: Period) =>
  from > today && minorUnits(overduePayable) !== 0n;

/**
 * Os dias e, no período que contém hoje, o vencido a pagar logo depois dele: é dali em diante que ele sai do saldo. Havendo
 * vencido a pagar, o servidor manda o dia de hoje mesmo sem valor nenhum.
 */
export function flowRows({ today, overduePayable, days }: CashFlow): FlowRow[] {
  const past = days.filter(({ date }) => date <= today);
  const last = past.at(-1);
  if (last?.date !== today || minorUnits(overduePayable) === 0n) return days;
  const overdue = {
    date: null,
    forecast: true,
    opened: "0.00",
    inflow: "0.00",
    outflow: overduePayable,
    balance: difference(last.balance, overduePayable),
  };
  return [...past, overdue, ...days.slice(past.length)];
}
