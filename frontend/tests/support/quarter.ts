import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import type { components } from "../../packages/shared/src/api/schema";
import { checkNotNull } from "./checkNotNull";

type Schemas = components["schemas"];

/** Os valores de uma linha, na ordem dos meses, com o total no fim. */
const values = (text: string) => {
  const all = text.split(" ");
  return { months: all.slice(0, -1), total: checkNotNull(all.at(-1), "total") };
};
/** A conta vem como o exemplo a escreve, com o código na frente; a linha financeira não tem código. */
const line = (title: string, text: string): Schemas["IncomeStatementLine"] => {
  const { months, total } = values(text);
  const [, code = null, name] = checkNotNull(/^(?:(\d\S*) )?(.+)$/.exec(title), title);
  return { code, name, amounts: months, total };
};
const group = (
  name: string,
  text: string,
  accounts: Schemas["IncomeStatementLine"][],
): Schemas["IncomeStatementGroup"] => {
  const { months, total } = values(text);
  return { name, accounts, totals: months, total };
};
const section = (
  text: string,
  groups: Schemas["IncomeStatementGroup"][],
  financial: Schemas["IncomeStatementLine"][],
): Schemas["IncomeStatementSection"] => {
  const { months, total } = values(text);
  return { groups, financial, totals: months, total };
};

/** O trimestre de `docs/qa/fase-2-exemplo.md`, como o servidor o responde nos dois regimes. */
export const quarter: Record<Schemas["Regime"], Schemas["IncomeStatement"]> = {
  accrual: {
    regime: "accrual",
    months: ["2026-10", "2026-11", "2026-12"],
    revenues: section(
      "1030.00 2700.00 606.67 4336.67",
      [
        group("Outras receitas", "0.00 0.00 600.00 600.00", [
          line("1.10 Locação de equipamentos", "0.00 0.00 600.00 600.00"),
        ]),
        group("Receita operacional", "1000.00 2700.00 0.00 3700.00", [
          line("1.01 Vendas", "1000.00 1800.00 0.00 2800.00"),
          line("1.02 Serviços", "0.00 900.00 0.00 900.00"),
        ]),
      ],
      [line("Juros e multas recebidos", "0.00 0.00 6.67 6.67"), line("Descontos obtidos", "30.00 0.00 0.00 30.00")],
    ),
    expenses: section(
      "2100.00 1495.50 1366.00 4961.50",
      [
        group("Despesas fixas", "1200.00 1350.00 1200.00 3750.00", [
          line("2.01 Aluguel", "1200.00 1200.00 1200.00 3600.00"),
          line("2.02 Internet", "0.00 150.00 0.00 150.00"),
        ]),
        group("Despesas variáveis", "900.00 95.50 180.00 1175.50", [
          line("3.01 Fornecedores", "900.00 0.00 0.00 900.00"),
          line("3.02 Fretes", "0.00 95.50 180.00 275.50"),
        ]),
      ],
      [line("Juros e multas pagos", "0.00 0.00 36.00 36.00"), line("Descontos concedidos", "0.00 50.00 -50.00 0.00")],
    ),
    result: ["-1070.00", "1204.50", "-759.33"],
    total: "-624.83",
  },
  cash: {
    regime: "cash",
    months: ["2026-10", "2026-11", "2026-12"],
    revenues: section(
      "763.33 1100.00 540.00 2403.33",
      [
        group("Receita operacional", "733.33 1100.00 533.33 2366.66", [
          line("1.01 Vendas", "733.33 200.00 1433.33 2366.66"),
          line("1.02 Serviços", "0.00 900.00 -900.00 0.00"),
        ]),
      ],
      [line("Juros e multas recebidos", "0.00 0.00 6.67 6.67"), line("Descontos obtidos", "30.00 0.00 0.00 30.00")],
    ),
    expenses: section(
      "450.00 2100.00 486.00 3036.00",
      [
        group("Despesas fixas", "0.00 1350.00 1200.00 2550.00", [
          line("2.01 Aluguel", "0.00 1200.00 1200.00 2400.00"),
          line("2.02 Internet", "0.00 150.00 0.00 150.00"),
        ]),
        group("Despesas variáveis", "450.00 700.00 -700.00 450.00", [
          line("3.01 Fornecedores", "450.00 700.00 -700.00 450.00"),
        ]),
      ],
      [line("Juros e multas pagos", "0.00 0.00 36.00 36.00"), line("Descontos concedidos", "0.00 50.00 -50.00 0.00")],
    ),
    result: ["313.33", "-1000.00", "54.00"],
    total: "-632.67",
  },
};

const EXAMPLE = resolve(import.meta.dirname, "../../../docs/qa/fase-2-exemplo.md");

/** A tabela do exemplo na seção de título [title]: cada linha, com os valores dela como a tela os mostra. */
export function exampleTable(title: string): Record<string, string[]> {
  const [, after] = readFileSync(EXAMPLE, "utf8").split(`. ${title}`);
  const lines = checkNotNull(after, title)
    .slice(after.indexOf("|"))
    .split(/\r?\n(?!\|)/)[0]
    .split(/\r?\n/);
  return Object.fromEntries(
    lines.slice(2).map((text) => {
      const [name, ...cells] = text.replaceAll("*", "").split("|").slice(1, -1);
      return [name.trim(), cells.map((cell) => cell.trim().replace(/^(-?)/, "$1R$ "))];
    }),
  );
}
