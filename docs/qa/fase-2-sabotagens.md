# Sabotagens da fase 2

Como na [fundação](fundacao-sabotagens.md) e na [fase 1](fase-1-sabotagens.md): cada erro abaixo foi posto de propósito, um por vez, numa cópia descartável do projeto, e só os testes que deviam pegá-lo foram rodados. Nada do que está aqui foi para o repositório.

Feito em 29/12/2026, sobre o commit `592316c`. Sem sabotagem nenhuma, os mesmos testes passam. Os números das mensagens são os do [exemplo](fase-2-exemplo.md).

Rodaram, em cada uma, `ReportsTest`, `CashFlowReportTest`, `DashboardReportTest`, `ReportSnapshotTest`, `PortContractTest`, `ResponseContractTest`, `TenantIsolationTest`, `ProtectedFieldsTest` e `BoundariesTest`. Nas duas do saldo previsto rodaram também os testes unitários dos relatórios, e nas duas de permissão, o `SystemPortraitTest`.

## O que foi sabotado

| O que foi mudado | Quem reprovou | O que a mensagem diz |
|---|---|---|
| O DRE por competência contou o título cancelado | `ReportsTest`, `theAccrualStatementIsTheExample` e `onlyWhoOpensTheReportsSeesThem`; `PortContractTest`, `theTitlesAccrueInTheirMonth` | `expected: <-624.83> but was: <-1324.83>`: os 700,00 do K, que foi cancelado |
| O fluxo de caixa contou a transferência entre contas | `CashFlowReportTest`, `aPeriodAcrossTodayIsTheExample` e `thePastAndTheFutureAreTheExample`; `PortContractTest`, `theCashOfADayLeavesTransfersOut` | Um dia a mais, com os mesmos saldos: `… 11813.33, 9)> but was: <(… 11813.33, 10)>` |
| O estorno contou na data da liquidação | `ReportsTest`, `theCashStatementIsTheExample`, `theAccrualStatementIsTheExample`, `theCashResultIsTheSumOfTheMovements` e `aMovedAccountTakesItsPastToTheCurrentGroup`; `DashboardReportTest`, `theDashboardOfDecemberIsTheExample`, `theDashboardAgreesWithTheCashStatement` e `eachBlockNeedsThePermissionOfItsModule`; `PortContractTest`, `theSettlementsAndTheReversalsCountInTheirOwnMonths` | O recebido e o pago de dezembro: `expected: <590.00 536.00 54.00 …> but was: <1440.00 1236.00 204.00 …>` |
| O painel saiu sem o `regime` | `BoundariesTest`, `reportsNameTheirRegime`; `ResponseContractTest`, `theReportsMatchTheirSchemas`; `DashboardReportTest`, `theDashboardOfDecemberIsTheExample` | ``ReportController.dashboard(…): a resposta de um relatório diz o regime: `regime: Regime` `` |
| A consulta dos relatórios passou a poder gravar, sem `readOnly` | `BoundariesTest`, `readsNeverWrite`; `ReportSnapshotTest`, os três testes | `ReportController.incomeStatement(…) chama finance.reports.application.ReportQuery… sem readOnly = true`, e `expected: <[true, true]> but was: <[false, false]>` |
| A leitura das liquidações passou a gravar em `title`, com o `readOnly` no lugar | `ReportSnapshotTest`, `theIncomeStatementIsOfOneInstant` e `theDashboardIsOfOneInstant` | O banco recusa: `Cannot execute statement in a READ ONLY transaction` |
| O vencido a pagar saiu duas vezes do saldo no período futuro | `CashFlowTest`, `aFuturePeriodIsTheExample`, `onePeriodOpensWhereTheOtherClosed` e `theOverdueCountsFromTodayOn`; `CashFlowReportTest`, `thePastAndTheFutureAreTheExample` e `onePeriodOpensWhereTheOtherClosed` | `corte em 2026-12-15 ==> expected: <11375.17> but was: <10829.67>`: 545,50 a menos |
| O vencido a receber entrou no saldo previsto | `CashFlowTest`, `aPeriodAcrossTodayIsTheExample`, `aFuturePeriodIsTheExample`, `onePeriodOpensWhereTheOtherClosed`, `theOverdueCountsFromTodayOn` e `aPeriodEndingTodayClosesBelowItsLastRow`; `CashFlowReportTest`, `aPeriodAcrossTodayIsTheExample`, `thePastAndTheFutureAreTheExample` e `onePeriodOpensWhereTheOtherClosed` | `expected: <10813.33 11975.17 …> but was: <10813.33 12875.17 …>`: 900,00 a mais |
| A leitura dos títulos em aberto perdeu o `company_id` | `TenantIsolationTest`, `noReportCountsAFactOfTheOtherClient`; `CashFlowReportTest`, `aFlowIsOfOneCompany`; `DashboardReportTest`, `aDashboardIsOfOneCompany`; `PortContractTest`, `aCompanyWithoutFactsHasNothingToReport`; `QueryChecks`, `readsUseAKey`; e os testes dos números | ``o relatório conta um fato de outro cliente: falta a empresa no `where` `` |
| A leitura do caixa por dia perdeu o `company_id` | `TenantIsolationTest`, `noReportCountsAFactOfTheOtherClient`; `CashFlowReportTest`, `aFlowIsOfOneCompany`; `PortContractTest`, `aCompanyWithoutFactsHasNothingToReport`; `QueryChecks`, `readsUseAKey`; e os testes dos números | A mesma |
| Os relatórios perderam o `REPEATABLE_READ` | `ReportSnapshotTest`, `theIncomeStatementIsOfOneInstant`, `theCashFlowIsOfOneInstant` e `theDashboardIsOfOneInstant` | `expected: <[100.00, 200.00]> but was: <[200.00, 300.00]>`: o título gravado no meio entrou no relatório |
| O fluxo de caixa deixou de exigir `treasury.data.balances` | `CashFlowReportTest`, `theFlowNeedsTheReportsAndTheBalances`; `ProtectedFieldsTest`, `everyProtectedFieldChangesTheAnswer`; `ResponseContractTest`, `theReportsMatchTheirSchemas`; `SystemPortraitTest`, `systemMatchesTheRecordedPortrait` | `Status expected:<403> but was:<200>`, e `cash-flow sem treasury.data.balances: a resposta é a mesma` |
| O fluxo de caixa deixou de exigir `reports.open` | só o `SystemPortraitTest`, `systemMatchesTheRecordedPortrait` | A linha da rota: `auth=RequiresAction:reports.open+treasury.data.balances` virou `auth=RequiresAction:treasury.data.balances` |

Nenhuma passou sem ser vista, e nenhum teste novo foi preciso.

## O que saber

- **`reports.open` no fluxo de caixa.** O `CashFlowReportTest` continua verde sem ela, porque o acesso não abre: a rota devolve registros completos, e quem não tem a permissão do módulo é recusado antes (`CompanyProjectionGuard`). Quem vê a mudança é o retrato do sistema, no estágio `Portraits`, e não a integração.
- **Consulta que grava.** O `readsNeverWrite` confere a anotação, e não o SQL. Os testes de integração rodam dentro de uma transação que grava, e a consulta entra nela: um `update` no meio da leitura passa por todos eles. Só o `ReportSnapshotTest`, que roda sem transação de teste, mostra a recusa do banco. Um relatório novo precisa do seu caso ali.
- **Transferência no fluxo.** Ela entra e sai no mesmo dia, e nenhum saldo muda. Só reprova o teste que confere as linhas.
- **Estorno sob carga.** O mesmo erro do estorno, com 30.000 liquidações, reprova também em `operations/reports.spec.ts`: os doze meses do painel deixam de bater com o caixa.
