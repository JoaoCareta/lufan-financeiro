import type { components } from "@finance/shared/api/schema";
import { minorUnits } from "@finance/shared/format/money";

type Schemas = components["schemas"];
export type Dashboard = Schemas["Dashboard"];
export type DashboardMonth = Schemas["DashboardMonth"];

/** Uma linha de uma lista do painel: o nome e o valor. */
export type NamedAmount = { name: string; amount: string };

/** O mês do dia [today]: `2026-12`. */
export const currentMonth = (today: string) => today.replace(/-\d+$/, "");

/** A linha sem nome é a dos grupos além dos seis maiores, somados pelo servidor. */
export const namedGroups = (groups: Schemas["DashboardGroup"][]): NamedAmount[] =>
  groups.map(({ name, amount }) => ({ name: name ?? "Demais", amount }));

/** Sem nada recebido nem pago em mês nenhum, não há barra para desenhar. */
export const hasMovement = (evolution: DashboardMonth[]) =>
  evolution.some(({ received, paid }) => minorUnits(received) !== 0n || minorUnits(paid) !== 0n);
