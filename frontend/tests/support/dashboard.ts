import type { components } from "../../packages/shared/src/api/schema";
import { exampleTables } from "./example";

type Dashboard = components["schemas"]["Dashboard"];

const EXAMPLE = "Painel de dezembro de 2026";
/** `1.234,50` do exemplo como o contrato o escreve: `1234.50`. */
const contract = (text: string) => text.replaceAll(".", "").replace(",", ".");

const [figures, accounts, groups, customers, months] = exampleTables(EXAMPLE);

/** Os números do mês no exemplo, pelo nome que têm nele. */
export const exampleFigures = Object.fromEntries(figures.map(([name, value]) => [name, value]));
export const exampleAccounts = accounts.map(([name, balance]) => [name, balance]);
export const exampleGroups = (nature: string) =>
  groups.filter(([of]) => of === nature).map(([, name, value]) => [name, value]);
export const exampleCustomers = customers.map(([name, value]) => [name, value]);
/** Os doze meses, um por linha: o exemplo escreve os nove primeiros, iguais, numa linha só. */
export const exampleMonths = months.flatMap(([month, ...values]) =>
  month.includes(" a ") ? Array.from({ length: 9 }, (_, at) => [`0${at + 1}/2026`, ...values]) : [[month, ...values]],
);

const amounts = (lines: string[][]) => lines.map(([name, value]) => ({ name, amount: contract(value) }));

/** O painel da seção 8 de `docs/qa/fase-2-exemplo.md`, como o servidor o responde em 15/12/2026. */
export const december = {
  regime: "cash",
  month: "2026-12",
  received: contract(exampleFigures.Recebido),
  paid: contract(exampleFigures.Pago),
  result: contract(exampleFigures.Resultado),
  receivable: contract(exampleFigures["A receber no período"]),
  payable: contract(exampleFigures["A pagar no período"]),
  overdueReceivable: contract(exampleFigures["Vencido a receber"]),
  overduePayable: contract(exampleFigures["Vencido a pagar"]),
  balances: {
    items: exampleAccounts
      .filter(([name]) => name !== "Total")
      .map(([name, balance]) => ({ account: { id: name, name, active: true }, balance: contract(balance) })),
    total: contract(exampleAccounts[exampleAccounts.length - 1][1]),
  },
  revenueByGroup: amounts(exampleGroups("Receita")),
  expenseByGroup: amounts(exampleGroups("Despesa")),
  customers: amounts(exampleCustomers),
  evolution: exampleMonths.map(([month, received, paid, result]) => ({
    month: month.split("/").reverse().join("-"),
    received: contract(received),
    paid: contract(paid),
    result: contract(result),
  })),
} satisfies Dashboard;

/** O painel da empresa que ainda não lançou nada. */
export const nothing = {
  ...december,
  received: "0.00",
  paid: "0.00",
  result: "0.00",
  receivable: "0.00",
  payable: "0.00",
  overdueReceivable: "0.00",
  overduePayable: "0.00",
  balances: { items: [], total: "0.00" },
  revenueByGroup: [],
  expenseByGroup: [],
  customers: [],
  evolution: december.evolution.map(({ month }) => ({ month, received: "0.00", paid: "0.00", result: "0.00" })),
} satisfies Dashboard;
