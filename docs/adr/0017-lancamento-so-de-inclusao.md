# 0017: Lançamento só aceita inclusão, e o vencido é calculado

Data: 15/12/2026. Situação: aceita.

## Contexto

Num sistema financeiro, a pergunta que sempre volta é "quem mudou isto, e o que era antes?". Se a linha pode ser alterada ou apagada, não há resposta. E uma situação que depende do dia, como "vencido", fica errada sozinha quando é gravada: basta virar a meia-noite.

## Decisão

- **Lançamento é tabela em que só se inclui.** A correção é outra linha, o estorno. Quem garante é o banco: cada uma tem dois gatilhos, `<tabela>_append_only_update` e `<tabela>_append_only_delete`, que recusam a mudança venha ela de onde vier.
- Hoje são seis: `access_audit`, o histórico de acessos; `removed_record`, o registro do que foi excluído; `treasury_transfer` e `cash_movement`, as transferências e os movimentos de conta; `title_settlement` e `title_settlement_reversal`, as liquidações e os estornos delas. No histórico, só o contador de negativas repetidas cresce. Toda tabela que cresce com o uso nasce com a mesma regra. A que tem linha que muda, como o cadastro de parceiros, é marcada como editável.
- **Vencido é conta, não coluna.** A leitura compara o vencimento com o dia de hoje no fuso da empresa. Nenhuma coluna, valor ou chave guarda a situação.
- **Consulta não grava.** Abrir uma tela nunca muda um dado.

## Consequências

- O histórico conta o que aconteceu, inclusive os erros e as correções deles.
- O saldo é uma soma, e a soma precisa de índice e de limite de período quando a tabela crescer.
- Corrigir dado errado por fora, direto no banco, exige uma migração que o diga.

Quem mantém: `LedgerTest.ledgersAreAppendOnly`, `AuditTrailTest.historyAndRemovedRecordsOnlyAcceptNewRows`, `VocabularyTest.overdueIsDerived` e `BoundariesTest.readsNeverWrite`.
