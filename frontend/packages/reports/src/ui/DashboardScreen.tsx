import { useState } from "react";
import { formatMonth, todayIn } from "@finance/shared/format/dates";
import type { Route } from "@finance/shared/navigation/routes";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession, useTimeZone } from "@finance/shared/session/CompanySession";
import { currentMonth, type Dashboard } from "../domain/dashboard";
import { dashboardPath } from "../queries";
import { DashboardFigures } from "./DashboardFigures";
import { DashboardLists } from "./DashboardLists";
import { FilterForm, MonthField } from "./FilterForm";
import { ReportPage } from "./ReportPage";

/** Um mês da empresa numa tela só. O mês fica no endereço; sem ele, é o corrente. */
export function DashboardScreen({ route }: Readonly<{ route: Extract<Route, { page: "dashboard" }> }>) {
  const { navigate } = useCompanySession();
  const today = todayIn(useTimeZone());
  const { month = currentMonth(today) } = route;
  const read = useRead<Dashboard>(useApi(), dashboardPath(month));
  const [typed, setTyped] = useState<string | null>(null);
  return (
    <ReportPage
      read={read}
      says={{ reading: "Consultando o painel…", failed: "Painel indisponível.", empty: () => null }}
      filters={
        <FilterForm
          button="Mostrar mês"
          refusal={read.refusal}
          choose={() => {
            setTyped(null);
            navigate({ page: "dashboard", month: typed ?? month }, true);
          }}
        >
          <MonthField
            required
            value={typed ?? month}
            aria-invalid={read.refusal !== null}
            onChange={(e) => setTyped(e.target.value)}
          />
        </FilterForm>
      }
      heading={(dashboard) => (
        <div>
          <h2>
            Painel de <time dateTime={dashboard.month}>{formatMonth(dashboard.month)}</time>
          </h2>
          <p>
            Por caixa: o que foi recebido e pago, no mês em que o dinheiro se moveu, com juros e multas e sem os
            descontos. O estorno diminui o mês em que foi feito.
          </p>
        </div>
      )}
    >
      {(dashboard) => (
        <>
          <DashboardFigures dashboard={dashboard} />
          <DashboardLists dashboard={dashboard} />
        </>
      )}
    </ReportPage>
  );
}
