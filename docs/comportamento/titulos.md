# Títulos

Contexto: `titles`.

As contas a pagar e a receber da empresa, uma por parcela. As duas são o mesmo título, com natureza ([ADR 0024](../adr/0024-um-titulo-so-com-natureza.md)). Os termos estão no [glossário](../glossario.md). O código fica em `finance/titles` e `finance/titles-api`.

## Telas e ações

Ainda não há tela: os títulos só são lidos e gravados pela API.

## Rotas

As duas naturezas têm as mesmas rotas. Os corpos e as respostas estão em [`openapi.json`](../openapi.json).

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/companies/{company}/payables` | `payables.open` | As contas a pagar, por vencimento, em páginas de até 100, com os filtros e os totais do que o filtro acha em todas as páginas. | `TitlesTest#theListFiltersAndTotals()`; `TitlesTest#thePagesCoverEveryTitleOnce()` |
| `POST /api/companies/{company}/payables` | `payables.write` | Lança em 1 a 60 parcelas mensais e devolve a ficha da primeira. O reenvio do mesmo `requestId` com os mesmos dados devolve as que já lançou. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitleRacesTest#oneRequestSentTwiceIssuesOnce()` |
| `GET /api/companies/{company}/payables/{id}` | `payables.open` | A ficha do título, com as parcelas do mesmo lançamento e as liquidações dele, por data, também as estornadas. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitlesTest#aTitleOfTheOtherKindDoesNotExist()` |
| `PUT /api/companies/{company}/payables/{id}` | `payables.write` | Grava o título inteiro por cima, com a revisão lida, e muda só esta parcela. O reenvio da mesma edição devolve o que ela gravou. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `ResponseContractTest#anEditNamesEveryField()` |
| `POST /api/companies/{company}/payables/{id}/cancellation` | `payables.write` | Cancela com o motivo e a revisão lida. O título continua no cadastro. O reenvio com o mesmo motivo devolve a ficha. | `TitlesTest#cancellingTwiceEntersTheHistoryOnce()`; `TitlesTest#aCancellationOfAnotherRevisionIsRefused()` |
| `POST /api/companies/{company}/payables/{id}/settlements` | `payables.settle` | Liquida o título, inteiro ou em parte: baixa o principal do saldo e tira o dinheiro da conta financeira. Devolve a ficha. O reenvio do mesmo `requestId` com os mesmos dados não liquida outra vez. | `SettlementsTest#aPayableLeavesTheCashAndAReceivableEnters()`; `SettlementsTest#aRepeatedSettlementCountsOnce()` |
| `POST /api/companies/{company}/payables/{id}/settlements/{settlement}/reversal` | `payables.settle` | Estorna a liquidação, com o dia e o motivo: devolve o principal ao saldo e o dinheiro à conta. Devolve a ficha. O reenvio do mesmo `requestId` não estorna outra vez. | `SettlementsTest#theReversalReopensTheTitleAndReturnsTheCash()`; `SettlementRacesTest#oneRequestSentTwiceCountsOnce()` |
| `GET /api/companies/{company}/receivables` | `receivables.open` | As contas a receber, por vencimento, em páginas de até 100, com os filtros e os totais do que o filtro acha em todas as páginas. | `TitlesTest#theListFiltersAndTotals()`; `TitlesTest#thePagesCoverEveryTitleOnce()` |
| `POST /api/companies/{company}/receivables` | `receivables.write` | Lança em 1 a 60 parcelas mensais e devolve a ficha da primeira. O reenvio do mesmo `requestId` com os mesmos dados devolve as que já lançou. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitleRacesTest#oneRequestSentTwiceIssuesOnce()` |
| `GET /api/companies/{company}/receivables/{id}` | `receivables.open` | A ficha do título, com as parcelas do mesmo lançamento e as liquidações dele, por data, também as estornadas. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitlesTest#aTitleOfTheOtherKindDoesNotExist()` |
| `PUT /api/companies/{company}/receivables/{id}` | `receivables.write` | Grava o título inteiro por cima, com a revisão lida, e muda só esta parcela. O reenvio da mesma edição devolve o que ela gravou. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `ResponseContractTest#anEditNamesEveryField()` |
| `POST /api/companies/{company}/receivables/{id}/cancellation` | `receivables.write` | Cancela com o motivo e a revisão lida. O título continua no cadastro. O reenvio com o mesmo motivo devolve a ficha. | `TitlesTest#cancellingTwiceEntersTheHistoryOnce()`; `TitlesTest#aCancellationOfAnotherRevisionIsRefused()` |
| `POST /api/companies/{company}/receivables/{id}/settlements` | `receivables.settle` | Liquida o título, inteiro ou em parte: baixa o principal do saldo e põe o dinheiro na conta financeira. Devolve a ficha. O reenvio do mesmo `requestId` com os mesmos dados não liquida outra vez. | `SettlementsTest#aPayableLeavesTheCashAndAReceivableEnters()`; `SettlementsTest#aRepeatedSettlementCountsOnce()` |
| `POST /api/companies/{company}/receivables/{id}/settlements/{settlement}/reversal` | `receivables.settle` | Estorna a liquidação, com o dia e o motivo: devolve o principal ao saldo e o dinheiro à conta. Devolve a ficha. O reenvio do mesmo `requestId` não estorna outra vez. | `SettlementsTest#theReversalReopensTheTitleAndReturnsTheCash()`; `SettlementRacesTest#oneRequestSentTwiceCountsOnce()` |

## Regras de negócio

| Regra | Recusa | Prova |
|---|---|---|
| A descrição tem de 1 a 160 caracteres, sem contar os espaços das pontas. O documento, de até 60, e a observação, de até 500, são opcionais | 400 `Informe uma descrição de até 160 caracteres.`; 400 `Informe um documento de até 60 caracteres.`; 400 `Informe uma observação de até 500 caracteres.` | `TitleTest#theTextsAreCleanedAndLimited()` |
| O valor é maior que zero e tem até duas casas | 400 `Informe um valor maior que zero, com até duas casas decimais.` | `TitleTest#theAmountIsPositiveAndHasTwoDecimals()` |
| O lançamento tem de 1 a 60 parcelas, com ao menos um centavo cada. A diferença dos centavos fica na última | 400 `Informe de 1 a 60 parcelas.` | `InstallmentPlanTest#aPlanHasFromOneToSixtyInstallments()`; `InstallmentPlanTest#oneHundredInThree()` |
| As parcelas vencem no mesmo dia de cada mês, ou no último dia do mês mais curto, e levam todas a mesma competência | — | `InstallmentPlanTest#oneHundredInThree()` |
| A competência é um mês de 2000 a 2100 e não depende do vencimento | 400 `Informe uma competência entre 2000 e 2100.` | `TitleTest#theCompetenceAndTheDueDateStayInTheCentury()` |
| O título a receber exige um cliente | 400 `Escolha um cliente.` | `ClassificationTest#aReceivableNeedsACustomer()` |
| O título a pagar aceita um fornecedor, um colaborador ou nenhum parceiro | 400 `Escolha um parceiro que seja fornecedor ou colaborador.` | `ClassificationTest#aPayableTakesNobodyASupplierOrAnEmployee()` |
| O parceiro é da empresa e está ativo | 400 `Escolha um parceiro ativo.` | `ClassificationTest#thePartyIsAnActiveOneOfTheCompany()`; `TitlesTest#aPartyOrAnAccountOfAnotherCompanyIsRefused()` |
| A conta do plano é da empresa e está ativa, com o grupo dela. É de receita no título a receber e de despesa no título a pagar | 400 `Escolha uma conta ativa do plano.`; 400 `Escolha uma conta de receita.`; 400 `Escolha uma conta de despesa.` | `ClassificationTest#theAccountIsAUsableOneOfTheSameNature()`; `TitlesTest#aPartyOrAnAccountOfAnotherCompanyIsRefused()` |
| O parceiro e a conta que o título já cita continuam na lista e na ficha depois de inativos, e a edição os aceita | — | `ClassificationTest#whatTheTitleAlreadyCitesStaysAccepted()`; `TitlesTest#anInactivePartyStaysReadableAndIsRefusedInANewTitle()` |
| O título em aberto que venceu antes do dia corrente da empresa está vencido. O que vence hoje, não | — | `TitleTest#dueTodayIsNotOverdueAndYesterdayIs()`; `TitlesTest#overdueFollowsTheDayOfTheCompany()` |
| O valor não muda enquanto houver liquidação de pé | 409 `Estorne as liquidações antes de mudar o valor.` | `TitleTest#theAmountIsKeptWhileASettlementStands()`; `SettlementsTest#aSettledTitleKeepsItsAmountAndIsNotCancelled()` |
| O cancelamento exige um motivo de 1 a 500 caracteres e nenhuma liquidação de pé | 400 `Informe o motivo com até 500 caracteres.`; 409 `Estorne as liquidações antes de cancelar.` | `TitleTest#aCancellationNeedsAReasonAndNoSettlement()`; `SettlementsTest#aSettledTitleKeepsItsAmountAndIsNotCancelled()` |
| O título cancelado não se altera, não se liquida nem se cancela por outro motivo | 409 `Este título foi cancelado.` | `TitlesTest#cancellingTwiceEntersTheHistoryOnce()`; `SettlementTest#aCancelledTitleIsNotSettled()` |
| O cancelado conta na quantidade de títulos e não soma no valor nem no saldo dos totais | — | `TitlesTest#theListFiltersAndTotals()` |
| A lista e os totais de uma consulta são do mesmo instante, e a ficha, as parcelas e as liquidações dela também | — | `TitleSnapshotTest#theTotalsAreOfTheListedTitles()`; `TitleSnapshotTest#theRecordAgreesWithItsInstallments()`; `TitleSnapshotTest#theRecordAgreesWithItsSettlements()` |
| A edição e o cancelamento de quem leu outra revisão são recusados | 409 `Este cadastro mudou; recarregue antes de salvar.` | `TitleRacesTest#twoEditsOfOneRevisionLeaveOne()`; `TitlesTest#aCancellationOfAnotherRevisionIsRefused()` |
| Um cancelamento e uma edição ao mesmo tempo nunca valem os dois | 409 `Este título foi cancelado.` ou `Este cadastro mudou; recarregue antes de salvar.` | `TitleRacesTest#aCancellationAndAnEditNeverBothHold()` |
| O lançamento repetido se confirma sem gravar de novo, também depois que uma parcela foi liquidada | — | `TitlesTest#aLostAnswerIsRepeatedAfterASettlement()`; `TitleRacesTest#oneRequestSentTwiceIssuesOnce()` |
| Quem lançou, editou ou cancelou fica no histórico, uma linha por pedido, e quem liquidou ou estornou também. O repetido e o recusado não entram | — | `TitlesTest#issuingAndEditingEnterTheHistoryOnce()`; `SettlementsTest#theReversalReopensTheTitleAndReturnsTheCash()`; `TitlesTest#aRefusedIssueOrEditLeavesNoHistory()`; `TitlesTest#cancellingTwiceEntersTheHistoryOnce()` |
| O pedido repetido com outros dados, ou na outra natureza, é recusado | 409 `Este cadastro mudou; recarregue antes de salvar.` | `TitlesTest#theSameRequestWithOtherDataConflicts()` |
| O título da outra natureza e o de outra empresa não existem aqui | 404 `Título não encontrado.` | `TitlesTest#aTitleOfTheOtherKindDoesNotExist()` |
| Quem só consulta uma natureza não lê a outra | 403 sem corpo | `TitlesTest#whoOnlySeesReceivablesIsRefusedAtPayables()` |
| O principal é maior que zero e vai até o saldo do título. Só ele baixa do saldo | 400 `Informe o principal de até R$ 40,00.`, com o saldo do título | `SettlementTest#thePrincipalIsPositiveAndUpToTheBalance()`; `SettlementTest#theWholeCycle()` |
| Os juros, a multa e o desconto vão de zero ao teto de um documento e passam só pelo caixa | 400 `Informe juros, multa e desconto com até duas casas decimais.` | `SettlementTest#interestFineAndDiscountGoFromZeroToTheCap()` |
| O desconto é menor que a soma do principal, dos juros e da multa: sempre passa dinheiro pelo caixa | 400 `O desconto precisa ser menor que a soma do principal, dos juros e da multa.` | `SettlementTest#theDiscountIsSmallerThanTheSum()` |
| A data da liquidação vai de 2000 até hoje, e o meio de pagamento é um dos cinco | 400 `Informe uma data entre 01/01/2000 e hoje.`; 400 `Meio de pagamento desconhecido.` | `SettlementTest#theDayIsPastAndTheMethodIsKnown()` |
| O título a pagar tira o dinheiro da conta, e o a receber põe, com a descrição do título no extrato | — | `SettlementTest#theCashFollowsTheKind()`; `SettlementsTest#aPayableLeavesTheCashAndAReceivableEnters()` |
| A conta financeira é uma ativa da empresa, e o saldo inicial dela não é depois da data. A recusa não deixa nada gravado | 400 `Escolha uma conta da empresa.`; 400 `A conta <nome> está inativa.`; 400 `A data é anterior ao saldo inicial da conta <nome>.` | `SettlementsTest#aRefusalOfTheTreasuryLeavesNothingBehind()` |
| Uma falha depois de o dinheiro ser gravado, em qualquer passo até confirmar, desfaz tudo, e o mesmo pedido pode ser repetido | — | `SettlementsTest#aFailureAfterTheCashUndoesEverything()` |
| O estorno devolve o dinheiro também à conta já inativa | — | `SettlementsTest#aReversalReachesAnInactiveAccountAndItsKeyServesOneSettlement()` |
| A chave de um estorno vale para uma liquidação só | 409 `Este cadastro mudou; recarregue antes de salvar.` | `SettlementsTest#aReversalReachesAnInactiveAccountAndItsKeyServesOneSettlement()` |
| Duas liquidações ao mesmo tempo nunca passam do saldo | 400 `Informe o principal de até R$ 40,00.`, com o saldo que sobrou | `SettlementRacesTest#twoSettlementsNeverPassTheBalance()` |
| Uma liquidação e um cancelamento ao mesmo tempo nunca valem os dois | 409 `Este título foi cancelado.` ou `Estorne as liquidações antes de cancelar.` | `SettlementRacesTest#aSettlementAndACancellationNeverBothHold()` |
| O estorno tem um motivo de 1 a 500 caracteres e a data entre a da liquidação e hoje | 400 `Informe o motivo com até 500 caracteres.`; 400 `O estorno não pode ser anterior à liquidação.` | `SettlementTest#aReversalNeedsAReasonAndADayFromTheSettlementOn()` |
| A liquidação tem um estorno só, também com dois pedidos ao mesmo tempo | 409 `Esta liquidação já foi estornada.` | `SettlementTest#aSettlementIsReversedOnce()`; `SettlementRacesTest#twoReversalsLeaveOne()` |
| A liquidação repetida se confirma sem gravar de novo, também depois que o saldo acabou. Com outros dados, ou em outro título, é recusada | 409 `Este cadastro mudou; recarregue antes de salvar.` | `SettlementTest#aReplayComparesEveryField()`; `SettlementsTest#aLostAnswerIsRepeatedAfterTheBalanceIsGone()`; `SettlementsTest#aRepeatedSettlementCountsOnce()` |
| A liquidação de outro título, da outra natureza ou de outra empresa não existe aqui | 404 `Liquidação não encontrada.` ou `Título não encontrado.` | `SettlementsTest#aSettlementOfAnotherTitleDoesNotExist()` |
| Quem lança não liquida, e quem liquida uma natureza não liquida a outra | 403 sem corpo | `SettlementsTest#settlingNeedsItsOwnPermission()` |
| O caixa e os títulos dizem o mesmo: o que as liquidações e os estornos movimentaram, e o valor menos o saldo de cada título | — | `SettlementsTest#theBooksAgree()` |

As permissões dos dois módulos estão no catálogo, em `acesso.md`. Entram no histórico o lançamento (`titles.issue`), a edição (`titles.edit`) e o cancelamento (`titles.cancel`), com a revisão. O lançamento em parcelas tem uma linha só, na primeira, com a quantidade delas. A liquidação (`titles.settle`) e o estorno dela (`titles.settlement.reverse`) entram no título, com o id da liquidação. O valor não vai no detalhe, e o motivo fica só no título, porque pode citar uma pessoa.

## Fatos publicados

| Fato | Quando | Quem consome | Prova |
|---|---|---|---|
| `TitlesChanged(company)` | Um lançamento foi feito, ou um título foi alterado, cancelado ou liquidado, ou teve uma liquidação estornada. O pedido repetido não publica | Ninguém ainda | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitlesTest#aLostAnswerIsRepeatedAfterASettlement()` |

## Dados

- `title`: os títulos, com a chave `(company_id, id)`. `plan_id` com `installment` é único na empresa, e é a rede contra o lançamento repetido. O índice `ix_title_company_id_kind_due_date_id` atende a lista, e o `ix_title_company_id_competence`, a soma por competência. A situação e o vencido não têm coluna.
- `title_settlement`: as liquidações, só de inclusão. O id é o do movimento em `cash_movement`, com chave estrangeira. O índice `ix_title_settlement_company_id_settled_on` é para as consultas por data.
- `title_settlement_reversal`: os estornos das liquidações, só de inclusão, um por liquidação, também com o id do movimento deles.

O dinheiro passa pela porta `Cash`, da Tesouraria, na mesma transação ([ADR 0025](../adr/0025-liquidacao-e-caixa-na-mesma-transacao.md)). Os nomes do parceiro, da conta do plano e da conta financeira vêm das portas `Parties`, `ChartAccounts` e `FinancialAccounts`, numa chamada a cada uma.

Os relatórios leem pela porta `TitleReadings` (`finance/titles-api`), que soma no banco e não confere permissão:

- `accrued`: o valor dos títulos por mês de competência, natureza e conta, sem os cancelados (`PortContractTest#theTitlesAccrueInTheirMonth()`).
- `settled`: o principal, os juros, a multa e o desconto por mês, natureza e conta. O estorno entra negativo, no mês dele, e o título cancelado depois de pago continua (`PortContractTest#theSettlementsAndTheReversalsCountInTheirOwnMonths()`).
- `received`: os clientes que mais pagaram no mês, pelo que passou no caixa menos os estornos (`PortContractTest#theBiggestCustomersComeFirst()`).
- `outstanding`: os saldos em aberto por vencimento e natureza, até um dia, com os vencidos (`PortContractTest#theOpenBalancesAreDueUntilTheDay()`).

Ela lê na transação de quem chama, e fora de uma falha: as leituras de um relatório têm de ser do mesmo instante (`PortContractTest#theReadingsJoinTheTransactionOfTheCaller()`).
