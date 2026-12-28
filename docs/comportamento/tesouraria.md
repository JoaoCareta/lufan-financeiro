# Tesouraria

Contexto: `treasury`.

As contas em que o dinheiro da empresa está, as transferências entre elas e o extrato de cada uma. O saldo é sempre a soma dos lançamentos ([ADR 0023](../adr/0023-caixa-por-lancamento.md)). Os termos estão no [glossário](../glossario.md). O código fica em `finance/treasury` e `finance/treasury-api`.

## Telas e ações

Ainda não há tela: a tesouraria só é lida e gravada pela API.

## Rotas

Todas abaixo de `/api/companies/{company}/treasury`. Os corpos e as respostas estão em [`openapi.json`](../openapi.json).

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/companies/{company}/treasury/accounts` | `treasury.open`; os valores, `treasury.data.balances` | As contas, com as inativas, em ordem alfabética, e o total delas. Sem a permissão dos saldos, o inicial, o atual e o total vão nulos. | `TreasuryTest#anAccountIsRegisteredListedAndEdited()`; `TreasuryFieldsTest#balancesLeaveOnlyForWhoMaySeeThem()` |
| `POST /api/companies/{company}/treasury/accounts` | `treasury.write` | Cadastra uma conta, ativa e na revisão 1, com o saldo inicial. O reenvio do mesmo `requestId` com os mesmos dados devolve a conta que já criou. | `TreasuryTest#anAccountIsRegisteredListedAndEdited()`; `TreasuryRacesTest#oneRequestSentTwiceMovesTheCashOnce()` |
| `PUT /api/companies/{company}/treasury/accounts/{id}` | `treasury.write` | Grava o cadastro inteiro por cima, com o saldo inicial, a situação e a revisão lida. O dado bancário sem valor vai nulo: o que falta é recusado. O reenvio da mesma edição devolve a conta que ela gravou. | `TreasuryTest#anAccountIsRegisteredListedAndEdited()`; `TreasuryTest#theOpeningChangeEntersTheHistoryOnce()`; `ResponseContractTest#anEditNamesEveryField()` |
| `GET /api/companies/{company}/treasury/accounts/{id}/statement` | `treasury.data.balances` | O extrato do período, do dia mais antigo para o mais novo, em páginas de até 100, com o saldo depois de cada lançamento, o de antes da página e o do fim do período. | `TreasuryTest#theRunningBalanceContinuesAcrossPagesOfOneDay()`; `TreasuryTest#theStatementReadsIsoDatesInAnyLanguage()` |
| `POST /api/companies/{company}/treasury/transfers` | `treasury.transfer` | Tira de uma conta e põe na outra, no mesmo dia. O reenvio devolve a transferência já feita, sem mover o dinheiro de novo. | `TreasuryTest#aTransferMovesBothBalancesAndItsReversalReturnsThem()`; `TreasuryTest#aRepeatedTransferMovesTheCashOnce()` |
| `POST /api/companies/{company}/treasury/transfers/{id}/reversal` | `treasury.transfer` | Faz a transferência contrária, na data informada. O corpo leva o próprio `requestId`, e o reenvio devolve o estorno já feito. | `TreasuryTest#aTransferMovesBothBalancesAndItsReversalReturnsThem()`; `TreasuryTest#aRepeatedTransferMovesTheCashOnce()` |

## Regras de negócio

| Regra | Recusa | Prova |
|---|---|---|
| O nome da conta tem de 1 a 160 caracteres, sem contar os espaços das pontas, e é único na empresa, sem diferenciar caixa nem acento, contando as inativas | 400 `Informe um nome de até 160 caracteres.`; 409 `Já existe uma conta com este nome.` | `FinancialAccountTest#aNameIsUniqueInTheCompany()` |
| A conta em banco exige o banco, de até 80 caracteres. A agência e o número são opcionais, de até 20. O dinheiro em caixa não tem nenhum dos três | 400 `Informe o banco com até 80 caracteres.`; 400 `Informe agência e conta com até 20 caracteres.`; 400 `Dados bancários são só de conta em banco.` | `FinancialAccountTest#onlyABankAccountHasBankDetails()` |
| O saldo inicial vai de zero a 100 bilhões, sempre positivo, e `overdrawn` diz que a conta já devia. A data dele vai de 2000 a hoje | 400 `Informe o saldo inicial com até duas casas decimais.`; 400 `Informe uma data entre 01/01/2000 e hoje.` | `FinancialAccountTest#theOpeningMayBeOverdrawn()`; `FinancialAccountTest#theOpeningHasALimitAndADateUntilToday()` |
| A mudança do saldo inicial entra no histórico, uma vez só | — | `TreasuryTest#theOpeningChangeEntersTheHistoryOnce()` |
| A data do saldo inicial não passa da do primeiro lançamento | 409 `O saldo inicial não pode ser depois do primeiro movimento.` | `FinancialAccountTest#theOpeningStaysUntilTheFirstMovement()` |
| Só fica inativa a conta com saldo zero, contado depois da edição | 409 `Zere o saldo antes de inativar a conta.` | `FinancialAccountTest#onlyAnEmptyAccountIsDeactivated()`; `TreasuryRacesTest#anInactiveAccountNeverGetsATransfer()` |
| A conta inativa a que um estorno devolveu saldo ainda se renomeia e se reativa, mas a edição não lhe dá outro saldo | 409 `Zere o saldo antes de inativar a conta.` | `FinancialAccountTest#anInactiveAccountIsStillEdited()` |
| O saldo de um dia é o inicial mais os lançamentos até ele, e pode ser negativo. O total da empresa soma também as inativas | — | `StatementTest#theBalanceOfEachDay()`; `FinancialAccountTest#theBalanceIsTheOpeningAndTheMovements()`; `TreasuryTest#aReversalMayLeaveAnInactiveAccountWithBalance()` |
| O lançamento é maior que zero, tem uma descrição de 1 a 160 caracteres e data de 2000 a hoje | 400 `Informe um valor maior que zero, com até duas casas decimais.`; 400 `Informe uma descrição de até 160 caracteres.`; 400 `Informe uma data entre 01/01/2000 e hoje.` | `StatementTest#aMovementIsRefusedByItsAmountDateOrAccount()`; `StatementTest#aTypedAmountIsPositiveWithUpToTwoPlaces()` |
| A conta que recebe o lançamento é da empresa, está ativa e já tinha saldo inicial no dia dele | 400 `Escolha uma conta da empresa.`; 400 `A conta <nome> está inativa.`; 400 `A data é anterior ao saldo inicial da conta <nome>.` | `TreasuryTest#aTransferIsRefusedByItsAccounts()`; `PortContractTest#theCashRefusesWhatTheAccountCannotTake()` |
| A transferência é entre duas contas diferentes | 400 `Escolha duas contas diferentes.` | `TreasuryTest#aTransferIsRefusedByItsAccounts()` |
| A transferência tem um estorno só, também com dois pedidos ao mesmo tempo, e o estorno não se estorna | 409 `Esta transferência já foi estornada.`; 409 `Um estorno não pode ser estornado.` | `TransferTest#aTransferIsReversedOnceBetweenItsDateAndToday()`; `TreasuryRacesTest#twoReversalsLeaveOne()` |
| O estorno tem data entre a do original e hoje, e vale também para a conta já inativa | 400 `O estorno não pode ser anterior ao movimento.` | `StatementTest#aReversalUndoesOneMovementOnce()`; `TreasuryTest#aReversalMayLeaveAnInactiveAccountWithBalance()` |
| O lançamento de uma transferência não se estorna sozinho, nem pela porta `Cash`: só a transferência inteira | 409 `Este movimento é de uma transferência: estorne a transferência inteira.` | `TransferTest#oneSideOfATransferIsNotReversedAlone()`; `PortContractTest#theCashRefusesWhatTheAccountCannotTake()` |
| O extrato segue a ordem do dia, e não a de chegada, e o cursor só vale no período que o deu | 400 `Página inválida.` | `TreasuryTest#thePagesFollowTheDayAndNotTheArrival()`; `StatementTest#aPositionPointsAtTheEntriesAlreadyCounted()` |
| A lista e as somas de uma consulta são do mesmo instante, mesmo com outro comando gravando no meio dela | — | `TreasurySnapshotTest#theStatementClosesOnItsLastLine()`; `TreasurySnapshotTest#theTotalIsOfTheListedAccounts()` |
| O estorno não muda o saldo dos dias anteriores a ele | — | `TreasuryTest#anOldReversalLeavesTheClosedMonthAlone()` |
| O extrato vai do primeiro dia do mês até hoje, quando não se diz o período. Só com o fim, começa no primeiro dia do mês dele. O período tem no máximo 1 ano e começa no saldo inicial | 400 `O período máximo é de 1 ano.`; 400 `O período é anterior ao saldo inicial da conta.` | `StatementTest#withoutDatesItIsTheCurrentMonth()`; `StatementTest#aStatementCoversUpToOneYear()`; `StatementTest#theStatementStartsAtTheOpening()` |
| O lançamento e a transferência não se alteram nem se apagam, nem pela conta dona do banco | o banco recusa: "O caixa só aceita inclusão" | `TreasuryTest#theLedgerRefusesUpdateAndDelete()` |
| A edição de quem leu outra revisão é recusada | 409 `Este cadastro mudou; recarregue antes de salvar.` | `FinancialAccountTest#anEditOfAnotherRevisionIsRefused()`; `TreasuryRacesTest#twoEditsOfOneRevisionLeaveOne()` |
| O pedido repetido se confirma sem gravar de novo. Com outros dados, é recusado | 409 `Este cadastro mudou; recarregue antes de salvar.` | `TreasuryTest#aRepeatedTransferMovesTheCashOnce()`; `FinancialAccountTest#aReplayComparesEveryField()`; `TreasuryRacesTest#oneRequestSentTwiceMovesTheCashOnce()` |
| A conta e a transferência de outra empresa não existem aqui, nem para quem trabalha nas duas | 404 `Conta não encontrada.` ou `Transferência não encontrada.` | `TreasuryTest#anAccountIsRegisteredListedAndEdited()`; `TreasuryTest#aTransferMovesBothBalancesAndItsReversalReturnsThem()` |
| Quem não vê os saldos não lê o extrato e não grava, mesmo com a permissão de gravar | 403 sem corpo | `TreasuryFieldsTest#balancesLeaveOnlyForWhoMaySeeThem()` |

As permissões do módulo estão no catálogo, em `acesso.md`. Entram no histórico a mudança do saldo inicial (`treasury.opening.change`, com a revisão), a transferência (`treasury.transfer.create`) e o estorno dela (`treasury.transfer.reverse`), os dois com a data e o id da transferência original.

## Fatos publicados

| Fato | Quando | Quem consome | Prova |
|---|---|---|---|
| `TreasuryChanged(company)` | Uma conta foi cadastrada ou alterada, ou uma transferência foi feita ou estornada. O pedido repetido não publica. O lançamento feito pela porta `Cash` também não: quem a chama publica o próprio fato | Ninguém ainda | `TreasuryTest#aRepeatedTransferMovesTheCashOnce()` |

## Dados

- `financial_account`: as contas, com a chave `(company_id, id)`. Únicos por empresa: `name` e `request_id`. Não há coluna de saldo.
- `treasury_transfer`: as transferências, com os estornos. Únicos por empresa: `request_id` e `reverses_id`, que é a rede contra dois estornos da mesma.
- `cash_movement`: os lançamentos, com o valor com sinal. `entry_number` é a ordem de chegada, que desempata os do mesmo dia: tem buracos e não é número de documento. O índice `ix_cash_movement_statement` atende o extrato e os saldos, e o `ix_cash_movement_company_id_occurred_on`, a soma por dia.

Os outros contextos usam as portas de `finance/treasury-api`. `Cash` lança e estorna dentro da transação de quem chama, que já travou a empresa (`PortContractTest#theCashJoinsTheTransactionOfTheCaller()`). `FinancialAccounts` devolve o nome e a situação das contas (`PortContractTest#theAccountsAnswerWithTheSummariesOfTheCompany()`).

Os relatórios leem pela porta `CashReadings`, que não confere permissão:

- `balances`: o saldo de cada conta no fim de um dia, com as inativas e sem as abertas depois dele (`PortContractTest#theBalancesAreOfTheEndOfTheDay()`).
- `daily`: as entradas e as saídas de cada dia, sem as transferências nem os estornos delas. O estorno de um título é um movimento no sentido contrário (`PortContractTest#theCashOfADayLeavesTransfersOut()`).
- `opened`: o saldo inicial das contas que começaram no período (`PortContractTest#theAccountsOpenedInThePeriodBringTheirOpening()`).

Ela lê na transação de quem chama, e fora de uma falha, como a `TitleReadings` (`PortContractTest#theReadingsJoinTheTransactionOfTheCaller()`).
