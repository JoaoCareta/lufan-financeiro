import { formatDate, todayIn } from "@finance/shared/format/dates";
import type { Route } from "@finance/shared/navigation/routes";
import { useRead } from "@finance/shared/reads/useRead";
import { useApi, useCompanySession, usePermission, useTimeZone } from "@finance/shared/session/CompanySession";
import { DateFilter } from "@finance/shared/ui/DateFilter";
import { monthOf, type CashFlow } from "../domain/cashFlow";
import { cashFlowPath } from "../queries";
import { CashFlowSummary } from "./CashFlowSummary";
import { CashFlowTable } from "./CashFlowTable";
import { ReportPage } from "./ReportPage";

type Props = { route: Extract<Route, { page: "cashFlow" }> };

/** O fluxo de caixa é feito de saldos: sem poder vê-los, não há o que mostrar. */
export function CashFlowScreen({ route }: Readonly<Props>) {
  return usePermission("treasury.data.balances") ? (
    <CashFlowReport route={route} />
  ) : (
    <p>Sem permissão para ver saldos e extratos.</p>
  );
}

/** O que entrou e saiu dia a dia e o que se espera de hoje em diante. O período fica no endereço; sem ele, é o mês corrente. */
function CashFlowReport({ route }: Readonly<Props>) {
  const { navigate } = useCompanySession();
  const month = monthOf(todayIn(useTimeZone()));
  const period = { from: route.from ?? month.from, until: route.until ?? month.until };
  const read = useRead<CashFlow>(useApi(), cashFlowPath(period));
  return (
    <ReportPage
      read={read}
      says={{
        reading: "Consultando o fluxo de caixa…",
        failed: "Fluxo de caixa indisponível.",
        empty: ({ days }) => (days.length === 0 ? "Nenhum valor neste período." : null),
      }}
      filters={
        <DateFilter
          {...period}
          required
          refused={read.refusal !== null}
          choose={(chosen) => navigate({ page: "cashFlow", ...chosen }, true)}
        >
          {read.refusal !== null && (
            <p role="alert" className="field-refusal">
              {read.refusal}
            </p>
          )}
        </DateFilter>
      }
      heading={(flow) => (
        <>
          <div>
            <h2>
              Fluxo de caixa de <time dateTime={period.from}>{formatDate(period.from)}</time> a{" "}
              <time dateTime={period.until}>{formatDate(period.until)}</time>
            </h2>
            <p>
              Por caixa: até hoje, o que foi recebido e pago, no dia em que o dinheiro se moveu; de hoje em diante, os
              títulos em aberto, no dia do vencimento. As transferências entre as contas da empresa não contam. O
              estorno não muda o valor original: no dia em que foi feito, o de um recebimento é uma saída, e o de um
              pagamento, uma entrada.
            </p>
          </div>
          <CashFlowSummary flow={flow} period={period} />
        </>
      )}
    >
      {(flow) => <CashFlowTable flow={flow} period={period} />}
    </ReportPage>
  );
}
