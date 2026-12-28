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
| `GET /api/companies/{company}/payables/{id}` | `payables.open` | A ficha do título, com as parcelas do mesmo lançamento. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitlesTest#aTitleOfTheOtherKindDoesNotExist()` |
| `PUT /api/companies/{company}/payables/{id}` | `payables.write` | Grava o título inteiro por cima, com a revisão lida, e muda só esta parcela. O reenvio da mesma edição devolve o que ela gravou. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `ResponseContractTest#anEditNamesEveryField()` |
| `POST /api/companies/{company}/payables/{id}/cancellation` | `payables.write` | Cancela com o motivo e a revisão lida. O título continua no cadastro. O reenvio com o mesmo motivo devolve a ficha. | `TitlesTest#cancellingTwiceEntersTheHistoryOnce()`; `TitlesTest#aCancellationOfAnotherRevisionIsRefused()` |
| `GET /api/companies/{company}/receivables` | `receivables.open` | As contas a receber, por vencimento, em páginas de até 100, com os filtros e os totais do que o filtro acha em todas as páginas. | `TitlesTest#theListFiltersAndTotals()`; `TitlesTest#thePagesCoverEveryTitleOnce()` |
| `POST /api/companies/{company}/receivables` | `receivables.write` | Lança em 1 a 60 parcelas mensais e devolve a ficha da primeira. O reenvio do mesmo `requestId` com os mesmos dados devolve as que já lançou. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitleRacesTest#oneRequestSentTwiceIssuesOnce()` |
| `GET /api/companies/{company}/receivables/{id}` | `receivables.open` | A ficha do título, com as parcelas do mesmo lançamento. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitlesTest#aTitleOfTheOtherKindDoesNotExist()` |
| `PUT /api/companies/{company}/receivables/{id}` | `receivables.write` | Grava o título inteiro por cima, com a revisão lida, e muda só esta parcela. O reenvio da mesma edição devolve o que ela gravou. | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `ResponseContractTest#anEditNamesEveryField()` |
| `POST /api/companies/{company}/receivables/{id}/cancellation` | `receivables.write` | Cancela com o motivo e a revisão lida. O título continua no cadastro. O reenvio com o mesmo motivo devolve a ficha. | `TitlesTest#cancellingTwiceEntersTheHistoryOnce()`; `TitlesTest#aCancellationOfAnotherRevisionIsRefused()` |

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
| O valor não muda enquanto houver liquidação de pé | 409 `Estorne as liquidações antes de mudar o valor.` | `TitleTest#theAmountIsKeptWhileASettlementStands()` |
| O cancelamento exige um motivo de 1 a 500 caracteres e nenhuma liquidação de pé | 400 `Informe o motivo com até 500 caracteres.`; 409 `Estorne as liquidações antes de cancelar.` | `TitleTest#aCancellationNeedsAReasonAndNoSettlement()` |
| O título cancelado não se altera nem se cancela por outro motivo | 409 `Este título foi cancelado.` | `TitlesTest#cancellingTwiceEntersTheHistoryOnce()` |
| O cancelado conta na quantidade de títulos e não soma no valor nem no saldo dos totais | — | `TitlesTest#theListFiltersAndTotals()` |
| A lista e os totais de uma consulta são do mesmo instante, e a ficha e as parcelas dela também | — | `TitleSnapshotTest#theTotalsAreOfTheListedTitles()`; `TitleSnapshotTest#theRecordAgreesWithItsInstallments()` |
| A edição e o cancelamento de quem leu outra revisão são recusados | 409 `Este cadastro mudou; recarregue antes de salvar.` | `TitleRacesTest#twoEditsOfOneRevisionLeaveOne()`; `TitlesTest#aCancellationOfAnotherRevisionIsRefused()` |
| Um cancelamento e uma edição ao mesmo tempo nunca valem os dois | 409 `Este título foi cancelado.` ou `Este cadastro mudou; recarregue antes de salvar.` | `TitleRacesTest#aCancellationAndAnEditNeverBothHold()` |
| O lançamento repetido se confirma sem gravar de novo, também depois que uma parcela foi liquidada | — | `TitlesTest#aLostAnswerIsRepeatedAfterASettlement()`; `TitleRacesTest#oneRequestSentTwiceIssuesOnce()` |
| Quem lançou, editou ou cancelou fica no histórico, uma linha por pedido. O repetido e o recusado não entram | — | `TitlesTest#issuingAndEditingEnterTheHistoryOnce()`; `TitlesTest#aRefusedIssueOrEditLeavesNoHistory()`; `TitlesTest#cancellingTwiceEntersTheHistoryOnce()` |
| O pedido repetido com outros dados, ou na outra natureza, é recusado | 409 `Este cadastro mudou; recarregue antes de salvar.` | `TitlesTest#theSameRequestWithOtherDataConflicts()` |
| O título da outra natureza e o de outra empresa não existem aqui | 404 `Título não encontrado.` | `TitlesTest#aTitleOfTheOtherKindDoesNotExist()` |
| Quem só consulta uma natureza não lê a outra | 403 sem corpo | `TitlesTest#whoOnlySeesReceivablesIsRefusedAtPayables()` |

As permissões dos dois módulos estão no catálogo, em `acesso.md`. Entram no histórico o lançamento (`titles.issue`), a edição (`titles.edit`) e o cancelamento (`titles.cancel`), com a revisão. O lançamento em parcelas tem uma linha só, na primeira, com a quantidade delas. O valor não vai no detalhe, e o motivo fica só no título, porque pode citar uma pessoa.

## Fatos publicados

| Fato | Quando | Quem consome | Prova |
|---|---|---|---|
| `TitlesChanged(company)` | Um lançamento foi feito, ou um título foi alterado ou cancelado. O pedido repetido não publica | Ninguém ainda | `TitlesTest#aPlanIsIssuedReadAndEdited()`; `TitlesTest#aLostAnswerIsRepeatedAfterASettlement()` |

## Dados

- `title`: os títulos, com a chave `(company_id, id)`. `plan_id` com `installment` é único na empresa, e é a rede contra o lançamento repetido. O índice `ix_title_company_id_kind_due_date_id` atende a lista. A situação e o vencido não têm coluna.

Os nomes do parceiro e da conta vêm das portas `Parties` e `ChartAccounts`, numa chamada a cada uma por página. Nenhuma porta deste contexto é publicada ainda.
