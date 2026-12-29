import { useRef, useState } from "react";
import { todayIn } from "@finance/shared/format/dates";
import type { Route } from "@finance/shared/navigation/routes";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession, useTimeZone } from "@finance/shared/session/CompanySession";
import { ReadError } from "@finance/shared/ui/ReadError";
import { isEmpty, periodText, regimeTexts, yearlyPeriod, type IncomeStatement } from "../domain/incomeStatement";
import { incomeStatementPath } from "../queries";
import { IncomeStatementTable } from "./IncomeStatementTable";
import { PeriodFilter } from "./PeriodFilter";
import { RegimeSwitch } from "./RegimeSwitch";

type StatementRoute = Extract<Route, { page: "incomeStatement" }>;

/** O DRE de um ano ou de um mês, no regime escolhido. Os dois ficam no endereço. */
export function IncomeStatementScreen({ route }: Readonly<{ route: StatementRoute }>) {
  const { navigate } = useCompanySession();
  const today = todayIn(useTimeZone());
  const { regime = "accrual", period = yearlyPeriod(today) } = route;
  const { value, refusal, reload } = useRead<IncomeStatement>(useApi(), incomeStatementPath(regime, period));
  // Aqui, e não na tabela: o grupo aberto continua aberto no outro regime e no outro período.
  const [opened, setOpened] = useState<string[]>([]);
  const page = useRef<HTMLDivElement>(null);
  /** O botão que lê de novo sai da tela com o foco: ele espera aqui, onde o DRE vai aparecer. */
  const retry = () => {
    reload();
    page.current?.focus();
  };
  const statement = value === "error" ? null : value;
  return (
    <div className="stack" tabIndex={-1} ref={page}>
      <RegimeSwitch
        regime={regime}
        choose={(chosen) => navigate({ ...route, regime: chosen === "cash" ? chosen : undefined }, true)}
      />
      <PeriodFilter
        asked={period}
        today={today}
        refusal={refusal}
        choose={(chosen) => navigate({ ...route, period: chosen }, true)}
      />
      {value === "error" && refusal === null && <ReadError message="DRE indisponível." retry={retry} />}
      {statement && (
        <div>
          <h2>
            {regimeTexts[statement.regime].title} em <time dateTime={period}>{periodText(period)}</time>
          </h2>
          <p>{regimeTexts[statement.regime].explanation}</p>
        </div>
      )}
      <StatementStatus reading={value === null} none={statement !== null && isEmpty(statement)} />
      {statement && <IncomeStatementTable statement={statement} opened={opened} setOpened={setOpened} />}
    </div>
  );
}

/** Fica na tela também calada: o leitor de tela só anuncia o que muda numa região que já estava lá. */
const StatementStatus = ({ reading, none }: Readonly<{ reading: boolean; none: boolean }>) => (
  <div role="status" className={none ? "empty" : undefined}>
    {reading && <p>Consultando o DRE…</p>}
    {none && <p>Nenhuma receita nem despesa neste período.</p>}
  </div>
);
