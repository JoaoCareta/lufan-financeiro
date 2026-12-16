# Fase 1, núcleo: plano de implementação

> **Rascunho, não começou.** A construção parou na fundação em 16/12/2026. Reveja este plano pelo código que existir quando o dono pedir esta fase.

> **Para quem executa:** use superpowers:subagent-driven-development, tarefa por tarefa. Os passos usam caixas (`- [ ]`) para acompanhar.

**Objetivo:** lançar, parcelar, liquidar em parte, estornar e conferir o saldo: plano de contas, tesouraria e títulos, sob os mesmos portões da fundação.

**Arquitetura:** três contextos novos, cada um com o módulo `-api` e o módulo de implementação, no molde de Parceiros. Títulos depende de `parties-api`, `chart-api` e `treasury-api`; liquidar grava o título e o caixa na mesma transação, por chamada direta à porta da Tesouraria. Nenhum contexto lê tabela de outro.

**Tecnologias:** as da fundação, sem dependência nova.

**Especificação:** [plano-mestre.md](plano-mestre.md), seções 2 (regras do domínio financeiro), 3.6, 3.7 e 8 (regras da fase 1, coluna "Proposta").

## Restrições globais

- Valem todas as do [plano da fundação](plano-fundacao.md): código em inglês, telas e mensagens em português; nenhuma supressão de lint; arquivo Kotlin até 250 linhas e do front até 200; 90% de cobertura de linhas e desvios por módulo; 90% de mutação do domínio; teste primeiro; commit em uma frase no presente.
- Cada contexto segue a [receita](como-criar-feature.md), inclusive a seção "Contexto novo", e copia a forma de `finance/parties`: valores com construtor privado e fábrica, agregado sem setter, comandos e consulta em classes separadas, `View` própria da tela, porta e fato pequenos no `-api`. Dono da tabela, módulo do banco, cobertura e regras de arquitetura são descobertos: não há lista a editar.
- Todo contexto repete o teste do mesmo id em duas empresas (`theSameIdInAnotherCompanyIsAnother…`) e o de cada comando em corrida. Nada de teste parametrizado: o inventário perde o nome do método.
- Quem escreve leva `@RequiresAction`; quem lê leva `@ScopedProjection` quando esconde campo. Nome, documento e valor não entram no detalhe da auditoria quando podem ser de uma pessoa.
- Dinheiro chega na rota como texto e vira `Money` por `moneyText` do kernel, com a recusa do campo. Nenhum `Double` e nenhum número JSON.
- Cada contexto é **um PR**, e só entra com todos os jobs verdes. Ordem: plano de contas, tesouraria, títulos.
- Todo comando trava a empresa (`CompanyLock.lock`) antes da primeira leitura que decide, é idempotente pelo `requestId` quando cria, e publica o fato do contexto depois de gravar.
- Dinheiro é `Money`. Saldo, rateio e situação são calculados no domínio.
- Lançamento (`cash_movement`, `treasury_transfer`, `installment_plan`, `title_settlement`, `title_settlement_reversal`) só aceita inclusão, com os gatilhos `<tabela>_append_only_update` e `_append_only_delete` na mesma migração que cria a tabela, e sem chave estrangeira em cascata. A regra `ledgersAreAppendOnly` cobra isso de toda tabela que cresce; a que muda de verdade (`title`) é marcada em `EDITABLE`.
- Não há exclusão em nenhum cadastro: inativa.
- "Vencido" nunca é gravado nem é valor de enum; o filtro é o booleano `overdue`, calculado com o dia da empresa.

## Pontos de atenção

1. Liquidar com a conta financeira inativa, de outra empresa, ou com data anterior ao saldo inicial recusa e não deixa o título liquidado (Tarefa 6).
2. Duas liquidações simultâneas do mesmo título não passam do saldo (Tarefa 6).
3. Estornar uma liquidação de meses atrás não muda o extrato já fechado: o estorno tem a própria data (Tarefas 3 e 6).
4. Título com vencimento hoje não aparece como vencido; o de ontem aparece, no fuso da empresa (Tarefa 5).
5. Conta do plano ou parceiro inativado depois do lançamento continua legível no título antigo e recusado em título novo (Tarefa 5).

---

### Tarefa 1: plano de contas, do domínio à rota

**Arquivos:** criar `finance/chart-api/`, `finance/chart/`, `finance/app/src/main/resources/db/finance/V<n>__chart_create_groups_and_accounts.sql`, `docs/comportamento/plano-de-contas.md`, ADR do plano de contas em dois níveis; alterar `settings.gradle.kts`, `finance/app/build.gradle.kts`, `Permission`, `PermissionCatalog`, `CompanyModule`, `docs/openapi.json`, `scripts/acceptance.py`, `seed/demo`.

**Interfaces que produz:**

```kotlin
// chart-api
@JvmInline value class ChartAccountId(val value: UUID)
enum class Nature(override val key: String) : Keyed { REVENUE("revenue"), EXPENSE("expense") }
/** [usable]: a conta e o grupo dela estão ativos. */
data class ChartAccountSummary(
    val id: ChartAccountId, val code: String?, val name: String,
    val groupId: UUID, val groupName: String, val nature: Nature, val usable: Boolean,
)
interface ChartAccounts { fun summaries(company: CompanyId, ids: Set<ChartAccountId>): Map<ChartAccountId, ChartAccountSummary> }
data class ChartChanged(override val company: CompanyId) : CompanyEvent
```

Dois agregados pequenos, ligados por id: `ChartGroup(id, name, nature, active, revision)` e `ChartAccount(id, group, code, name, active, revision)`. O título sempre se classifica numa **conta**; o grupo organiza a DRE e dá a natureza.

| Regra | Recusa |
|---|---|
| Nome de 1 a 160 caracteres | `Informe um nome de até 160 caracteres` |
| Nome de grupo único por natureza, sem caixa nem acento (`Text.key`) | `Já existe um grupo com este nome` |
| Nome de conta único no grupo, idem | `Já existe uma conta com este nome neste grupo` |
| Código opcional, até 20 caracteres, só `[0-9A-Za-z.-]`, único na empresa | `Informe um código de até 20 letras, números, pontos ou hífens` / `Já existe uma conta com este código` |
| Natureza do grupo nunca muda (não é campo do `PUT`) | — |
| Conta nova ou movida só para grupo ativo | `Escolha um grupo ativo` |
| Conta só muda para grupo da mesma natureza | `A conta só muda para um grupo da mesma natureza` |
| Revisão desatualizada | `Este cadastro mudou; recarregue antes de salvar` |

Rotas sob `/api/companies/{company}/chart`: `GET` (a árvore inteira, com inativos, ordenada por natureza, código e nome), `POST /groups`, `PUT /groups/{id}`, `POST /accounts`, `PUT /accounts/{id}`. Permissões `chart.open` e `chart.write`; módulo `chart`, "Plano de contas".

Tabelas `chart_group` e `chart_account`, marcadas como cadastro pequeno (a árvore é lida inteira), com `name_key` única e `fk_chart_account_group (company_id, group_id)`.

- [ ] **Passo 1:** testes unitários, um por linha da tabela, e `ChartAccountSummary.usable` falso com o grupo inativo. Rodar `./gradlew :finance:chart:test -PtestSuite=unit` e ver falhar.
- [ ] **Passo 2:** implementar o domínio; `./gradlew :finance:chart:pitest -PmutationThreshold=90` verde.
- [ ] **Passo 3:** testes de integração que falham: fluxo completo; isolamento entre empresas e grupos; porta em `PortContractTest` (id desconhecido e id de outra empresa não vêm no mapa); `@Races` das 4 rotas de comando (mesmo `requestId` cria um; dois nomes iguais, um entra e o outro recebe 409; duas gravações com a mesma revisão, uma entra).
- [ ] **Passo 4:** migração, repositório, serviço, controller, contrato, cenário de aceite, glossário, mapa de comportamento.
- [ ] **Passo 5:** demonstração: plano de contas curto em cada empresa (Receitas: Vendas, Serviços; Despesas: Pessoal, Aluguel e contas, Fornecedores, Impostos).
- [ ] **Passo 6:** `Fast`, `Integration` e `Portraits -Update` verdes, com a diferença lida. Commit: `O plano de contas classifica receitas e despesas em grupos e contas`.

---

### Tarefa 2: plano de contas, tela

**Arquivos:** criar `frontend/packages/chart/`, `frontend/tests/chart.test.tsx`, `frontend/e2e/chart.spec.ts`; alterar o menu e as rotas do shell.

**Interfaces que produz:** `ChartGroupView`, `ChartAccountView`, `useChart(company)`, `ChartAccountSelect({ nature, value, onChange })`, exportados pelo `index.ts`; `Route` ganha `{ page: "chart" }`.

- [ ] **Passo 1:** testes de componente que falham: a árvore separa Receitas e Despesas; quem só tem `chart.open` não vê botão de gravar; a conta de grupo inativo não aparece em `ChartAccountSelect`; dois cliques em "Salvar" mandam um pedido só; a recusa do servidor aparece no formulário.
- [ ] **Passo 2:** implementar: lista por natureza e grupo, incluir e alterar grupo e conta, inativar e reativar, mostrar inativos.
- [ ] **Passo 3:** jornada `chart.spec.ts` (criar grupo e conta, renomear, inativar) e retrato da tela em 1280 e 375 px.
- [ ] **Passo 4:** `npm run lint`, `typecheck`, `test`, `mutation` e `E2E` verdes. Commit: `A tela organiza o plano de contas por natureza e grupo`.
- [ ] **Passo 5:** abrir o PR `Plano de contas`, esperar tudo verde e fazer o merge.

---

### Tarefa 3: tesouraria, do domínio à rota

**Arquivos:** criar `finance/treasury-api/`, `finance/treasury/`, `V<n>__treasury_create_accounts_and_movements.sql`, `docs/comportamento/tesouraria.md`, ADR do caixa por lançamento; alterar o que a Tarefa 1 altera.

**Interfaces que produz:**

```kotlin
// treasury-api
@JvmInline value class FinancialAccountId(val value: UUID)
@JvmInline value class MovementId(val value: UUID)
enum class Flow(override val key: String) : Keyed { INFLOW("inflow"), OUTFLOW("outflow") }
data class FinancialAccountSummary(val id: FinancialAccountId, val name: String, val active: Boolean)
interface FinancialAccounts { fun summaries(company: CompanyId, ids: Set<FinancialAccountId>): Map<FinancialAccountId, FinancialAccountSummary> }

data class CashEntry(
    val movement: MovementId, val account: FinancialAccountId, val date: LocalDate,
    val flow: Flow, val amount: Money, val description: String,
)
/** Entrada ou saída que outro contexto origina. Grava na transação de quem chama, que já tem a trava da empresa. */
interface Cash {
    fun record(company: CompanyId, entry: CashEntry, actor: Actor)
    fun reverse(company: CompanyId, movement: MovementId, reversal: MovementId, date: LocalDate, actor: Actor)
}
data class TreasuryChanged(override val company: CompanyId) : CompanyEvent
```

Agregado `FinancialAccount(id, name, kind, bank, branch, number, opening: Opening(date, amount), active, revision)`, com `kind` `bank` ou `cash`. `Movement` é o lançamento: valor sempre positivo e sentido; no banco, uma coluna com sinal. `Transfer` é um par de movimentos com a mesma identidade.

| Regra | Recusa |
|---|---|
| Nome de 1 a 160, único na empresa | `Informe um nome de até 160 caracteres` / `Já existe uma conta com este nome` |
| Banco obrigatório em conta `bank`, até 80; agência e número até 20 | `Informe o banco` / `Informe agência e conta com até 20 caracteres` |
| Saldo inicial pode ser negativo, com duas casas e teto `Caps.DOCUMENT`; a data vai de 2000 a hoje | `Informe o saldo inicial com até duas casas decimais` |
| Mudar o saldo inicial é permitido e auditado (`treasury.opening_change`), com data até a do primeiro movimento | `O saldo inicial não pode ser depois do primeiro movimento` |
| Movimento maior que zero, com data de 2000 a hoje | `Informe um valor maior que zero` |
| Movimento nunca antes do saldo inicial | `A data é anterior ao saldo inicial da conta` |
| Conta inativa não recebe movimento novo; o estorno é aceito | `Esta conta está inativa` |
| Estorno único, com data entre a do movimento e hoje | `Este movimento já foi estornado` / `O estorno não pode ser anterior ao movimento` |
| Transferência entre contas diferentes | `Escolha duas contas diferentes` |
| Estorno de movimento de liquidação só pela liquidação | `Estorne a liquidação no título` |
| Conta com saldo diferente de zero pode ser inativada? Não | `Zere o saldo antes de inativar a conta` |

Saldo em `d` = saldo inicial, se a data dele é até `d`, mais a soma dos movimentos até `d`. Pode ficar negativo (cheque especial).

Rotas sob `/api/companies/{company}/treasury`: `GET /accounts` (com saldo de hoje), `POST /accounts`, `PUT /accounts/{id}`, `GET /accounts/{id}/statement` (`from`, `until`, cursor; até 1 ano; saldo anterior, movimentos com saldo corrente, saldo final), `POST /transfers`, `POST /transfers/{id}/reversal`. Permissões: `treasury.open` (nomes das contas), `treasury.data.balances` (saldos, saldo inicial e extrato), `treasury.write` (contas) e `treasury.transfer`. Sem `treasury.data.balances`, a lista vem sem valores e o extrato recusa.

Tabelas: `financial_account` (cadastro pequeno), `treasury_transfer` e `cash_movement` (lançamentos, com os dois gatilhos), com `reverses_id` única, `check (amount <> 0)` e índice `(company_id, account_id, occurred_on)`.

- [ ] **Passo 1:** testes unitários, um por linha, e o saldo: inicial 100,00 em 10/01, entrada 50,00 em 11/01, saída 30,50 em 12/01, estorno da saída em 15/01 → 100,00 no dia 10, 150,00 no 11, 119,50 no 12 e no 14, 150,00 no 15; em 09/01 não há saldo. Ver falhar, implementar, mutação ≥ 90%.
- [ ] **Passo 2:** testes de integração que falham: fluxo; isolamento; `PortContractTest` de `FinancialAccounts` e `Cash` (conta ausente, inativa e de outra empresa recusam; a gravação participa da transação de quem chama e some no rollback); campos protegidos em `CompanyFieldProjectionTest`; `@Races` de cada comando (dois estornos da mesma transferência, um entra; mesmo `requestId` transfere uma vez).
- [ ] **Passo 3:** os gatilhos: `update` e `delete` em `cash_movement` falham com a conta da API e com a de migração.
- [ ] **Passo 4:** implementar; contrato, cenário de aceite, glossário, mapa, demonstração (um banco e um caixa por empresa).
- [ ] **Passo 5:** `Fast`, `Integration` e `Portraits -Update` verdes. Commit: `A tesouraria guarda o caixa em lançamentos que só se somam`.

---

### Tarefa 4: tesouraria, telas

**Arquivos:** criar `frontend/packages/treasury/`, testes e `frontend/e2e/treasury.spec.ts`.

**Interfaces que produz:** `useFinancialAccounts(company)`, `FinancialAccountSelect({ value, onChange })`; `Route` ganha `{ page: "treasury"; accountId?: string }`.

- [ ] **Passo 1:** testes de componente: cartões das contas com saldo e total; sem `treasury.data.balances` não há valor nem extrato; extrato com saldo anterior, corrente e final; transferência recusa a mesma conta antes de enviar; saldo negativo com sinal e texto, não só cor.
- [ ] **Passo 2:** implementar contas, extrato com período e paginação, transferência e estorno com confirmação.
- [ ] **Passo 3:** jornada: criar conta, transferir, conferir os dois saldos, estornar, conferir de novo; retrato das telas.
- [ ] **Passo 4:** portões do front e `E2E` verdes. Commit: `A tela mostra o saldo, o extrato e as transferências`. PR `Tesouraria`, tudo verde, merge.

---

### Tarefa 5: títulos, emissão e consulta

**Arquivos:** criar `finance/titles-api/`, `finance/titles/`, `V<n>__titles_create_title.sql`, `docs/comportamento/titulos.md`, ADR "um título só, com natureza"; alterar o que a Tarefa 1 altera.

**Interfaces que produz:**

```kotlin
// titles-api
@JvmInline value class TitleId(val value: UUID)
enum class TitleKind(override val key: String) : Keyed { PAYABLE("payable"), RECEIVABLE("receivable") }
data class TitlesChanged(override val company: CompanyId) : CompanyEvent
```

Agregado `Title(id, kind, plan, installment, installments, party, account, description, document, note, competence: YearMonth, dueDate, amount, settlements, cancelled, revision)`. `TitleStatus` é `open`, `settled` ou `cancelled`, derivado das liquidações e do cancelamento; `isOverdue(today)` = em aberto e `dueDate < today`. `InstallmentPlan.issue(...)` gera de 1 a 60 títulos com o valor total dividido (`Money.split`) e vencimentos de `DueDate.monthly`; todos levam a competência da operação.

| Regra | Recusa |
|---|---|
| Descrição de 1 a 160; documento até 60; observação até 500 | `Informe uma descrição de até 160 caracteres` … |
| Valor maior que zero, até `Caps.DOCUMENT` | `Informe um valor maior que zero` |
| De 1 a 60 parcelas | `Informe de 1 a 60 parcelas` |
| A receber exige cliente; a pagar aceita sem parceiro, ou fornecedor ou colaborador | `Escolha o cliente` / `Escolha um parceiro com papel de cliente` / `Escolha um parceiro com papel de fornecedor ou colaborador` |
| Parceiro e conta ativos, da mesma empresa | `Escolha um parceiro ativo` / `Escolha uma conta ativa do plano` |
| Natureza da conta igual à do título: receita a receber, despesa a pagar | `Escolha uma conta de receita` / `Escolha uma conta de despesa` |
| Alterar título cancelado | `Este título foi cancelado` |
| Mudar o valor com liquidação de pé | `Estorne as liquidações antes de mudar o valor` |
| Manter parceiro ou conta inativos na alteração é aceito; trocar para um inativo, não | — |
| Cancelar exige motivo e nenhuma liquidação de pé; cancelar duas vezes não audita de novo | `Estorne as liquidações antes de cancelar` |

Rotas sob `/api/companies/{company}/payables` e `/api/companies/{company}/receivables`: `GET` (paginada por vencimento e id; filtros `search`, `status`, `overdue`, `from`, `until`, `party`, `account`; com os totais do filtro), `POST`, `GET /{id}` (com as parcelas irmãs e as liquidações), `PUT /{id}`, `POST /{id}/cancellation`. Cada natureza é um módulo de permissões: `payables.open|write|settle` e `receivables.open|write|settle`. São dois controllers finos, `PayableController` e `ReceivableController`, cada um com o seu `@CompanyRoutes` e os seus `@RequiresAction`, que chamam os mesmos casos de uso com a natureza fixa: a permissão fica declarada na rota, e a regra existe uma vez só. Id de título da outra natureza responde 404.

Tabelas `installment_plan(company_id, id, request_id)` (lançamento, com os dois gatilhos) e `title` (marcada em `EDITABLE`), com `balance decimal(18,2)`, `check (balance between 0 and amount)` e índice por `(company_id, kind, due_date, id)`.

- [ ] **Passo 1:** testes unitários, um por linha; 100,00 em 3 de 31/01/2027 dá 33,33 em 31/01, 33,33 em 28/02 e 33,34 em 31/03; vencimento hoje não é vencido e ontem é. Ver falhar, implementar, mutação ≥ 90%.
- [ ] **Passo 2:** testes de integração que falham: fluxo; isolamento, inclusive parceiro e conta de outra empresa no corpo; quem só tem `receivables.open` recebe 403 em `/payables`; filtros e totais; `@Races` de cada comando.
- [ ] **Passo 3:** migração, repositório, serviço, controller, contrato, cenário de aceite, glossário, mapa, demonstração.
- [ ] **Passo 4:** `Fast`, `Integration`, `Portraits -Update` verdes. Commit: `Contas a pagar e a receber são o mesmo título, com natureza e parcelas`.

---

### Tarefa 6: títulos, liquidação e estorno

**Arquivos:** alterar `finance/titles/`; criar `V<n>__titles_create_settlement.sql`, ADR "liquidação e caixa na mesma transação".

**Interfaces que consome:** `Cash.record`, `Cash.reverse`, `FinancialAccounts.summaries` (Tarefa 3).

`Settlement(id, date, principal, interest, penalty, discount, account, method, reversal?)`. Caixa = principal + juros + multa − desconto. O saldo do título baixa só o principal. `method`: `cash`, `pix`, `card`, `boleto`, `transfer`.

| Regra | Recusa |
|---|---|
| Principal maior que zero e até o saldo | `Informe o principal de até <saldo>`, com o saldo escrito por `Caps.amount` |
| Juros, multa e desconto de zero a `Caps.DOCUMENT` | `Informe juros, multa e desconto com até duas casas decimais` |
| Desconto menor que principal + juros + multa | `O desconto precisa ser menor que o total a pagar` |
| Data de 2000 a hoje (`BusinessDate.of`) | a do kernel |
| Título cancelado | `Este título foi cancelado` |
| Estorno único, com motivo e data entre a da liquidação e hoje | `Esta liquidação já foi estornada` |

Rotas: `POST /{id}/settlements` e `POST /{id}/settlements/{settlement}/reversal`, com `payables.settle` ou `receivables.settle`. A receber entra no caixa; a pagar sai. O estorno devolve o principal ao saldo e reabre o título; fica auditado.

- [ ] **Passo 1:** testes unitários, um por linha, e o ciclo: título de 100,00; liquida 40,00 → em aberto, saldo 60,00; liquida 60,00 com 2,00 de juros, 1,00 de multa e 3,00 de desconto → caixa 60,00, liquidado; estorna a segunda → em aberto, saldo 60,00. Ver falhar, implementar, mutação ≥ 90%.
- [ ] **Passo 2:** testes de integração que falham: liquidar a pagar e a receber e conferir o extrato; conta inativa, de outra empresa ou data anterior ao saldo inicial recusam e o título continua em aberto, sem movimento; estornar e conferir o saldo da conta. `@Races`: duas liquidações de 60,00 num título de 100,00, uma entra e a outra recebe 409 ou 400; o mesmo `requestId` liquida uma vez; liquidar e cancelar juntos, um vence; dois estornos, um entra.
- [ ] **Passo 3:** gatilhos de só inclusão nas duas tabelas; `debitsHaveACeiling` na baixa do saldo.
- [ ] **Passo 4:** implementar; contrato, cenário de aceite, mapa, demonstração com título parcial e título liquidado.
- [ ] **Passo 5:** `Fast`, `Integration`, `Portraits -Update` verdes. Commit: `A liquidação baixa o título e movimenta o caixa na mesma gravação`.

---

### Tarefa 7: títulos, telas

**Arquivos:** criar `frontend/packages/titles/`, testes e `frontend/e2e/titles.spec.ts`; estender `frontend/operations/`.

**Interfaces que produz:** `Route` ganha `{ page: "payables" | "receivables"; titleId?: string }`.

- [ ] **Passo 1:** testes de componente: "A pagar" e "A receber" usam os mesmos componentes com a natureza; prévia das parcelas igual à do servidor; vencido sinalizado por texto e cor; formulário de liquidação mostra o total do caixa e preenche o principal com o saldo; quem não tem `settle` não vê "Liquidar"; dois cliques mandam um pedido só.
- [ ] **Passo 2:** implementar: lista com filtros e totais, lançar com parcelas, ficha com parcelas irmãs e histórico de liquidações, alterar, cancelar, liquidar, estornar.
- [ ] **Passo 3:** jornada: lançar 100,00 em 3 vezes, liquidar parte da primeira, conferir o saldo da conta, estornar, conferir de novo, cancelar a terceira; com conta sem permissão de liquidar. Retratos das telas.
- [ ] **Passo 4:** operação: liquidações simultâneas com carga de leitura, parada forçada da API, restauração e conferência: soma dos movimentos = saldo das contas e principal liquidado + saldo = valor de cada título.
- [ ] **Passo 5:** portões do front, `E2E` e `Operations` verdes. Commit: `A tela lança, parcela, liquida e estorna títulos`.

---

### Tarefa 8: provas negativas e fechamento

- [ ] **Passo 1:** em cópia descartável, registrar em `docs/qa/fase-1-sabotagens.md` quem reprova cada uma: retirar a trava da liquidação; gravar o caixa fora da transação; apagar um gatilho de só inclusão; trocar `<` por `<=` em `isOverdue`; somar juros ao principal na baixa; ler `cash_movement` a partir de Títulos; gravar "vencido" em coluna.
- [ ] **Passo 2:** `./scripts/verify.ps1` completo. PR `Títulos a pagar e a receber`, tudo verde, merge.

## Fim da fase

- [ ] Lançar, parcelar, liquidar em parte, estornar e conferir o saldo funciona na tela e tem teste de corrida.
- [ ] Os portões da seção 4 do plano mestre estão verdes na `master`.
- [ ] O plano da fase 2 está escrito.
