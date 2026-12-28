# Sabotagens da fase 1

Como na [fundação](fundacao-sabotagens.md): cada erro abaixo foi posto de propósito, um por vez, numa cópia descartável do projeto, e só os testes que deviam pegá-lo foram rodados. Nada do que está aqui foi para o repositório.

Feito em 28/12/2026, sobre o commit `5b316d4`. Sem sabotagem nenhuma, os mesmos testes passam.

## O que foi sabotado

| O que foi mudado | Quem reprovou | O que a mensagem diz |
|---|---|---|
| Liquidar e estornar perderam a trava da empresa | `SettlementRacesTest`, os quatro testes | `o segundo pedido não esperou o primeiro: o comando trava a empresa com companies.lock antes de ler`, em três. No das duas liquidações, o banco acusa o impasse: `Deadlock found when trying to get lock` |
| A porta `Cash` passou a abrir a própria transação (`REQUIRES_NEW`) | `PortContractTest`, dois testes, e `SettlementsTest`, `aFailureAfterTheCashUndoesEverything` e `aRefusalOfTheTreasuryLeavesNothingBehind` | `Expected IllegalTransactionStateException to be thrown`. Depois da falha, o movimento continua no caixa |
| A recusa da Tesouraria foi capturada, e o comando seguiu | `SettlementsTest`, `aRefusalOfTheTreasuryLeavesNothingBehind` | A chave estrangeira do banco: `a foreign key constraint fails … fk_title_settlement_id`. Sem movimento no caixa, não há liquidação |
| A recusa foi capturada junto com a gravação da liquidação, e só o saldo baixou | `SettlementsTest`, `aRefusalOfTheTreasuryLeavesNothingBehind` e `aFailureAfterTheCashUndoesEverything` | `Response status expected:<400> but was:<200>` |
| Uma falha ao baixar o saldo foi engolida | `SettlementsTest`, `aFailureAfterTheCashUndoesEverything` | `update on title ==> Expected ServletException to be thrown, but nothing was thrown` |
| A transação de liquidar deixou de desfazer quando dá erro (`noRollbackFor`) | `SettlementsTest`, `aFailureAfterTheCashUndoesEverything` | O passo que falhou, `insert on title_settlement`, e o que ficou gravado |
| `title_settlement` perdeu um dos gatilhos | `LedgerTest`, `ledgersAreAppendOnly` | ``title_settlement cresce e não tem `title_settlement_append_only_delete` com `signal` ``, e um modelo para copiar |
| O que vence hoje passou a contar como vencido (`<=` em `isOverdue`) | `TitleTest`, `dueTodayIsNotOverdueAndYesterdayIs`, e por isso o Pitest nem começa | `expected: <false> but was: <true>`; no Pitest, `1 tests did not pass without mutation` |
| O título baixou também os juros | `SettlementTest`, `theWholeCycle` | `expected: <(settled, 0.00)> but was: <(open, -2.00)>` |
| O comando mandou o banco baixar também os juros | `SettlementsTest`, `theBooksAgree` | `Status expected:<200> but was:<400>`: a liquidação seguinte já não cabe no saldo |
| A baixa do saldo perdeu o `balance>=?` | `BoundariesTest`, `debitsHaveACeiling` | `JdbcTitles.kt: "update title set balance=balance-? where company_id=? and id=?"` |
| O mesmo, com o SQL partido por `+` | `BoundariesTest`, `debitsHaveACeiling` | A mesma |
| Títulos leu `cash_movement`, que é da Tesouraria | `TableOwnershipTest`, `onlyTheOwnerQueriesItsTables` | `JdbcSettlements.kt cita cash_movement, que é de treasury: peça o dado pela api de treasury` |
| Uma migração criou a coluna `overdue` em `title` | `VocabularyTest`, `overdueIsDerived` | `V6__titles_add_overdue.sql: overdue` |
| A lista de contas leu o saldo de uma por vez | `BoundariesTest`, `noQueryInALoop`, e `QueryChecks`, `noQueryPerRow` | `TreasuryQuery.accounts lê CashRepository.sum num laço`; `GET /api/companies/{company}/treasury/accounts repete select coalesce(sum(amount),0) from cash_movement …` |
| O cursor da lista de títulos comparou a linha inteira, `(due_date,id)>(?,?)` | `QueryChecks`, `readsUseAKey` (**escapava**, veja abaixo) | `t: (t.due_date,t.id)>( select t.id,…`, e o que fazer: comparar coluna a coluna |
| Um lançamento e uma edição recusados entraram no histórico | `TitlesTest`, `aRefusedIssueOrEditLeavesNoHistory` | A linha a mais, `titles.edit Recusado` |
| Uma edição reenviada entrou no histórico de novo | `TitlesTest`, `issuingAndEditingEnterTheHistoryOnce` | A linha repetida, `titles.edit Revisão 2` |
| A liquidação saiu com um campo que o contrato não tem | `ResponseContractTest`, `theSettlementsMatchTheirSchemas` | A rota, o status e o corpo da resposta |

## O que escapava e foi consertado

| Erro que passava | Por que passava | Como ficou |
|---|---|---|
| Cursor que compara a linha inteira | O `readsUseAKey` só acusava a leitura sem nenhum índice possível. Aqui a chave da empresa continua servindo, mas o banco não usa o resto do índice | O `readsUseAKey` reprova a comparação de linha numa tabela que cresce e mostra o trecho. O caso está no `HarnessSelfTest` |

O custo foi medido no MariaDB 11.8.10, com 50 mil linhas de uma empresa só e uma página de 101 perto do fim: 45.599 entradas do índice lidas com a linha inteira, e 100 coluna a coluna.

## O que saber

- **Falha depois do caixa.** Até aqui, toda recusa testada vinha antes da primeira gravação. O teste `aFailureAfterTheCashUndoesEverything` faz o banco recusar cada gravação que vem depois da do caixa, uma por vez, e também o último passo antes de confirmar, nas quatro rotas.
- **Recusa da Tesouraria com `REQUIRES_NEW`.** O `aRefusalOfTheTreasuryLeavesNothingBehind` reprova porque a transação nova não enxerga a conta que o teste ainda não confirmou. Quem mostra o dinheiro que sobra é o teste da falha depois do caixa.
- **Saldo de uma conta por vez.** O `noQueryPerRow` precisa de três contas no mesmo pedido. O `TreasuryTest` abre no máximo duas e não o acusa; o `ResponseContractTest`, que lê a demonstração, acusa.
- **Cursor de linha.** O `readsUseAKey` confere as consultas que os testes fazem. Uma lista nova só é conferida se algum teste pedir a segunda página dela.
- **Cadastros.** O `pageByName`, da ordem alfabética, continua a comparar a linha inteira, e a regra o deixa passar.
