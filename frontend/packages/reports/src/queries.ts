import { isMonthly, type Regime } from "./domain/incomeStatement";

/** O DRE de um mês ou dos doze meses de um ano. O período que não existe, quem recusa é o servidor. */
export function incomeStatementPath(regime: Regime, period: string) {
  const [from, until] = isMonthly(period) ? [period, period] : [period + "-01", period + "-12"];
  return "reports/income-statement?" + new URLSearchParams({ regime, from, until }).toString();
}
