# Gestão

Contexto: `reports`.

Os relatórios de cada empresa, calculados na leitura e sem nada gravado ([ADR 0026](../adr/0026-relatorio-calculado-na-leitura-com-regime.md)). Os termos estão no [glossário](../glossario.md), e um trimestre inteiro conferido à mão, em [fase-2-exemplo.md](../qa/fase-2-exemplo.md). O código fica em `finance/reports`. Ainda não há telas.

## Rotas

Todas abaixo de `/api/companies/{company}/reports`. As respostas estão em [`openapi.json`](../openapi.json).

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/companies/{company}/reports/income-statement` | `reports.open` | O DRE de um período de até 12 meses, por competência (`accrual`, o padrão) ou por caixa (`cash`): as receitas e as despesas por grupo e conta, com os totais de cada mês e o resultado. | `ReportsTest#theAccrualStatementIsTheExample()`; `ReportsTest#theCashStatementIsTheExample()` |
| `GET /api/companies/{company}/reports/cash-flow` | `reports.open` e `treasury.data.balances` | O fluxo de caixa de um período de até 12 meses: o realizado, dia a dia, até hoje, e o previsto pelos títulos em aberto, com o saldo depois de cada linha. | `CashFlowReportTest#aPeriodAcrossTodayIsTheExample()`; `CashFlowReportTest#thePastAndTheFutureAreTheExample()` |
| `GET /api/companies/{company}/reports/dashboard` | `reports.open`; os saldos, `treasury.data.balances`; os clientes, `parties.open` | O painel de um mês: o recebido, o pago e o resultado, o que vence nele, o vencido, o saldo de cada conta hoje, os maiores grupos e clientes e os doze meses até ele. | `DashboardReportTest#theDashboardOfDecemberIsTheExample()`; `DashboardReportTest#theMonthChangesEverythingButTheOverdueAndTheBalances()` |

## Regras de negócio

As do DRE e as de todo relatório vêm primeiro; depois, as do fluxo de caixa e as do painel.

| Regra | Recusa | Prova |
|---|---|---|
| Por competência, cada título não cancelado conta inteiro no mês a que pertence, pago ou não | — | `IncomeStatementTest#theAccrualStatementIsTheExample()`; `PortContractTest#theTitlesAccrueInTheirMonth()` |
| Por caixa, conta o principal de cada liquidação, no dia dela. O estorno conta negativo no mês dele, e o mês da liquidação não muda | — | `IncomeStatementTest#theCashStatementIsTheExample()`; `PortContractTest#theSettlementsAndTheReversalsCountInTheirOwnMonths()` |
| Os juros, as multas e os descontos têm linhas próprias e contam pela data da liquidação ou do estorno nos dois regimes. O desconto obtido ao pagar é receita, e o concedido ao receber, despesa | — | `IncomeStatementTest#theAccrualStatementIsTheExample()`; `IncomeStatementTest#theCashStatementIsTheExample()` |
| O resultado por caixa é a soma dos movimentos de liquidação e estorno do período. A transferência entre contas da empresa não entra | — | `ReportsTest#theCashResultIsTheSumOfTheMovements()` |
| A conta sem lançamento no período não tem linha. A que soma zero tem, como a liquidada e estornada no mesmo mês. A linha de juros, multas ou descontos que é zero em todos os meses não aparece | — | `IncomeStatementTest#anAccountThatNetsToZeroKeepsItsLine()`; `PortContractTest#aReversalInTheSameMonthLeavesAZero()` |
| Os grupos vêm por nome, e as contas, por código, com as sem código no fim, e nome. A linha da conta traz o código dela, e as de juros, multas e descontos não têm código | — | `IncomeStatementTest#groupsFollowTheirNamesAndAccountsTheirCodes()`; `IncomeStatementTest#theAccrualStatementIsTheExample()` |
| A conta aparece com o nome e o grupo que tem agora, também nos meses passados, e a inativa continua | — | `ReportsTest#aMovedAccountTakesItsPastToTheCurrentGroup()`; `ReportsTest#theAccrualStatementIsTheExample()` |
| O período vai até 12 meses, entre 2000 e 2100. Sem uma das pontas, vai de janeiro ou até dezembro do ano da outra; sem nenhuma, é o ano corrente da empresa | 400 `O período máximo é de 12 meses.`; 400 `A data inicial não pode ser posterior à data final.`; 400 `Informe um período entre 2000 e 2100.` | `ReportPeriodTest#aPeriodHasUpToTwelveMonthsInOrder()`; `ReportPeriodTest#theMissingEndCompletesTheYear()`; `ReportPeriodTest#aPeriodStaysWithinTheYearsOfTheSystem()`; `ReportsTest#withoutAPeriodTheReportIsOfTheCurrentYear()` |
| O regime é competência ou caixa | 400 `Regime desconhecido.` | `RegimeTest#withoutARegimeTheReportIsAccrual()`; `ReportsTest#aRefusedPeriodOrRegimeSaysWhatToFix()` |
| A empresa sem lançamento tem o relatório com zeros, e nada da vizinha aparece nele | — | `IncomeStatementTest#aPeriodWithoutFactsIsAllZeros()`; `ReportsTest#aReportIsOfOneCompany()` |
| Os números de um relatório são do mesmo instante, mesmo que alguém grave no meio da leitura, e a consulta não grava | — | `ReportSnapshotTest#theIncomeStatementIsOfOneInstant()`; `ReportSnapshotTest#theCashFlowIsOfOneInstant()`; `ReportSnapshotTest#theDashboardIsOfOneInstant()` |
| Só quem tem a permissão dos relatórios os vê, e ela mostra os totais dos títulos a quem não consulta as contas a pagar nem as a receber | 403 sem corpo | `ReportsTest#onlyWhoOpensTheReportsSeesThem()` |
| O realizado são as entradas e as saídas de cada dia, sem as transferências entre as contas da empresa. O estorno é um movimento no sentido contrário: o de um recebimento é saída | — | `CashFlowReportTest#aPeriodAcrossTodayIsTheExample()`; `PortContractTest#theCashOfADayLeavesTransfersOut()` |
| O previsto são os saldos dos títulos em aberto, no dia em que vencem, de hoje em diante. Hoje pode ter as duas linhas, a do realizado antes. O que vence hoje não está vencido | — | `CashFlowTest#aPeriodAcrossTodayIsTheExample()`; `CashFlowTest#theOverdueCountsFromTodayOn()` |
| O vencido a pagar sai do saldo uma vez só, logo depois de hoje. No período que só começa depois de hoje, já saiu do saldo inicial ([ADR 0027](../adr/0027-o-saldo-previsto-nao-conta-com-o-vencido-a-receber.md)) | — | `CashFlowTest#aPeriodAcrossTodayIsTheExample()`; `CashFlowTest#aFuturePeriodIsTheExample()` |
| O vencido a receber não entra em saldo nenhum: vem à parte, com o saldo final se ele for pago | — | `CashFlowTest#theOverdueCountsFromTodayOn()`; `CashFlowReportTest#thePastAndTheFutureAreTheExample()` |
| O período que termina antes de hoje não tem vencido, e os dois saldos finais são o mesmo | — | `CashFlowTest#aPastPeriodIsTheExample()` |
| O saldo inicial da conta aberta no meio do período tem coluna própria, e não é entrada | — | `CashFlowTest#anAccountOpenedMidPeriodIsNotInflow()` |
| Só vêm os dias com valor. Hoje vem também sem nenhum quando o período o contém e há vencido a pagar | — | `CashFlowTest#todayComesWithoutValuesWhenThereIsSomethingOverdueToPay()` |
| O saldo final de um período é o inicial do seguinte, também depois de hoje | — | `CashFlowTest#onePeriodOpensWhereTheOtherClosed()`; `CashFlowReportTest#onePeriodOpensWhereTheOtherClosed()` |
| O saldo realizado de hoje é a soma dos saldos das contas | — | `CashFlowReportTest#theRealizedBalanceOfTodayIsTheSumOfTheAccounts()` |
| O fluxo vai até 12 meses, contados em dias: de 15/01 até 14/01 do ano seguinte. Sem uma das pontas, vai do primeiro ou até o último dia do mês da outra; sem nenhuma, é o mês corrente da empresa | as mesmas três do DRE | `ReportPeriodTest#aCashPeriodHasUpToTwelveMonthsInOrder()`; `ReportPeriodTest#theMissingDayCompletesTheMonth()`; `CashFlowReportTest#withoutAPeriodTheFlowIsOfTheCurrentMonth()`; `CashFlowReportTest#aRefusedPeriodSaysWhatToFix()` |
| O fluxo inteiro é saldo: exige a permissão dos relatórios e a dos saldos da Tesouraria, que só vale com a consulta dela | 403 sem corpo | `CashFlowReportTest#theFlowNeedsTheReportsAndTheBalances()` |
| O fluxo é de uma empresa só | — | `CashFlowReportTest#aFlowIsOfOneCompany()` |
| O recebido e o pago do painel são o que passou pelo caixa no mês, com juros, multas e descontos, menos os estornos. O resultado é o do DRE por caixa, no mês e em cada um dos doze | — | `DashboardTest#theDashboardOfDecemberIsTheExample()`; `DashboardReportTest#theDashboardAgreesWithTheCashStatement()` |
| O a receber e o a pagar são os saldos em aberto que vencem no mês. O vencido é o de hoje, seja qual for o mês, e o título do mês que já passou do dia está nos dois. O que vence hoje não está vencido | — | `DashboardTest#theDashboardOfDecemberIsTheExample()`; `DashboardTest#theOverdueIgnoresTheMonth()` |
| Sem mês, o painel é do corrente da empresa. O mês pode ser um que ainda não chegou, e mostra o que vence nele | 400 `Informe um período entre 2000 e 2100.` | `DashboardTest#aFutureMonthShowsWhatIsDueInIt()`; `DashboardReportTest#theMonthChangesEverythingButTheOverdueAndTheBalances()`; `DashboardReportTest#aRefusedMonthSaysWhatToFix()` |
| Os doze meses terminam no pedido e vêm todos, com zeros nos sem movimento | — | `ReportPeriodTest#aDashboardShowsTheTwelveMonthsUntilItsOwn()`; `DashboardTest#anEmptyCompanyHasZerosAndEmptyLists()` |
| As categorias são os grupos do DRE por caixa, só com o principal, do maior para o menor, com o empate pelo nome e o negativo no fim. Do sétimo em diante, os menores, com os negativos, viram uma linha só, sem nome, no fim | — | `DashboardTest#sixGroupsHaveTheirOwnLines()`; `DashboardTest#theSmallestGroupsAreOneLineWithoutAName()`; `DashboardTest#aGroupNamedLikeTheRestIsNotTheRest()` |
| Os clientes são os oito que mais pagaram no mês, menos os estornos, do maior para o menor, com o empate pelo nome. No empate pelo último lugar, quem entra é decidido pelo id, e não pelo nome. O que soma zero continua, e o negativo vem no fim | — | `DashboardTest#customersFollowTheAmountAndThenTheName()`; `DashboardReportTest#onlyTheEightLargestCustomersCome()`; `PortContractTest#equalCustomersFollowTheirIds()` |
| Os saldos são os de hoje, com o total e as contas inativas | — | `DashboardReportTest#theInactiveStay()` |
| Os saldos só vão para quem os vê na Tesouraria, e os clientes, para quem consulta os parceiros. Sem a permissão, o bloco inteiro vem nulo, e o resto do painel não muda | — | `DashboardReportTest#eachBlockNeedsThePermissionOfItsModule()`; `ProtectedFieldsTest#everyProtectedFieldChangesTheAnswer()` |
| O painel é de uma empresa só, e só o abre quem tem a permissão dos relatórios | 403 sem corpo | `DashboardReportTest#aDashboardIsOfOneCompany()`; `DashboardReportTest#onlyWhoOpensTheReportsSeesTheDashboard()` |

A permissão do módulo está no catálogo, em `acesso.md`. Os relatórios não têm campo protegido próprio: os saldos e os clientes do painel seguem as permissões dos módulos deles. A consulta não entra no histórico.

## Fatos publicados

Nenhum: o módulo só lê.

## Dados

O módulo não tem tabela. Ele lê pelas portas `TitleReadings` (`finance/titles-api`), `CashReadings` (`finance/treasury-api`), `ChartAccounts` (`finance/chart-api`) e `Parties` (`finance/parties-api`), esta só pelos nomes dos clientes.
