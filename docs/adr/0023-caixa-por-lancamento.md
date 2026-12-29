# 0023: O caixa é a soma dos lançamentos

Data: 28/12/2026. Situação: aceita.

## Contexto

O saldo de uma conta muda a cada recebimento, pagamento, transferência e estorno. Guardado numa coluna, ele pode discordar dos lançamentos, e ninguém sabe qual dos dois está certo. Alterado ou apagado, um lançamento muda um mês que já foi conferido. E outros contextos também movimentam o caixa: a liquidação de um título não pode existir sem o dinheiro dela, nem o dinheiro sem ela.

## Decisão

- **A conta (`FinancialAccount`) não tem coluna de saldo.** O saldo de um dia é o inicial (`Opening`) mais a soma dos lançamentos (`cash_movement`) até ele. Antes da data do saldo inicial não há saldo, nem lançamento.
- **O lançamento só se soma.** `cash_movement` e `treasury_transfer` seguem o [ADR 0017](0017-lancamento-so-de-inclusao.md): o banco recusa alterar e apagar. O estorno é outro lançamento, no sentido contrário, com a data do dia em que foi feito, e o mês passado fica como estava.
- **O valor tem sinal no banco e sentido no domínio.** No banco, a entrada é positiva e a saída é negativa, para o saldo ser um `sum`. No código e na API, o valor é sempre positivo, e quem diz o lado é o `Flow`. O `Movement` é o único que converte um no outro.
- **A porta `Cash` é `MANDATORY`.** Outro contexto movimenta o caixa dentro da própria transação, com a empresa já travada. Sem transação, a chamada falha. A recusa do caixa desfaz o comando inteiro, e quem chama nunca a captura.
- **A porta não recebe quem fez.** Quem fez está no histórico, gravado pelo comando que chamou. Ela também não publica fato: quem chama publica o dele, depois da última gravação.
- A transferência é um registro e dois lançamentos, que não são receita nem despesa. O estorno dela é outra transferência, com as contas trocadas.

## Consequências

- Nenhum saldo precisa ser recalculado nem conciliado com os lançamentos.
- Cada saldo custa uma soma, que lê só o índice `ix_cash_movement_statement`. A lista das contas soma o caixa inteiro da empresa. Se o tempo dela passar do teto, entra um fechamento mensal, em decisão própria.
- O estorno pode devolver saldo a uma conta já inativa. Por isso o total da empresa soma também as inativas.
- Mudar o saldo inicial muda todo saldo da conta: a mudança entra no histórico, e a data dele nunca passa da do primeiro lançamento.

Quem mantém: `LedgerTest.ledgersAreAppendOnly`, `TreasuryTest.theLedgerRefusesUpdateAndDelete`, `TreasuryTest.anOldReversalLeavesTheClosedMonthAlone`, `StatementTest.aStoredMovementReadsItsFlowFromTheSign` e `PortContractTest.theCashJoinsTheTransactionOfTheCaller`.
