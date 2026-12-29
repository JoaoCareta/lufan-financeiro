# 0027: O saldo previsto não conta com o vencido a receber

Data: 29/12/2026. Situação: aceita.

## Contexto

O fluxo de caixa projeta o saldo com os títulos em aberto, cada um no dia em que vence. O vencido não tem esse dia: ele já passou. Somar os vencidos hoje faria o saldo contar com um dinheiro que talvez não chegue, e quem decide pagar por ele ficaria no vermelho. Deixar os dois lados de fora esconderia uma dívida que pode ser cobrada a qualquer momento.

## Decisão

- **O vencido a pagar sai do saldo, uma vez só, logo depois de hoje.** O campo é `overduePayable`. O dia de hoje ainda não o desconta, e os seguintes, sim. No período que só começa depois de hoje, ele já saiu do saldo inicial, `opening`.
- **O vencido a receber não entra em saldo nenhum.** Ele vem à parte, em `overdueReceivable`, e `closingIfCollected` diz o saldo final se ele for pago.
- **`closing` é o saldo prudente**, e é ele que o período seguinte usa como inicial.
- **O que vence hoje não está vencido.** Ele é o previsto do dia, e hoje é o dia corrente da empresa.
- **O período que termina antes de hoje não tem vencido.** Os dois campos são zero, e os dois saldos finais, o mesmo: o que já aconteceu não depende do que está em aberto agora.
- **O fluxo inteiro é saldo.** A rota exige `reports.open` e `treasury.data.balances`, e sem uma delas responde 403.

## Consequências

- O saldo previsto erra para menos: quando um cliente atrasado paga, o realizado fica acima do que se previa.
- O saldo final de um período é o inicial do seguinte, também depois de hoje, e a soma dos saldos das contas é o saldo realizado de hoje.
- O mesmo período muda de um dia para o outro sem ninguém gravar nada: o título que vencia ontem hoje está vencido.
- Quem quer contar com um atrasado muda o vencimento do título para o dia combinado, e ele volta ao previsto.

Quem mantém: `CashFlowTest.theOverdueCountsFromTodayOn`, `CashFlowTest.aFuturePeriodIsTheExample`, `CashFlowTest.onePeriodOpensWhereTheOtherClosed`, `CashFlowReportTest.theRealizedBalanceOfTodayIsTheSumOfTheAccounts` e `CashFlowReportTest.theFlowNeedsTheReportsAndTheBalances`.
