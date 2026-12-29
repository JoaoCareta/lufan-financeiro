# Fase 2, gestão: plano de implementação

> **Revisto em 28/12/2026** pelo código da fase 1 (plano de contas, tesouraria e títulos). Em 29/12/2026 o dono abriu o planejamento e decidiu como o vencido entra no fluxo previsto. A implementação só começa quando ele mandar; da Tarefa 1 há um começo, sem revisão, na branch local `feature/fase-2`.

> **Para quem executa:** use superpowers:subagent-driven-development, tarefa por tarefa. Os passos usam caixas (`- [ ]`) para acompanhar.

**Objetivo:** painel, DRE e fluxo de caixa que saem dos títulos e do caixa, com o regime sempre dito, e conferidos contra um exemplo feito à mão.

**Arquitetura:** um contexto só de leitura, `finance/reports`, sem tabela, sem comando e sem `-api`. Ele recebe fatos tipados das portas de leitura de Títulos, Tesouraria e Plano de contas, e de Parceiros só os nomes dos clientes do painel, e faz as contas no próprio domínio. Quem soma por dia e conta é o dono da tabela; quem monta o relatório é o domínio de `reports`.

**Tecnologias:** as da fundação, sem dependência nova. Os gráficos são SVG e CSS do próprio pacote.

**Especificação:** [plano-mestre.md](plano-mestre.md), seções 2, 3.6 (`reportsNameTheirRegime`), 3.7 e 8 (DRE: os dois regimes, competência como padrão).

## Restrições globais

- Valem todas as do [plano da fundação](plano-fundacao.md) e as do [plano da fase 1](plano-fase-1.md).
- `reports` não grava, não trava e não publica. Toda consulta é `readOnly` e `REPEATABLE_READ`: um relatório faz várias leituras, e os números delas têm de ser do mesmo instante, como no extrato da Tesouraria.
- Quem tem `reports.open` vê os totais de títulos sem precisar de `payables.open` nem de `receivables.open`; a descrição da permissão diz isso. O saldo das contas, não: ele continua atrás de `treasury.data.balances`.
- O título aparece pela conta, pelo mês de competência e pelo parceiro que tem hoje: editar um título já liquidado muda a linha dele também nos meses passados.
- Todo tipo de resposta de relatório tem o campo `regime` (`accrual` ou `cash`), e a tela o escreve por extenso ("Competência", "Caixa").
- Título cancelado não entra na competência nem no previsto. Se ele foi pago e estornado antes de cancelar, o pagamento e o estorno continuam nos números de caixa, cada um no seu mês: o dinheiro saiu e voltou.
- Estorno entra na data dele. No DRE e no painel, diminui o recebido ou o pago; no fluxo de caixa, é um movimento no sentido contrário: o estorno de um recebimento é uma saída.
- O saldo previsto é prudente: desconta o vencido a pagar e não conta com o vencido a receber, que ainda não tem data para entrar. O fluxo mostra ao lado o vencido a receber e o saldo se ele for pago.
- Transferência entre contas próprias não é receita nem despesa, e não entra no fluxo da empresa.
- Período de relatório: até 12 meses.

## Os números, por definição

| Número | Regime | Conta |
|---|---|---|
| DRE, linha de conta | competência | soma do valor dos títulos não cancelados, pelo mês de competência |
| DRE, linha de conta | caixa | soma do principal liquidado menos o estornado, pela data de cada um |
| DRE, juros e multas (recebidos e pagos) e descontos (concedidos e obtidos) | os dois | pela data da liquidação ou do estorno |
| Resultado | os dois | receitas + juros e multas recebidos + descontos obtidos − despesas − juros e multas pagos − descontos concedidos |
| Fluxo realizado | caixa | saldo anterior + entradas − saídas, dia a dia, dos movimentos que não são transferência |
| Fluxo previsto | caixa | saldo de hoje − vencido a pagar, numa linha própria logo depois de hoje, + saldos a receber − saldos a pagar que vencem de hoje em diante, pelo vencimento |
| Fluxo, saldo inicial do período | caixa | período que começa até hoje: o saldo das contas na véspera; período todo no futuro: o saldo de hoje − o vencido a pagar + o previsto até a véspera |
| Fluxo, saldo se os atrasados pagarem | caixa | saldo final + vencido a receber. O período que termina antes de hoje não tem vencido, e os dois saldos são o mesmo |
| Painel: recebido e pago | caixa | o que passou pelo caixa: principal + juros + multa − desconto, menos os estornos, dos títulos a receber e dos a pagar |
| Painel: resultado | caixa | recebido − pago, igual ao resultado do DRE de caixa do período |
| Painel: a receber e a pagar no período | caixa | saldos em aberto com vencimento no período |
| Painel: vencido a receber e a pagar | caixa | saldos em aberto com vencimento antes de hoje, sem filtro de período |
| Painel: saldo por conta | caixa | o da Tesouraria, hoje |

**Provas de coerência, em teste:** o resultado do DRE de caixa de um período é igual à soma dos movimentos de liquidação e estorno do mesmo período; o saldo final do fluxo realizado até hoje é igual à soma dos saldos das contas; a soma das linhas de um grupo é o total do grupo.

## Pontos de atenção

1. Liquidação parcial em dois meses aparece em cada mês pelo que foi liquidado nele (Tarefa 2).
2. Estorno em mês diferente da liquidação: o mês da liquidação não muda, o do estorno traz o valor negativo (Tarefa 2).
3. Conta do plano inativada ou movida de grupo: o relatório usa o nome e o grupo atuais e não perde a linha (Tarefa 2).
4. Conta financeira aberta no meio do período: o saldo inicial entra como linha "Saldo inicial de contas novas", e não como receita (Tarefa 3).
5. Empresa sem lançamento nenhum: zeros e um texto de lista vazia, sem gráfico quebrado nem divisão por zero (Tarefas 4 e 5).
6. Vencido a receber: nunca entra no saldo de um dia nem no saldo final, em nenhum período, e aparece sempre que o período chega a hoje ou passa dele (Tarefa 3).

---

### Tarefa 1: portas de leitura de Títulos e Tesouraria

**Arquivos:** alterar `finance/titles-api`, `finance/titles`, `finance/treasury-api`, `finance/treasury`, `PortContractTest`; migração de índice só se o `EXPLAIN` pedir.

**Interfaces que produz:**

```kotlin
// titles-api
data class AccruedAmount(val month: YearMonth, val kind: TitleKind, val account: ChartAccountId, val amount: Money)
/** Liquidações menos estornos de um mês, cada um pela própria data; os valores podem ser negativos. */
data class SettledAmount(
    val month: YearMonth, val kind: TitleKind, val account: ChartAccountId,
    val principal: Money, val interest: Money, val fine: Money, val discount: Money,
)
/** O que o cliente pagou no mês, já com juros, multa, desconto e estornos. */
data class ReceivedAmount(val party: PartyId, val amount: Money)
data class OutstandingAmount(val dueDate: LocalDate, val kind: TitleKind, val balance: Money)
interface TitleReadings {
    fun accrued(company: CompanyId, from: YearMonth, until: YearMonth): List<AccruedAmount>
    fun settled(company: CompanyId, from: YearMonth, until: YearMonth): List<SettledAmount>
    /** Os [limit] maiores clientes do mês; o empate segue o id, para a lista não mudar de uma leitura para a outra. */
    fun received(company: CompanyId, month: YearMonth, limit: Int): List<ReceivedAmount>
    /** Saldos em aberto com vencimento até [until], inclusive os vencidos. */
    fun outstanding(company: CompanyId, until: LocalDate): List<OutstandingAmount>
}

// treasury-api
data class AccountBalance(val account: FinancialAccountSummary, val balance: Money)
data class DailyCash(val date: LocalDate, val inflow: Money, val outflow: Money)
data class OpenedAccount(val date: LocalDate, val amount: Money)
interface CashReadings {
    /** O saldo no fim do dia [on], inclusive das inativas; a conta aberta depois dele fica fora. */
    fun balances(company: CompanyId, on: LocalDate): List<AccountBalance>
    /** Entradas e saídas por dia, sem transferências entre contas próprias; o estorno entra com o sentido contrário. */
    fun daily(company: CompanyId, from: LocalDate, until: LocalDate): List<DailyCash>
    /** Contas cujo saldo inicial tem data no período. */
    fun opened(company: CompanyId, from: LocalDate, until: LocalDate): List<OpenedAccount>
}
```

- [x] **Passo 0:** o exemplo conferido, [fase-2-exemplo.md](qa/fase-2-exemplo.md), escrito antes do código e por quem não implementa o servidor. A seção 2 dele diz como cada definição se lê, e o dono a aceitou em 29/12/2026.
- [ ] **Passo 0b:** partir do que já existe em `feature/fase-2` (as duas portas, as migrações V6 e V7, `ExampleQuarter` e os contratos): trazer a `master`, porque a branch saiu do meio da fase 1, e revisar o código contra esta tarefa antes de aproveitá-lo.
- [ ] **Passo 1:** contratos em `PortContractTest` que falham: empresa sem dado devolve lista vazia; outra empresa não aparece; cancelado fora de `accrued` e `outstanding`; estorno negativo em `settled`; transferência e o estorno dela fora de `daily`; conta aberta depois do dia fora de `balances`.
- [ ] **Passo 2:** implementar, com as somas por dia e conta no SQL do dono e nenhum `select` sem chave em tabela que cresce. Hoje `title` não tem chave por competência, nem `cash_movement` por dia sem a conta: as duas entram em migração nova, do dono de cada tabela.
- [ ] **Passo 3:** `Fast` e `Integration` verdes. Commit: `Títulos e Tesouraria publicam o que os relatórios somam`.

---

### Tarefa 2: DRE

**Arquivos:** criar `finance/reports/` (plugin `finance.spring`, sem `-api`: ninguém o chama), `docs/comportamento/gestao.md`, ADR 0026, "relatório calculado na leitura, com regime"; alterar `settings.gradle.kts`, `finance/app/build.gradle.kts`, `CompanyModule`, `Permission`, `PermissionCatalog`, `docs/openapi.json`.

**Interfaces que produz:**

```kotlin
enum class Regime(override val key: String) : Keyed { ACCRUAL("accrual"), CASH("cash") }
data class IncomeStatement(
    val regime: Regime, val months: List<YearMonth>,
    val revenues: StatementSection, val expenses: StatementSection, val result: List<Money>, val total: Money,
)
data class StatementSection(val groups: List<StatementGroup>, val financial: List<StatementLine>, val totals: List<Money>, val total: Money)
data class StatementGroup(val name: String, val accounts: List<StatementLine>, val totals: List<Money>, val total: Money)
data class StatementLine(val name: String, val amounts: List<Money>, val total: Money)
```

`GET /api/companies/{company}/reports/income-statement?regime&from&until` (meses `AAAA-MM`; padrão: competência, ano corrente). Permissão `reports.open`, módulo `reports`, "Gestão". O grupo sai de `ChartAccountSummary` (`nature` e `groupName`, únicos juntos na empresa); grupos por nome, contas por código e nome. Conta sem valor nenhum no período não tem linha; a que soma zero tem. Juros, multas e descontos são linhas próprias ("Juros e multas recebidos", "Descontos obtidos", "Juros e multas pagos", "Descontos concedidos").

- [ ] **Passo 1:** a regra nova do harness, `reportsNameTheirRegime`: todo `data class` de resposta em `finance.reports` devolvido por rota tem `regime: Regime`. Caso errado em `HarnessSelfTest` primeiro.
- [ ] **Passo 2:** testes unitários que falham, com o exemplo de `docs/qa/fase-2-exemplo.md` (Tarefa 5) e os pontos de atenção 1 a 3; período maior que 12 meses recusa com `O período máximo é de 12 meses`; fim antes do início recusa com a mensagem do kernel.
- [ ] **Passo 3:** implementar; mutação ≥ 90%.
- [ ] **Passo 4:** integração: fluxo, isolamento, 403 sem a permissão, e a prova "resultado do DRE de caixa = soma dos movimentos de liquidação e estorno".
- [ ] **Passo 5:** `Fast`, `Integration` e `Portraits -Update` verdes. Commit: `O DRE sai por competência ou por caixa, e diz qual`.

---

### Tarefa 3: fluxo de caixa

**Arquivos:** alterar `finance/reports`, contrato, mapa; criar o ADR 0027, "o saldo previsto não conta com o vencido a receber".

**Interfaces que produz:**

```kotlin
/** [closing] é o saldo prudente; [closingIfCollected] soma a ele o [overdueReceivable]. */
data class CashFlow(
    val regime: Regime, val today: LocalDate, val opening: Money, val overduePayable: Money,
    val days: List<CashFlowDay>, val closing: Money, val overdueReceivable: Money, val closingIfCollected: Money,
)
/** [forecast]: os valores vêm dos títulos em aberto. Hoje pode ter duas linhas, a do realizado e a do previsto, nesta ordem. */
data class CashFlowDay(val date: LocalDate, val forecast: Boolean, val opened: Money, val inflow: Money, val outflow: Money, val balance: Money)
```

`GET /reports/cash-flow?from&until`. Só vêm dias com valor, e hoje, quando o período o contém e há vencido a pagar; o saldo é corrente. Os dois vencidos têm valor quando o período termina hoje ou depois, e são zero no período só passado. Se o período contém hoje, `overduePayable` sai do saldo logo depois de hoje, e os dias seguintes já o descontam; se é todo futuro, já saiu do `opening`, e a tela diz isso no saldo inicial. `overdueReceivable` não entra em `opening`, em `days` nem em `closing`. A tela dá destaque a "Saldo previsto" e, havendo vencido a receber, mostra abaixo "Vencido a receber" e "Saldo se os atrasados pagarem". O relatório inteiro é saldo: exige `reports.open` e `treasury.data.balances`, e sem a segunda responde 403; a tela diz `Sem permissão para ver saldos e extratos.`

- [ ] **Passo 1:** testes unitários que falham: período só passado, só futuro e atravessando hoje; vencido a pagar descontado uma vez só, também no período todo futuro; vencido a receber fora de todo saldo, menos de `closingIfCollected`; conta aberta no meio; a prova do saldo final; o saldo final de um período é o inicial do seguinte, também depois de hoje.
- [ ] **Passo 2:** implementar; mutação ≥ 90%; integração com isolamento e com o 403 de quem não vê saldos.
- [ ] **Passo 3:** portões verdes. Commit: `O fluxo de caixa soma o realizado e projeta os títulos em aberto`.

---

### Tarefa 4: painel

**Arquivos:** alterar `finance/reports`, que passa a depender de `finance:parties-api` pelos nomes dos clientes, contrato, mapa.

**Interfaces que produz:** `GET /reports/dashboard?month` → `Dashboard(regime, month, received, paid, result, receivable, payable, overdueReceivable, overduePayable, balances, revenueByGroup, expenseByGroup, customers, evolution)`: as seis maiores categorias mais "Demais", os oito maiores clientes por recebido e os doze meses que terminam no mês pedido, cada um com recebido, pago e resultado. As categorias são os grupos do DRE de caixa, só com o principal; o grupo ou o cliente negativo no mês, por estorno, aparece negativo, no fim. O que vence no mês e já passou está em "a pagar no período" e em "vencido": a tela diz que os dois não se somam. `balances` só com `treasury.data.balances`; nomes de clientes só com `parties.open`.

- [ ] **Passo 1:** testes unitários que falham: cada número da tabela; empate ordenado por nome; empresa vazia; campos sem permissão ausentes.
- [ ] **Passo 2:** implementar; mutação ≥ 90%; integração com isolamento e com a conta sem saldos.
- [ ] **Passo 3:** portões verdes. Commit: `O painel mostra o mês, o vencido e o saldo das contas`.

---

### Tarefa 5: telas de gestão e exemplo conferido

**Arquivos:** criar `frontend/packages/reports/`, testes, `frontend/e2e/reports.spec.ts`, `docs/qa/fase-2-exemplo.md`; `Route` ganha `dashboard`, `incomeStatement` e `cashFlow`; o painel vira a primeira tela de quem tem `reports.open`.

- [x] **Passo 1** (feito antes da Tarefa 1): `fase-2-exemplo.md`: um trimestre pequeno, escrito à mão, com lançamentos, parcelas, liquidação parcial, juros, desconto, estorno em outro mês, transferência, cancelamento, e todos os números esperados em cada relatório, com a conta mostrada. O mesmo exemplo é o dado dos testes das Tarefas 2 a 4 e da jornada.
- [ ] **Passo 2:** testes de componente que falham: regime por extenso e alternável no DRE; valores negativos com sinal; tabela com cabeçalho de linha e coluna e rolagem própria em 375 px; gráfico com os mesmos números em tabela acessível; os dois saldos do fluxo, com o prudente em destaque, e um só quando não há vencido a receber; estado vazio.
- [ ] **Passo 2b:** pendência da fase 1: um teste compara os textos de recusa do servidor com os que os testes de tela repetem. O filtro de títulos reconhece a recusa da busca pelo texto, e hoje nada reprova se o servidor mudar a frase.
- [ ] **Passo 3:** implementar painel, DRE (mês ou ano, abrir e fechar grupo) e fluxo de caixa.
- [ ] **Passo 4:** jornada: montar o exemplo pela API e conferir na tela o que não depende de hoje (os dois DRE e o fluxo passado), porque o relógio do servidor não se ajusta. O que depende de hoje é conferido na integração, com o relógio do teste. Retratos.
- [ ] **Passo 5:** operação: painel e DRE de 12 meses sob carga de lançamentos.
- [ ] **Passo 6:** portões do front, `E2E` e `Operations` verdes. Commit: `As telas de gestão dizem o regime e batem com o exemplo`.

---

### Tarefa 6: provas negativas e fechamento

- [ ] **Passo 1:** em cópia descartável, registrar em `docs/qa/fase-2-sabotagens.md` quem reprova: cancelado no DRE; transferência no fluxo; estorno na data da liquidação; relatório sem `regime`; consulta que grava; vencido a pagar descontado duas vezes; vencido a receber somado no saldo previsto; retirar `company_id` de uma leitura; relatório sem `REPEATABLE_READ`; fluxo de caixa sem exigir `treasury.data.balances`.
- [ ] **Passo 2:** `./scripts/verify.ps1` completo. PR `Painel, DRE e fluxo de caixa`, tudo verde, merge.

## Fim da fase

- [ ] Os números batem com o exemplo. O dono aceitou as regras de leitura em 29/12/2026; a conferência linha por linha, em `docs/qa/fase-2-exemplo.md`, ainda é dele.
- [ ] Os portões da seção 4 do plano mestre estão verdes na `master`.
