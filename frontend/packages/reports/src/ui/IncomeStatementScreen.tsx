import { useState } from "react";
import { todayIn } from "@finance/shared/format/dates";
import type { Route } from "@finance/shared/navigation/routes";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession, useTimeZone } from "@finance/shared/session/CompanySession";
import { isEmpty, periodText, regimeTexts, yearlyPeriod, type IncomeStatement } from "../domain/incomeStatement";
import { incomeStatementPath } from "../queries";
import { IncomeStatementTable } from "./IncomeStatementTable";
import { PeriodFilter } from "./PeriodFilter";
import { RegimeSwitch } from "./RegimeSwitch";
import { ReportPage } from "./ReportPage";

type StatementRoute = Extract<Route, { page: "incomeStatement" }>;

/** O DRE de um ano ou de um mês, no regime escolhido. Os dois ficam no endereço. */
export function IncomeStatementScreen({ route }: Readonly<{ route: StatementRoute }>) {
  const { navigate } = useCompanySession();
  const today = todayIn(useTimeZone());
  const { regime = "accrual", period = yearlyPeriod(today) } = route;
  const read = useRead<IncomeStatement>(useApi(), incomeStatementPath(regime, period));
  // Aqui, e não na tabela: o grupo aberto continua aberto no outro regime e no outro período.
  const [opened, setOpened] = useState<string[]>([]);
  return (
    <ReportPage
      read={read}
      says={{
        reading: "Consultando o DRE…",
        failed: "DRE indisponível.",
        empty: (statement) => (isEmpty(statement) ? "Nenhuma receita nem despesa neste período." : null),
      }}
      filters={
        <>
          <RegimeSwitch
            regime={regime}
            choose={(chosen) => navigate({ ...route, regime: chosen === "cash" ? chosen : undefined }, true)}
          />
          <PeriodFilter
            asked={period}
            today={today}
            refusal={read.refusal}
            choose={(chosen) => navigate({ ...route, period: chosen }, true)}
          />
        </>
      }
      heading={(statement) => (
        <div>
          <h2>
            {regimeTexts[statement.regime].title} em <time dateTime={period}>{periodText(period)}</time>
          </h2>
          <p>{regimeTexts[statement.regime].explanation}</p>
        </div>
      )}
    >
      {(statement) => <IncomeStatementTable statement={statement} opened={opened} setOpened={setOpened} />}
    </ReportPage>
  );
}
