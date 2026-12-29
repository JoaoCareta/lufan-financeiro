# Tesouraria

Contexto: `treasury`.

As contas em que o dinheiro da empresa está, as transferências entre elas e o extrato de cada uma. O saldo é sempre a soma dos lançamentos ([ADR 0023](../adr/0023-caixa-por-lancamento.md)). Os termos estão no [glossário](../glossario.md). O código fica em `finance/treasury` e `finance/treasury-api`.

## Telas e ações

| Tela | Ação | Rota | Permissão | Prova |
|---|---|---|---|---|
| Tesouraria | Ver o saldo de cada conta e o total. As inativas só aparecem a pedido, a não ser que ainda tenham saldo; a escolha continua quando se volta de um extrato ou formulário | `GET /api/companies/{company}/treasury/accounts` | `treasury.open`; os valores, `treasury.data.balances` | `treasury.test.tsx › contas > mostra o saldo de cada conta e o total` `treasury.test.tsx › contas > a conta inativa com saldo aparece mesmo com os inativos escondidos, e a zerada, só quando a pessoa pede` |
| Tesouraria | Ler os nomes das contas sem nenhum valor, com o motivo, e sem abrir o extrato | `GET /api/companies/{company}/treasury/accounts` | `treasury.open`, sem `treasury.data.balances` | `treasury.test.tsx › contas > sem ver os saldos, a lista diz que falta a permissão e não abre o extrato` `treasury.spec.ts › quem não vê os saldos lê os nomes das contas sem os valores, e a tela diz por quê` |
| Tesouraria | Distinguir a empresa sem contas da que só tem inativas, e tentar de novo quando a leitura falha | `GET /api/companies/{company}/treasury/accounts` | `treasury.open` | `treasury.test.tsx › contas > sem nenhuma conta, a tela diz isso: %o` `treasury.test.tsx › contas > só com inativas zeradas, a lista diz por que está vazia` `treasury.test.tsx › contas > a leitura que falha não mostra saldo nenhum e tenta de novo` |
| Tesouraria (todas) | Não ver comando nenhum, nem abrir formulário pelo endereço | `GET /api/companies/{company}/treasury/accounts` | `treasury.open`, sem `treasury.write` nem `treasury.transfer` | `treasury.test.tsx › contas > quem só consulta não vê comando nem abre o formulário pelo endereço: %s` `treasury.test.tsx › contas > cada permissão mostra só os comandos dela: %s` |
| Tesouraria › Nova conta | Cadastrar uma conta em banco ou o dinheiro em caixa, com o saldo inicial positivo ou negativo e a recusa no campo de que ela fala | `POST /api/companies/{company}/treasury/accounts` | `treasury.write` | `treasury.test.tsx › cadastro de conta > o saldo inicial negativo vai com overdrawn, e dois cliques mandam um pedido só` `treasury.spec.ts › cria duas contas, transfere com a resposta perdida no caminho, confere os saldos e o extrato, e estorna` |
| Tesouraria › Editar conta | Mudar o cadastro inteiro, reenviar quando a resposta não chega e recarregar quando outra pessoa mudou a conta | `PUT /api/companies/{company}/treasury/accounts/{id}` | `treasury.write` | `treasury.test.tsx › cadastro de conta > a edição começa com o que está gravado e manda o cadastro inteiro, com a situação e a revisão lidas` `treasury.test.tsx › cadastro de conta > a edição sem resposta se confirma no reenvio de quem saiu e voltou, com a revisão lida antes dela` `treasury.test.tsx › cadastro de conta > o cadastro que outra pessoa mudou se recarrega, depois de perguntar` |
| Tesouraria | Inativar e reativar uma conta, lendo antes o efeito, com a recusa da que ainda tem saldo | `PUT /api/companies/{company}/treasury/accounts/{id}` | `treasury.write` | `treasury.test.tsx › cadastro de conta > a conta com saldo não se inativa, e a zerada pergunta antes e se reativa` |
| Tesouraria › Nova transferência | Transferir entre duas contas ativas, com a recusa no campo de que ela fala e o reenvio quando a resposta não chega. Com menos de duas contas ativas, o botão não aparece | `POST /api/companies/{company}/treasury/transfers` | `treasury.transfer` | `treasury.test.tsx › transferência > começa com a data de hoje, só oferece as contas ativas e volta à lista com os saldos novos` `treasury.test.tsx › transferência > para a mesma conta é recusada antes de enviar` `treasury.test.tsx › transferência > sem resposta, o reenvio de quem saiu e voltou leva a mesma chave` `treasury.spec.ts › cria duas contas, transfere com a resposta perdida no caminho, confere os saldos e o extrato, e estorna` |
| Tesouraria › Extrato | Ver o saldo anterior, o de cada movimento e o final, e continuar a conta na página seguinte. Se um movimento entrou entre as duas, o extrato recomeça da primeira e diz por quê | `GET /api/companies/{company}/treasury/accounts/{id}/statement` | `treasury.data.balances` | `treasury.test.tsx › extrato > mostra saldo anterior, corrente e final, e a página seguinte continua a conta` `treasury.test.tsx › extrato > o movimento gravado entre duas páginas faz o extrato recomeçar da primeira, e a tela diz isso` `treasury.test.tsx › extrato > sem movimento no período, diz isso e mantém os saldos` |
| Tesouraria › Extrato | Escolher o período, que fica no endereço, e ler junto do filtro por que ele foi recusado | `GET /api/companies/{company}/treasury/accounts/{id}/statement` | `treasury.data.balances` | `treasury.test.tsx › extrato > o período escolhido vai no endereço e na leitura; os campos começam com o que valeu` `treasury.test.tsx › extrato > o período recusado diz o motivo no filtro: %s` |
| Tesouraria › Extrato › Estornar transferência | Estornar uma transferência na data informada, lendo antes para que lado o valor volta. A já estornada e o estorno não oferecem o botão | `POST /api/companies/{company}/treasury/transfers/{id}/reversal` | `treasury.transfer` | `treasury.test.tsx › estorno > pede a data e diz o efeito, e volta ao extrato do mesmo período com o que mudou` `treasury.test.tsx › estorno > a transferência estornada não oferece outro estorno, nem o estorno, nem o que não é transferência` `treasury.spec.ts › cria duas contas, transfere com a resposta perdida no caminho, confere os saldos e o extrato, e estorna` |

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
| A mudança do saldo inicial entra no histórico, uma vez só, com o valor e a data de antes e os novos: a edição grava por cima | — | `TreasuryTest#theOpeningChangeEntersTheHistoryOnce()` |
| A data do saldo inicial não passa da do primeiro lançamento | 409 `O saldo inicial não pode ser depois do primeiro movimento.` | `FinancialAccountTest#theOpeningStaysUntilTheFirstMovement()` |
| Só fica inativa a conta com saldo zero, contado depois da edição | 409 `Zere o saldo antes de inativar a conta.` | `FinancialAccountTest#onlyAnEmptyAccountIsDeactivated()`; `TreasuryRacesTest#anInactiveAccountNeverGetsATransfer()` |
| A conta inativa a que um estorno devolveu saldo ainda se renomeia e se reativa, mas a edição não lhe dá outro saldo | 409 `Zere o saldo antes de inativar a conta.` | `FinancialAccountTest#anInactiveAccountIsStillEdited()` |
| A inativação da conta entra no histórico, uma vez só. Reativar não entra. A edição que também muda o saldo inicial deixa uma linha de cada | — | `TreasuryTest#onlyTheDeactivationOfAnAccountEntersTheHistory()`; `FinancialAccountTest#onlyAnActiveAccountIsDeactivated()` |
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

As permissões do módulo estão no catálogo, em `acesso.md`. Entram no histórico a mudança do saldo inicial (`treasury.opening.change`, com o que mudou no valor e na data, de antes → depois), a inativação de uma conta (`treasury.account.deactivate`, com a revisão), a transferência (`treasury.transfer.create`) e o estorno dela (`treasury.transfer.reverse`), os dois com a data e o id da transferência original.

## Fatos publicados

| Fato | Quando | Quem consome | Prova |
|---|---|---|---|
| `TreasuryChanged(company)` | Uma conta foi cadastrada ou alterada, ou uma transferência foi feita ou estornada. O pedido repetido não publica. O lançamento feito pela porta `Cash` também não: quem a chama publica o próprio fato | Ninguém ainda | `TreasuryTest#aRepeatedTransferMovesTheCashOnce()` |

## Dados

- `financial_account`: as contas, com a chave `(company_id, id)`. Únicos por empresa: `name` e `request_id`. Não há coluna de saldo.
- `treasury_transfer`: as transferências, com os estornos. Únicos por empresa: `request_id` e `reverses_id`, que é a rede contra dois estornos da mesma.
- `cash_movement`: os lançamentos, com o valor com sinal. `entry_number` é a ordem de chegada, que desempata os do mesmo dia: tem buracos e não é número de documento. O índice `ix_cash_movement_statement` atende o extrato e os saldos, e o `ix_cash_movement_company_id_occurred_on`, a soma por dia e os saldos de um dia antigo.

Os outros contextos usam as portas de `finance/treasury-api`. `Cash` lança e estorna dentro da transação de quem chama, que já travou a empresa (`PortContractTest#theCashJoinsTheTransactionOfTheCaller()`). `FinancialAccounts` devolve o nome e a situação das contas (`PortContractTest#theAccountsAnswerWithTheSummariesOfTheCompany()`).

Os relatórios leem pela porta `CashReadings`, que não confere permissão:

- `balances`: o saldo de cada conta no fim de um dia, com as inativas e sem as abertas depois dele (`PortContractTest#theBalancesAreOfTheEndOfTheDay()`).
- `daily`: as entradas e as saídas de cada dia, sem as transferências nem os estornos delas. O estorno de um título é um movimento no sentido contrário (`PortContractTest#theCashOfADayLeavesTransfersOut()`).
- `opened`: o saldo inicial das contas que começaram no período (`PortContractTest#theAccountsOpenedInThePeriodBringTheirOpening()`).

Ela lê na transação de quem chama, e fora de uma falha, como a `TitleReadings` (`PortContractTest#theReadingsJoinTheTransactionOfTheCaller()`).
