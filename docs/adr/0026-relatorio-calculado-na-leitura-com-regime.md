# 0026: Relatório calculado na leitura, com regime

Data: 29/12/2026. Situação: aceita.

## Contexto

O DRE, o fluxo de caixa e o painel somam o que Títulos, Tesouraria e Plano de contas já guardam. Uma tabela de totais seria mais rápida de ler, mas teria de acompanhar toda edição, todo estorno e todo título cancelado, também de meses passados, e um dia discordaria dos lançamentos. Além disso, o mesmo mês tem dois resultados certos: um pela competência e outro pelo dinheiro que se moveu. Um número sem dizer qual é engana quem o lê.

## Decisão

- **Os relatórios são um contexto só de leitura, `finance/reports`, sem tabela, sem comando e sem `-api`.** Nada fica gravado: cada consulta calcula de novo, e o que foi corrigido aparece na leitura seguinte.
- **Quem soma por mês, dia e conta é o dono da tabela, e quem monta o relatório é o domínio de `reports`.** Títulos e Tesouraria publicam as somas em `TitleReadings` e `CashReadings`, o Plano de contas, o nome e o grupo de cada conta em `ChartAccounts`, e Parceiros, só os nomes dos clientes do painel em `Parties`.
- **Toda resposta diz o regime, no campo `regime`:** `accrual`, competência, ou `cash`, caixa. O DRE sai nos dois, e sem escolha é por competência.
- **As leituras de um relatório são do mesmo instante.** A consulta abre a transação com `readOnly` e `REPEATABLE_READ`, e as portas só entram nela (`MANDATORY`).
- **O relatório mostra o cadastro de agora.** A conta renomeada, movida de grupo ou inativada leva junto o que já tinha, também nos meses passados.
- **O módulo tem uma permissão só, `reports.open`.** Ela mostra os totais dos títulos a quem não consulta as contas a pagar nem as a receber, e o rótulo dela diz isso.
- **O dado de outro módulo continua atrás da permissão dele.** No painel, os saldos das contas pedem também `treasury.data.balances`, e os nomes dos clientes, `parties.open`: sem ela, o bloco não vem. O fluxo de caixa é todo saldo, e a rota inteira exige `treasury.data.balances` ([0027](0027-o-saldo-previsto-nao-conta-com-o-vencido-a-receber.md)).

## Consequências

- Não há total gravado para discordar dos lançamentos, nem o que recalcular depois de uma correção.
- O mesmo período pode mostrar outro número amanhã, se alguém editar um título ou mudar uma conta de grupo. Fechar um mês seria outra decisão.
- O custo de cada consulta cresce com o período, e por isso ele vai até 12 meses.
- Um relatório novo que esqueça o regime não passa na verificação.

Quem mantém: `BoundariesTest.reportsNameTheirRegime`, `BoundariesTest.readsNeverWrite`, `ReportSnapshotTest.theIncomeStatementIsOfOneInstant`, `PortContractTest.theReadingsJoinTheTransactionOfTheCaller`, `ReportsTest.theCashResultIsTheSumOfTheMovements` e `ReportsTest.aMovedAccountTakesItsPastToTheCurrentGroup`.
