import type { components } from "../../packages/shared/src/api/schema";
import { exampleRows } from "./example";

type Report = components["schemas"]["CashFlowReport"];

/** Uma linha: o dia, os valores que ele tem e o saldo depois deles. */
const day = (date: string, balance: string, values: Partial<Report["days"][number]>): Report["days"][number] => ({
  date,
  forecast: false,
  opened: "0.00",
  inflow: "0.00",
  outflow: "0.00",
  balance,
  ...values,
});
const inflow = (date: string, value: string, balance: string) => day(date, balance, { inflow: value });
const outflow = (date: string, value: string, balance: string) => day(date, balance, { outflow: value });
const forecast = (line: Report["days"][number]) => ({ ...line, forecast: true });

const november = [
  outflow("2026-11-05", "1200.00", "9613.33"),
  inflow("2026-11-10", "850.00", "10463.33"),
  day("2026-11-16", "12463.33", { opened: "2000.00" }),
  outflow("2026-11-18", "700.00", "11763.33"),
  inflow("2026-11-20", "200.00", "11963.33"),
  outflow("2026-11-25", "150.00", "11813.33"),
];
const today = [inflow("2026-12-15", "1300.00", "11867.33"), forecast(inflow("2026-12-15", "500.00", "12367.33"))];

/** Os fluxos das seções 5 a 7 de `docs/qa/fase-2-exemplo.md`, como o servidor os responde em 15/12/2026, e o de um dia só, hoje. */
export const flows = {
  acrossToday: {
    regime: "cash",
    today: "2026-12-15",
    opening: "10813.33",
    overduePayable: "545.50",
    days: [
      ...november,
      inflow("2026-12-01", "700.00", "12513.33"),
      outflow("2026-12-03", "850.00", "11663.33"),
      inflow("2026-12-05", "140.00", "11803.33"),
      outflow("2026-12-07", "1236.00", "10567.33"),
      ...today,
      forecast(inflow("2026-12-20", "333.34", "12155.17")),
      forecast(outflow("2026-12-22", "180.00", "11975.17")),
    ],
    closing: "11975.17",
    overdueReceivable: "900.00",
    closingIfCollected: "12875.17",
  },
  past: {
    regime: "cash",
    today: "2026-12-15",
    opening: "10500.00",
    overduePayable: "0.00",
    days: [
      inflow("2026-10-15", "400.00", "10900.00"),
      inflow("2026-10-20", "333.33", "11233.33"),
      outflow("2026-10-30", "420.00", "10813.33"),
      ...november,
    ],
    closing: "11813.33",
    overdueReceivable: "0.00",
    closingIfCollected: "11813.33",
  },
  future: {
    regime: "cash",
    today: "2026-12-15",
    opening: "11975.17",
    overduePayable: "545.50",
    days: [
      forecast(outflow("2027-01-05", "1200.00", "10775.17")),
      forecast(inflow("2027-01-08", "600.00", "11375.17")),
    ],
    closing: "11375.17",
    overdueReceivable: "900.00",
    closingIfCollected: "12275.17",
  },
  onlyToday: {
    regime: "cash",
    today: "2026-12-15",
    opening: "10567.33",
    overduePayable: "545.50",
    days: today,
    closing: "11821.83",
    overdueReceivable: "900.00",
    closingIfCollected: "12721.83",
  },
} satisfies Record<string, Report>;

/**
 * As linhas da tabela do exemplo na seção [title], como a tela as mostra: o dia com o tipo e, embaixo dele, o saldo das contas
 * novas quando há; depois, entradas, saídas e saldo.
 */
export const exampleFlow = (title: string) =>
  exampleRows(title).map(([date, kind, opened, inflow, outflow, balance]) => {
    const note = opened === "0,00" ? "" : `Saldo inicial de contas novas: ${opened}`;
    return [date + (kind === "previsto" ? " Previsto" : " Realizado") + note, inflow, outflow, balance];
  });
