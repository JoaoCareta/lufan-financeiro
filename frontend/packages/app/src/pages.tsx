import type { JSX } from "react";
import { UserAdministration } from "@finance/access";
import { ChartScreen } from "@finance/chart";
import { PartiesScreen } from "@finance/parties";
import { CashFlowScreen, DashboardScreen, IncomeStatementScreen } from "@finance/reports";
import { TitlesScreen } from "@finance/titles";
import { TreasuryScreen } from "@finance/treasury";
import type { Route } from "@finance/shared/navigation/routes";

/** Uma rota, uma tela: a página nova não compila até ter a dela. */
export function Screen({ route }: Readonly<{ route: Route }>): JSX.Element {
  switch (route.page) {
    case "dashboard":
      return <DashboardScreen route={route} />;
    case "parties":
      return <PartiesScreen partyId={route.partyId} editing={route.editing} />;
    case "chart":
      return <ChartScreen form={route.form} id={route.id} />;
    // Uma tela para cada natureza: a chave impede que o filtro de uma apareça na outra.
    case "payables":
      return <TitlesScreen key={route.page} kind="payable" route={route} />;
    case "receivables":
      return <TitlesScreen key={route.page} kind="receivable" route={route} />;
    case "treasury":
      return <TreasuryScreen route={route} />;
    case "incomeStatement":
      return <IncomeStatementScreen route={route} />;
    case "cashFlow":
      return <CashFlowScreen route={route} />;
    case "access":
      return <UserAdministration />;
  }
}
