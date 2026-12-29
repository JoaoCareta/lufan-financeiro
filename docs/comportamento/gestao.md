# Gestão

Contexto: `reports`.

Os relatórios de cada empresa, calculados na leitura e sem nada gravado ([ADR 0026](../adr/0026-relatorio-calculado-na-leitura-com-regime.md)). Os termos estão no [glossário](../glossario.md), e um trimestre inteiro conferido à mão, em [fase-2-exemplo.md](../qa/fase-2-exemplo.md). O código fica em `finance/reports`. Ainda não há telas.

## Rotas

Todas abaixo de `/api/companies/{company}/reports`. As respostas estão em [`openapi.json`](../openapi.json).

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/companies/{company}/reports/income-statement` | `reports.open` | O DRE de um período de até 12 meses, por competência (`accrual`, o padrão) ou por caixa (`cash`): as receitas e as despesas por grupo e conta, com os totais de cada mês e o resultado. | `ReportsTest#theAccrualStatementIsTheExample()`; `ReportsTest#theCashStatementIsTheExample()` |

## Regras de negócio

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
| Os números de um relatório são do mesmo instante, mesmo que alguém grave no meio da leitura, e a consulta não grava | — | `ReportSnapshotTest#theIncomeStatementIsOfOneInstant()` |
| Só quem tem a permissão dos relatórios os vê, e ela mostra os totais dos títulos a quem não consulta as contas a pagar nem as a receber | 403 sem corpo | `ReportsTest#onlyWhoOpensTheReportsSeesThem()` |

A permissão do módulo está no catálogo, em `acesso.md`. Nenhum campo do DRE é protegido, e a consulta não entra no histórico.

## Fatos publicados

Nenhum: o módulo só lê.

## Dados

O módulo não tem tabela. Ele lê pelas portas `TitleReadings` (`finance/titles-api`) e `ChartAccounts` (`finance/chart-api`).
