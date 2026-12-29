# Gestão

Contexto: `reports`.

Os relatórios de cada empresa, calculados na leitura e sem nada gravado ([ADR 0026](../adr/0026-relatorio-calculado-na-leitura-com-regime.md)). Os termos estão no [glossário](../glossario.md), e um trimestre inteiro conferido à mão, em [fase-2-exemplo.md](../qa/fase-2-exemplo.md). O código fica em `finance/reports` e, no front, em `frontend/packages/reports`.

## Telas e ações

| Tela | Ação | Rota | Permissão | Prova |
|---|---|---|---|---|
| DRE | Ver as receitas, as despesas e o resultado de cada mês, com o total do período. Abre por competência, no ano corrente | `GET /api/companies/{company}/reports/income-statement` | `reports.open` | `reports.test.tsx › DRE > por %s, todo número é o do exemplo conferido à mão` `reports.test.tsx › DRE > começa por competência, no ano corrente, e a troca do regime fica no endereço` |
| DRE | Trocar entre competência e caixa, com o regime escrito no título e explicado. Os números do outro regime saem antes de os novos chegarem | `GET /api/companies/{company}/reports/income-statement` | `reports.open` | `reports.test.tsx › DRE > começa por competência, no ano corrente, e a troca do regime fica no endereço` `reports.test.tsx › DRE > enquanto o outro regime não chega, nenhum número do anterior fica na tela` `reports.spec.ts › confere o DRE de um mês por competência e por caixa, abre um grupo e lê por que um ano foi recusado` |
| DRE | Escolher um ano ou um mês, que fica no endereço, e ler junto do filtro por que o período foi recusado | `GET /api/companies/{company}/reports/income-statement` | `reports.open` | `reports.test.tsx › DRE > o mês é escolhido no filtro, fica no endereço e não repete a coluna do total` `reports.test.tsx › DRE > o período recusado diz o motivo no filtro, sem número nenhum: %s` `reports.test.tsx › DRE > escolher o período não é um cadastro por salvar: sair não pergunta nada` `reports.spec.ts › confere o DRE de um mês por competência e por caixa, abre um grupo e lê por que um ano foi recusado` |
| DRE | Abrir e fechar as contas de um grupo. O aberto continua aberto no outro regime e no outro período | `GET /api/companies/{company}/reports/income-statement` | `reports.open` | `reports.test.tsx › DRE > os grupos começam fechados, abrem e fecham, e continuam como estavam no outro regime` `reports.test.tsx › DRE > um grupo de receita e um de despesa com o mesmo nome abrem cada um por si` `reports.spec.ts › confere o DRE de um mês por competência e por caixa, abre um grupo e lê por que um ano foi recusado` |
| DRE | Percorrer os meses com o nome da conta sempre à vista, pelo teclado também, sem que um valor pare com um pedaço coberto. A moeda é dita uma vez, junto da tabela | `GET /api/companies/{company}/reports/income-statement` | `reports.open` | `reports.test.tsx › DRE > a tabela rola na própria caixa, pelo teclado também, e cada valor tem a linha e o mês dele` `reports.test.tsx › DRE > a moeda é dita uma vez, junto da tabela e na descrição dela, e não em cada valor` `reports.spec.ts › no celular, o DRE do ano rola na própria caixa, com o nome da conta à vista` `reports.spec.ts › no celular, nenhum valor para com um pedaço embaixo do nome da conta, por maior que seja` |
| DRE | Distinguir o período sem lançamento da leitura que falhou, e tentar de novo | `GET /api/companies/{company}/reports/income-statement` | `reports.open` | `reports.test.tsx › DRE > a empresa sem lançamento vê os zeros e lê que não houve nada` `reports.test.tsx › DRE > a leitura que falha não mostra número nenhum e tenta de novo, sem perder o foco` |
| DRE | Não encontrar a tela no menu nem pelo endereço | `GET /api/companies/{company}/reports/income-statement` | sem `reports.open` | `reports.test.tsx › o DRE aparece no menu só de quem consulta os relatórios, e o endereço dele não abre para os outros` |

## Rotas

Todas abaixo de `/api/companies/{company}/reports`. As respostas estão em [`openapi.json`](../openapi.json).

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/companies/{company}/reports/income-statement` | `reports.open` | O DRE de um período de até 12 meses, por competência (`accrual`, o padrão) ou por caixa (`cash`): as receitas e as despesas por grupo e conta, com os totais de cada mês e o resultado. | `ReportsTest#theAccrualStatementIsTheExample()`; `ReportsTest#theCashStatementIsTheExample()` |
| `GET /api/companies/{company}/reports/cash-flow` | `reports.open` e `treasury.data.balances` | O fluxo de caixa de um período de até 12 meses: o realizado, dia a dia, até hoje, e o previsto pelos títulos em aberto, com o saldo depois de cada linha. | `CashFlowReportTest#aPeriodAcrossTodayIsTheExample()`; `CashFlowReportTest#thePastAndTheFutureAreTheExample()` |

## Regras de negócio

As do DRE e as de todo relatório vêm primeiro, e as do fluxo de caixa, depois.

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
| Os números de um relatório são do mesmo instante, mesmo que alguém grave no meio da leitura, e a consulta não grava | — | `ReportSnapshotTest#theIncomeStatementIsOfOneInstant()`; `ReportSnapshotTest#theCashFlowIsOfOneInstant()` |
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

A permissão do módulo está no catálogo, em `acesso.md`. Nenhum campo dos relatórios é protegido à parte, e a consulta não entra no histórico.

## Fatos publicados

Nenhum: o módulo só lê.

## Dados

O módulo não tem tabela. Ele lê pelas portas `TitleReadings` (`finance/titles-api`), `CashReadings` (`finance/treasury-api`) e `ChartAccounts` (`finance/chart-api`).
