# Fase 1, núcleo: plano de implementação

> **Situação em 28/12/2026:** detalhado contra o código da `master` (`459e930`) e a documentação das bibliotecas. O dono pediu a construção no mesmo dia, e as 10 tarefas estão prontas. Os quatro PRs previstos nos passos viraram um só, com a fase inteira.

> **Para quem executa:** use superpowers:subagent-driven-development ou superpowers:executing-plans, tarefa por tarefa. Os passos usam caixas (`- [ ]`) para acompanhar.

**Objetivo:** lançar, parcelar, liquidar em parte, estornar e conferir o saldo: plano de contas, tesouraria e títulos, sob os mesmos portões da fundação.

**Arquitetura:** três contextos novos, cada um com o módulo `-api` e o de implementação, no molde de Parceiros. Títulos depende de `parties-api`, `chart-api` e `treasury-api`. Liquidar grava o título e o caixa na mesma transação, por chamada direta à porta `Cash`, da Tesouraria. Nenhum contexto lê tabela de outro.

**Tecnologias:** as da fundação, sem dependência nova.

**Especificação:** [plano-mestre.md](plano-mestre.md), seções 2, 3.6, 3.7 e 8 (coluna "Proposta"). A forma de cada passo é a da [receita](como-criar-feature.md): este plano diz o que decidir, e ela, onde cada coisa entra.

## Restrições globais

- Valem as do [plano da fundação](plano-fundacao.md): código em inglês, telas e mensagens em português; nenhuma supressão de lint; arquivo Kotlin e módulo `-api` até 250 linhas, arquivo do front até 200; 90% de cobertura de linhas e desvios por módulo; 90% de mutação do domínio; teste primeiro; commit em uma frase no presente, sem prefixo.
- Nenhum teste parametrizado no Kotlin: o inventário perde o nome do método.
- Todo comando trava a empresa (`CompanyLock.lock`) antes da primeira leitura que decide, usa `Isolation.READ_COMMITTED`, grava, audita e só então publica o fato. A repetição não grava, não audita e não publica.
- Numa rota com `{id}`, o registro que não existe responde 404 antes de qualquer outra regra: é o que esconde o de outra empresa. Antes dele vem só a forma do corpo: um `PUT` com corpo inválido responde 400 sem procurar o registro, exista ele ou não, e por isso não revela nada.
- Dinheiro chega como texto, vira `Money` por `moneyText` e sai como texto com duas casas. Conta de saldo, só no domínio: `application` não subtrai, e `R$` só aparece pelo `Caps.amount`.
- Lançamento (`treasury_transfer`, `cash_movement`, `title_settlement`, `title_settlement_reversal`) só aceita inclusão, com os dois gatilhos na migração que cria a tabela e sem chave estrangeira em cascata.
- Nenhum cadastro é excluído: inativa. "Vencido" nunca é gravado nem é chave de enum: é o booleano `overdue`, calculado com o dia da empresa.
- Nenhuma coluna, valor de enum ou apelido de SQL tem o nome exato da tabela de outro contexto (`account`, `party`, `title`): a regra do dono da tabela lê a palavra. Use `account_id`, `party_id` e, na origem do movimento, nada (veja a Tarefa 4).
- Chave de operação auditada só tem letras e pontos: com `_`, `everyPermissionLiteralIsInTheCatalog` não a encontra e reprova.
- Quatro PRs, nesta ordem, cada um só com todos os jobs verdes: pendências da fundação, plano de contas, tesouraria, títulos.

## O que mudou do rascunho

| Rascunho | Agora | Por quê |
|---|---|---|
| Tabela `installment_plan` | Não existe. `title.plan_id` é a chave do pedido e a identidade do parcelamento | A tabela só guardaria a chave. O reenvio se reconhece refazendo o parcelamento e comparando |
| Coluna `name_key` | Não existe. O domínio compara por `Text.key` com a árvore ou a lista inteira na mão, sob a trava | São cadastros pequenos. A chave única do banco fica no nome, como rede |
| `penalty` | `fine` | É o nome que as regras de dinheiro reconhecem |
| `Cash` recebe `Actor` | Não recebe | Quem fez está no histórico, gravado pelo comando na mesma transação |
| Movimento com id próprio, separado do da liquidação | O mesmo id nos dois | A chave estrangeira passa a garantir no banco que não há liquidação sem caixa |
| Recusa "Estorne a liquidação no título" | Não existe | Nenhuma rota estorna um movimento avulso: só transferência ou liquidação |
| Auditoria `treasury.opening_change` | `treasury.opening.change` | O `_` reprova no harness |
| `ChartAccountSelect` e `FinancialAccountSelect` | Ganchos que devolvem opções | O `EntryForm` monta os campos por `options` |
| Pendências da fundação sem tarefa | Tarefa 1 | Têm de sair antes do primeiro comando que mexe com dinheiro |

## O que a documentação decidiu

Consultado no Context7 em 28/12/2026. O SQL deste plano ainda não rodou em banco nenhum: o passo da migração de cada tarefa é a primeira prova dele.

| Assunto | O que diz | O que se faz |
|---|---|---|
| MariaDB, comparação de linha | `(a,b) > (?,?)` não usa índice | Em `title` e `cash_movement`, o cursor compara coluna a coluna. `pageByName` continua só nos cadastros |
| MariaDB, `CHECK` | Só falha com falso: nulo passa | Cada `check` abaixo é escrito para nunca dar nulo |
| MariaDB, gatilho e cascata | A cascata não aciona gatilho. Um gatilho para vários eventos só a partir da 12.0 | Nenhuma cascata, e dois gatilhos por tabela |
| MariaDB, chave única | Aceita vários nulos | `reverses_id` nulo e único: um estorno por movimento, garantido pelo banco |
| MariaDB, chave estrangeira composta | Com uma coluna nula, não confere | `party_id` e `transfer_id` podem ser nulos |
| MariaDB, `auto_increment` | Tem de abrir um índice; tem buracos; serve para ordenar, não para numerar | `entry_number` desempata o mesmo dia no extrato e nunca aparece na tela |
| MariaDB, `SUM` | Sem linha, devolve nulo | `coalesce(sum(amount),0)` |
| Flyway com MariaDB | DDL não volta atrás. `delimiter` é aceito | Migrações pequenas. A que falhar no banco de desenvolvimento se resolve com `down.ps1 -Volumes` |
| Spring, propagação | Exceção num escopo interno condena a transação inteira, e engoli-la dá `UnexpectedRollbackException` | `Cash` é `MANDATORY`, e Títulos nunca captura a recusa dela |
| Spring Boot, data na consulta | Sem configuração, `LocalDate` em `@RequestParam` é lido no formato curto do idioma do pedido | Todo `from` e `until` leva `@DateTimeFormat(iso = ISO.DATE)` |
| HikariCP | `connectionTimeout` padrão de 30 s; `validationTimeout` precisa ser menor que ele | 5000 e 3000 ms (Tarefa 1) |
| Vitest, `expectTypeOf` | Não faz nada quando o teste roda | Quem reprova o tipo errado é o `npm run typecheck`, que já inclui `tests/` |
| MDN, `<input type="month">` | O valor é `aaaa-MM`; o navegador sem suporte mostra um campo de texto | `pattern`, e a recusa da tela (Tarefa 8) |

A documentação consultada não confirma como o Jackson 3 escreve `YearMonth`: um teste fixa `"2027-01"` (Tarefa 6).

## Pontos de atenção

O que mais pode incomodar quem usa e que as regras, sozinhas, não cobrem. Cada um tem o teste na tarefa indicada.

1. Lançar em 3 vezes, perder a resposta e reenviar depois que alguém já liquidou a primeira parcela: devolve as mesmas 3, sem duplicar e sem falso conflito (Tarefa 6).
2. Mais de 100 movimentos num dia só: a segunda página do extrato continua o saldo de onde a primeira parou (Tarefa 4).
3. Liquidar com data anterior ao saldo inicial da conta: a recusa cai no campo da data, e nem o título nem o caixa mudam (Tarefas 7 e 9).
4. Navegador sem campo de mês: quem digita `1/2027` lê, no campo, como escrever (Tarefa 8).
5. Empresa com mais de 100 parceiros: quem não está nos primeiros é achado pela busca, e o escolhido não some quando a busca muda (Tarefas 8 e 9).

## Arquivos

```text
finance/chart-api, finance/chart           contexto chart: ChartGroup, ChartAccount
finance/treasury-api, finance/treasury     contexto treasury: FinancialAccount, Movement, Transfer, Statement
finance/titles-api, finance/titles         contexto titles: Title, InstallmentPlan, Settlement
finance/app/src/main/resources/db/finance  V2 chart, V3 treasury, V4 e V5 titles
finance/app/src/main/resources/seed/demo   V3 chart, V5 treasury, V7 titles; V4, V6 e V8, os direitos de cada um
frontend/packages/{chart,treasury,titles}  um pacote por contexto
docs/adr                                   0022 a 0025
docs/comportamento                         plano-de-contas.md, tesouraria.md, titulos.md
```

Todo contexto altera também: `settings.gradle.kts`, `finance/app/build.gradle.kts` e os locks; `CompanyModule`, `Permission` e `PermissionCatalog`; `docs/openapi.json` e os tipos do front; `RouteSamples`, `ResponseContractTest`, `EnumColumnsTest`, `PortContractTest` e `Demo.kt`; `scripts/acceptance.py`; `docs/glossario.md` e o índice de `docs/comportamento/README.md`. As tarefas abaixo só repetem o que tem uma decisão dentro.

Ids da demonstração, todos `00000000-0000-4000-8000-000000000NNN`: `03xx` no plano de contas, `04xx` na tesouraria, `05xx` nos títulos; final `99` é a chave de pedido da amostra. As datas valem para o relógio dos retratos, 01/12/2026: nada gravado depois desse dia.

---

### Tarefa 1: pendências da fundação

**Arquivos**
- Alterar: `frontend/packages/shared/src/session/CompanySession.tsx`, `shared/src/ui/EntryForm.tsx`, `shared/src/ui/entryValues.ts`, `frontend/packages/app/src/CompanyWorkspace.tsx`, `frontend/tests/support/renderWithCompany.tsx`, `finance/app/src/main/resources/application.properties`, `finance/app/src/test/kotlin/finance/harness/KotlinText.kt`, `BoundariesTest.kt`.
- Testes: `frontend/tests/entry-form.test.tsx`, `frontend/tests/shared.test.tsx`, `HarnessSelfTest.kt`, `ApplicationTest.kt`.

**Interfaces que produz**

```ts
// CompanySession: um aviso que sobrevive à troca de tela
notify: (text: string) => void;
// entryValues.ts: a lista tipada só como EntryField[] não sabe os nomes nem os tipos, e o tipo passa a dizer isso
type ValueOf<F extends EntryField> = string extends F["name"] ? string | number | string[] : /* os casos de hoje */;
```

- [x] **Passo 1: a recusa que chega depois de sair.** Em `entry-form.test.tsx`, que falham:
  - `a recusa que chega depois de sair do formulário avisa com o nome dele e o motivo`: envia, desmonta o formulário, responde 409 `Já existe um parceiro com este documento.`; `notify` é chamado uma vez com `Novo parceiro: operação recusada. Já existe um parceiro com este documento.`;
  - `a confirmação que chega depois de sair não avisa`: `notify` não é chamado.
- [x] **Passo 2:** em `shared.test.tsx`, `o aviso da empresa fica na tela nova até ser fechado`: texto em `role="alert"`, continua depois de trocar de rota, e o botão `Fechar aviso` o tira.
- [x] **Passo 3:** implementar. Em `EntryForm.send`, o `if (!formRef.current)` avisa quando `outcome.status === "refused"` e sai. `CompanyWorkspace` guarda o texto, põe `notify` na sessão e mostra o aviso acima do `<main>`; a propriedade `session` dele vira `Omit<CompanySession, "notify">`. O aviso seguinte substitui o anterior.
- [x] **Passo 4: o tipo da lista larga.** Em `entry-form.test.tsx`, com `expectTypeOf`: `EntryValues<EntryField[]>[string]` é `string | number | string[]`; um campo `integer` literal continua `number`, o opcional `number | ""`, o de várias escolhas a lista das chaves, e o de texto `string`. Ver o `typecheck` falhar, aplicar o tipo acima, ver passar.
- [x] **Passo 5: a baixa partida por `+`.** Em `HarnessSelfTest.debitsHaveACeiling`, acrescentar o texto partido em dois literais: sem `>= ?` reprova; com `>= ?` e `== 1` passa. Ver falhar. Em `KotlinText`, extrair de `codeLiterals` a função `joinedLiterals(text: String): List<Pair<String, Int>>` (texto junto e posição do primeiro), fazer `codeLiterals` usá-la, e trocar `literals` por ela em `debitsHaveACeiling`.
- [x] **Passo 6: 503 em segundos.** Em `ApplicationTest`, `aMissingDatabaseIsToldInSeconds`: `dataSource.unwrap(HikariDataSource::class.java)` tem `connectionTimeout == 5000L` e `validationTimeout == 3000L`. Ver falhar com 30000. Em `application.properties`:

```properties
# Sem banco, a resposta sai em 5 s. A conferência de uma conexão precisa durar menos que a espera por ela.
spring.datasource.hikari.connection-timeout=5000
spring.datasource.hikari.validation-timeout=3000
```

- [x] **Passo 7:** linhas do aviso e dos 5 s em `docs/comportamento/plataforma.md`. `./scripts/verify.ps1 -Stage Fast` e `-Stage Integration` verdes.
- [x] **Passo 8:** um commit por assunto. PR `Pendências da fundação`, tudo verde, merge.

---

### Tarefa 2: plano de contas, do domínio à rota

**Arquivos**
- Criar: `finance/chart-api/src/main/kotlin/finance/chart/api/ChartAccounts.kt`; em `finance/chart`, `domain/{Chart,ChartGroup,ChartAccount,ChartNames}.kt`, `application/{ChartCommands,ChartQuery,ChartRepository,ChartView,PublishedChartAccounts}.kt`, `adapters/persistence/JdbcChart.kt`, `adapters/web/{Bodies,ChartController}.kt`; `V2__chart_create_groups_and_accounts.sql`; `seed/demo/V3__demo_chart.sql`; `docs/comportamento/plano-de-contas.md`; `docs/adr/0022-plano-de-contas-em-dois-niveis.md`.
- Testes: `finance/chart/src/test/kotlin/finance/ChartTest.kt`; em `finance/app`, `ChartRoutesTest.kt` e `ChartRacesTest.kt`.

**Interfaces que produz**

```kotlin
// chart-api
@JvmInline value class ChartAccountId(val value: UUID)
enum class Nature(override val key: String) : Keyed { REVENUE("revenue"), EXPENSE("expense") }
/** [usable]: a conta e o grupo dela estão ativos. */
data class ChartAccountSummary(val id: ChartAccountId, val code: String?, val name: String, val groupName: String, val nature: Nature, val usable: Boolean)
fun interface ChartAccounts {
    /** As contas da empresa entre os [ids], inclusive as inativas; a que não existe nela fica fora do mapa. */
    fun summaries(company: CompanyId, ids: Set<ChartAccountId>): Map<ChartAccountId, ChartAccountSummary>
}
data class ChartChanged(override val company: CompanyId) : CompanyEvent

// finance.chart.domain
class ChartGroup { val id: UUID; val nature: Nature; val name: ChartName; val active: Boolean; val revision: Int }
class ChartAccount { val id: ChartAccountId; val group: UUID; val code: ChartCode?; val name: ChartName; val active: Boolean; val revision: Int }
/** A árvore inteira da empresa, lida sob a trava: toda regra que olha os vizinhos mora aqui. */
class Chart(val groups: List<ChartGroup>, val accounts: List<ChartAccount>) {
    fun registerGroup(id: UUID, nature: Nature, name: ChartName): ChartGroup
    fun changeGroup(group: ChartGroup, edit: GroupEdit): ChartGroup
    fun registerAccount(id: ChartAccountId, details: AccountDetails): ChartAccount
    fun changeAccount(account: ChartAccount, edit: AccountEdit): ChartAccount
}
```

| Regra | Recusa |
|---|---|
| Nome de 1 a 160 caracteres | 400 `Informe um nome de até 160 caracteres` |
| Nome de grupo único na natureza, por `Text.key` | 409 `Já existe um grupo com este nome` |
| Nome de conta único no grupo, idem | 409 `Já existe uma conta com este nome neste grupo` |
| Código opcional, de até 20 caracteres de `[0-9A-Z.-]`, gravado em maiúsculas, único na empresa | 400 `Informe um código de até 20 letras, números, pontos ou hífens`; 409 `Já existe uma conta com este código` |
| Conta nova, ou movida, só para grupo ativo da empresa | 400 `Escolha um grupo ativo` |
| A conta só muda para grupo da mesma natureza | 400 `A conta só muda para um grupo da mesma natureza` |
| A natureza do grupo não muda: não é campo do `PUT` | nenhuma |
| Revisão desatualizada | 409, a do kernel |

**Rotas**, sob `/api/companies/{company}/chart`: `GET` (árvore com os inativos, por natureza, nome do grupo, código e nome), `POST /groups`, `PUT /groups/{id}`, `POST /accounts`, `PUT /accounts/{id}`. Todas com `@RequiresAction`: `chart.open` para ler e `chart.write` para gravar. Módulo `CHART("chart")`, "Plano de contas"; `chart.write` exige `chart.open`. Cada gravação devolve o registro gravado.

```sql
-- V2__chart_create_groups_and_accounts.sql
create table chart_group (
  company_id varchar(64) not null,
  id uuid not null,
  nature enum('revenue', 'expense') not null,
  name varchar(160) not null,
  active boolean not null,
  revision int not null,
  request_id uuid not null,
  primary key (company_id, id),
  -- Rede: o domínio já compara sem caixa nem acento, com a empresa travada.
  unique key uq_chart_group_company_id_nature_name (company_id, nature, name),
  unique key uq_chart_group_company_id_request_id (company_id, request_id),
  constraint fk_chart_group_company_id foreign key (company_id) references company (id),
  constraint ck_chart_group_active check (active in (0, 1))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table chart_account (
  company_id varchar(64) not null,
  id uuid not null,
  group_id uuid not null,
  code varchar(20) default null,
  name varchar(160) not null,
  active boolean not null,
  revision int not null,
  request_id uuid not null,
  primary key (company_id, id),
  unique key uq_chart_account_company_id_group_id_name (company_id, group_id, name),
  unique key uq_chart_account_company_id_code (company_id, code),
  unique key uq_chart_account_company_id_request_id (company_id, request_id),
  constraint fk_chart_account_group_id foreign key (company_id, group_id) references chart_group (company_id, id),
  constraint ck_chart_account_code check (code is null or code regexp '^[0-9A-Z.-]{1,20}$'),
  constraint ck_chart_account_active check (active in (0, 1))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;
```

As duas entram em `TableOwnershipTest.bounded`: a árvore é lida inteira.

- [x] **Passo 1:** `ChartTest` (`@Tag("unit")`), que falha:

| Teste | Confere |
|---|---|
| `aNameHasUpTo160Characters` | 160 passa; 161 e só espaços recusam |
| `aGroupNameIsUniqueWithinItsNature` | "Serviços" e "SERVICOS" na mesma natureza recusam; em naturezas diferentes, passam; o próprio grupo pode mudar só a caixa |
| `anAccountNameIsUniqueWithinItsGroup` | igual, por grupo |
| `aCodeIsOptionalUppercasedAndUnique` | `" rec-01 "` vira `REC-01`; em branco vira nulo; `a_b` e 21 caracteres recusam; repetido recusa com 409 |
| `anAccountEntersOnlyAnActiveGroup` | grupo inativo e grupo desconhecido dão a mesma recusa; a conta que já estava no grupo inativado continua editável |
| `anAccountStaysWithinItsNature` | mover de receita para despesa recusa |
| `anEditOfAnotherRevisionIsRefused` | revisão 1 sobre 2 recusa; sobre 1 devolve 2 |
| `aReplayComparesEveryField` | `replays` falso ao mudar cada campo, um por vez: nome, código, grupo e situação |

- [x] **Passo 2:** `./gradlew :finance:chart:test -PtestSuite=unit`: falha por não compilar. Implementar o domínio. `./gradlew :finance:chart:pitest -PmutationThreshold=90` verde.
- [x] **Passo 3:** testes de banco, que falham:

| Teste | Confere |
|---|---|
| `ChartRoutesTest.theTreeIsRegisteredReadAndEdited` | dois grupos e três contas, na ordem da rota, com o inativo |
| `ChartRoutesTest.aRepeatedRequestReturnsTheFirstResult` | mesma chave e dados: um registro e um fato; mesma chave com outro nome: 409 |
| `ChartRoutesTest.theSameIdInAnotherCompanyIsAnotherAccount` | o mesmo id em duas empresas; editar uma não muda a outra |
| `ChartRoutesTest.whoOnlyReadsDoesNotWrite` | só com `chart.open`, as quatro gravações dão 403 |
| `PortContractTest.theChartAnswersWithTheAccountsOfTheCompany` | id desconhecido e de outra empresa fora do mapa; `usable` falso com a conta inativa e com o grupo inativo |
| `ChartRacesTest`, com `@Races` nas 4 rotas | a mesma chave duas vezes cria um; dois nomes iguais, 200 e 409; duas edições da revisão 1, 200 e 409 |

- [x] **Passo 4:** migração, `JdbcChart`, casos de uso, controller, contrato e listas do harness. Amostras: grupo `0301`, conta `0311`.
- [x] **Passo 5:** demonstração. `matriz`: grupos `0301` "Receita operacional", `0302` "Despesas fixas", `0303` "Despesas variáveis"; contas `0311` Vendas, `0312` Serviços, `0313` Pessoal, `0314` Aluguel e contas, `0315` Fornecedores, `0316` Impostos e `0317` Conta Antiga, inativa. `filial` (`033x`) e `outra` (`034x`): um grupo e uma conta de cada natureza. O mesmo arquivo dá `chart.open` ao perfil "Consulta".
- [x] **Passo 6:** ADR 0022: o título se classifica sempre numa conta; o grupo organiza o DRE e dá a natureza; dois níveis, sem árvore livre. Glossário: Plano de contas, Grupo de contas, Conta do plano, Natureza. Mapa e cenários de aceite `plano-de-contas` e `plano-de-contas-em-corrida`.
- [x] **Passo 7:** `Fast`, `Integration` e `Portraits -Update` verdes, com a diferença lida. Commit: `O plano de contas classifica receitas e despesas em grupos e contas`.

---

### Tarefa 3: plano de contas, tela

**Arquivos**
- Criar: `frontend/packages/chart/src/{index.ts,queries.ts,commands.ts}`, `domain/chart.ts`, `ui/{ChartScreen,GroupCard,GroupForm,AccountForm,useAccountOptions}.tsx`; `frontend/tests/{chart.test.tsx,domain-chart.test.ts}`; `frontend/e2e/chart.spec.ts`.
- Alterar: rotas, menu e telas do shell; `frontend/tsconfig.json` e `tsconfig.test.json`; `page-spacing.spec.ts`.

**Interfaces que produz**

```ts
// Route
| { page: "chart"; form?: "group" | "account"; id?: string }   // sem id, o formulário cadastra
// @finance/chart
export { ChartScreen };
/** As contas utilizáveis da natureza, "Grupo · Conta" com o código na frente quando há. null: lendo. */
export function useAccountOptions(nature: Nature): { options: { value: string; label: string }[] | null; failed: boolean; reload: () => void };
```

Menu, na ordem final: Contas a pagar, Contas a receber, Tesouraria, Parceiros, Plano de contas, Permissões. A tela inicial continua Parceiros até o painel da fase 2. Um `form` desconhecido no endereço é ignorado.

- [x] **Passo 1:** testes que falham: `separa receitas e despesas, com as contas dentro de cada grupo`; `esconde os inativos até a pessoa pedir`; `quem só consulta não vê botão de gravar nem abre o formulário pelo endereço`; `dois cliques em Salvar mandam um pedido só`; cada recusa da tabela da Tarefa 2 no campo dela; `inativar um grupo diz que as contas dele deixam de ser oferecidas`; `a conta de grupo inativo não é oferecida`; `sem nenhum grupo, convida a criar o primeiro`; `a leitura que falha avisa e tenta de novo`.
- [x] **Passo 2:** implementar. A situação muda por comando próprio, no molde do `SituationCommand` de Parceiros.
- [x] **Passo 3:** jornada `chart.spec.ts`: cria grupo e conta, renomeia, inativa e reativa; a conta "consulta" só vê. Conferir a tela em 1280 e 375 px, pelo teclado e com nomes de 160 caracteres.
- [x] **Passo 4:** em `frontend/`, `npm run lint`, `npm run typecheck`, `npx vitest run` e `npm run mutation -- chart`; depois `-Stage E2E` e `-Stage Portraits -Update`. Commit: `A tela organiza o plano de contas por natureza e grupo`.
- [x] **Passo 5:** `python -m graphify update .`; `verify.ps1 -Stage All`; `inventory.py --update`. PR `Plano de contas`, tudo verde, merge.

---

### Tarefa 4: tesouraria, do domínio à rota

**Arquivos**
- Criar: `finance/treasury-api/src/main/kotlin/finance/treasury/api/Treasury.kt`; em `finance/treasury`, `domain/{FinancialAccount,Opening,Movement,Transfer,Statement}.kt`, `application/{AccountCommands,TransferCommands,CashLedger,TreasuryQuery,TreasuryRepository,TreasuryViews,PublishedAccounts}.kt`, `adapters/persistence/{JdbcAccounts,JdbcCash}.kt`, `adapters/web/{Bodies,TreasuryController}.kt`; `V3__treasury_create_accounts_and_movements.sql`; `seed/demo/V5__demo_treasury.sql`, `V6__access_demo_treasury_rights.sql`; `docs/comportamento/tesouraria.md`; `docs/adr/0023-caixa-por-lancamento.md`.
- Testes: `finance/treasury/src/test/kotlin/finance/{FinancialAccountTest,StatementTest,TransferTest}.kt`; em `finance/app`, `TreasuryTest.kt`, `TreasuryFieldsTest.kt`, `TreasuryRacesTest.kt`.

**Interfaces que produz**

```kotlin
// treasury-api
@JvmInline value class FinancialAccountId(val value: UUID)
@JvmInline value class MovementId(val value: UUID)
enum class Flow(override val key: String) : Keyed { INFLOW("inflow"), OUTFLOW("outflow") }
data class FinancialAccountSummary(val id: FinancialAccountId, val name: String, val active: Boolean)
fun interface FinancialAccounts { fun summaries(company: CompanyId, ids: Set<FinancialAccountId>): Map<FinancialAccountId, FinancialAccountSummary> }

/** [amount] é sempre positivo: o sentido está em [flow]. */
data class CashEntry(val movement: MovementId, val account: FinancialAccountId, val date: LocalDate, val flow: Flow, val amount: Money, val description: String)
/**
 * O caixa que outro contexto movimenta. Grava na transação de quem chama, que já travou a empresa: sem transação, falha. A recusa
 * desfaz o comando inteiro, e quem chama nunca a captura.
 */
interface Cash {
    fun record(company: CompanyId, entry: CashEntry)
    fun reverse(company: CompanyId, movement: MovementId, reversal: MovementId, date: LocalDate)
}
data class TreasuryChanged(override val company: CompanyId) : CompanyEvent

// finance.treasury.domain
class Opening { val date: LocalDate; val amount: Money; companion: of(date: LocalDate, amount: String, overdrawn: Boolean, today: LocalDate): Opening }
class FinancialAccount { fun change(edit: AccountEdit, balance: Money, firstMovement: LocalDate?): FinancialAccount; fun requireEntry(date: LocalDate) }
class Movement { val signed: Money; fun reverse(reversal: MovementId, date: LocalDate, today: LocalDate, reversed: Boolean): Movement }
/** Onde o extrato está: o dia e, dentro dele, o último lançamento já contado. */
data class Position(val date: LocalDate, val entry: Long)
class StatementPeriod { val from: LocalDate; val until: LocalDate; companion: of(from: LocalDate?, until: LocalDate?, today: LocalDate, opening: Opening): StatementPeriod }
fun runningBalance(previous: Money, movements: List<Movement>): List<Money>
```

`CashLedger` implementa `Cash` com `@Transactional(propagation = Propagation.MANDATORY)`. A transferência é um registro e dois movimentos; o estorno dela é outra transferência, no sentido contrário, com `reverses_id`.

| Regra | Recusa |
|---|---|
| Nome de 1 a 160, único na empresa por `Text.key` | 400 `Informe um nome de até 160 caracteres`; 409 `Já existe uma conta com este nome` |
| Conta `bank` exige o banco, até 80; agência e número opcionais, até 20. Conta `cash` não tem nenhum dos três | 400 `Informe o banco com até 80 caracteres`; 400 `Informe agência e conta com até 20 caracteres`; 400 `Dados bancários são só de conta em banco` |
| Saldo inicial de zero a `Caps.DOCUMENT`, com `overdrawn` para o negativo, e data de 2000 a hoje | 400 `Informe o saldo inicial com até duas casas decimais`; a data, a do kernel |
| Mudar o saldo inicial é auditado, e a data dele vai até a do primeiro movimento | 409 `O saldo inicial não pode ser depois do primeiro movimento` |
| Só se inativa conta com saldo zero | 409 `Zere o saldo antes de inativar a conta` |
| Movimento maior que zero, de 2000 a hoje | 400 `Informe um valor maior que zero, com até duas casas decimais`; a data, a do kernel |
| Movimento nunca antes do saldo inicial | 400 `A data é anterior ao saldo inicial da conta <nome>` |
| Conta de outra empresa ou desconhecida, no corpo | 400 `Escolha uma conta da empresa` |
| Conta inativa não recebe movimento; o estorno é aceito | 400 `A conta <nome> está inativa` |
| Transferência entre contas diferentes, com descrição de 1 a 160 | 400 `Escolha duas contas diferentes`; 400 `Informe uma descrição de até 160 caracteres` |
| Um estorno só, com data entre a do original e hoje; o estorno não se estorna | 409 `Esta transferência já foi estornada`; 400 `O estorno não pode ser anterior ao movimento`; 409 `Um estorno não pode ser estornado` |
| Extrato de até 1 ano, a partir do saldo inicial. Sem datas: do primeiro dia do mês até hoje | as do kernel; 400 `O período é anterior ao saldo inicial da conta` |

Saldo de um dia: o saldo inicial mais a soma dos movimentos até ele. Pode ser negativo. Antes da data do saldo inicial não há saldo: o extrato começa nela. O estorno pode devolver saldo a uma conta já inativa: por isso `total` soma as inativas, e a tela mostra a inativa que tem saldo mesmo com os inativos escondidos.

**Rotas**, sob `/api/companies/{company}/treasury`:

| Rota | Autorização | Resposta |
|---|---|---|
| `GET /accounts` | `@ScopedProjection`, `treasury.open` | `{items, total}`; sem `treasury.data.balances`, `opening`, `balance` e `total` vão nulos |
| `POST /accounts`, `PUT /accounts/{id}` | `treasury.write` | a conta |
| `GET /accounts/{id}/statement?from&until&after` | `treasury.data.balances` | conta, `from` e `until` efetivos, `previous`, `items` com o saldo corrente, `next`, `closing` |
| `POST /transfers`, `POST /transfers/{id}/reversal` | `treasury.transfer` | a transferência |

Módulo `TREASURY("treasury")`, "Tesouraria". `treasury.write` e `treasury.transfer` exigem `treasury.open` e `treasury.data.balances`: quem grava recebe o registro inteiro. Auditoria: `TREASURY_OPENING_CHANGE("treasury.opening.change")`, `TREASURY_TRANSFER_CREATE("treasury.transfer.create")` e `TREASURY_TRANSFER_REVERSE("treasury.transfer.reverse")`, com "Revisão n" ou "Data aaaa-mm-dd" no detalhe, e os nomes em `history.ts`: "Mudou o saldo inicial", "Transferiu entre contas", "Estornou transferência".

```sql
-- V3__treasury_create_accounts_and_movements.sql
create table financial_account (
  company_id varchar(64) not null,
  id uuid not null,
  name varchar(160) not null,
  kind enum('bank', 'cash') not null,
  bank varchar(80) default null,
  branch varchar(20) default null,
  account_number varchar(20) default null,
  opened_on date not null,
  opening decimal(18, 2) not null,
  active boolean not null,
  revision int not null,
  request_id uuid not null,
  primary key (company_id, id),
  unique key uq_financial_account_company_id_name (company_id, name),
  unique key uq_financial_account_company_id_request_id (company_id, request_id),
  constraint fk_financial_account_company_id foreign key (company_id) references company (id),
  constraint ck_financial_account_bank check ((kind = 'bank') = (bank is not null)),
  constraint ck_financial_account_details check (bank is not null or (branch is null and account_number is null)),
  constraint ck_financial_account_active check (active in (0, 1))
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table treasury_transfer (
  company_id varchar(64) not null,
  id uuid not null,
  from_account_id uuid not null,
  to_account_id uuid not null,
  occurred_on date not null,
  amount decimal(18, 2) not null,
  description varchar(160) not null,
  reverses_id uuid default null,
  request_id uuid not null,
  recorded_at datetime(6) not null default utc_timestamp(6),
  primary key (company_id, id),
  -- Nulo em toda transferência que não é estorno; repetido, seria o segundo estorno da mesma.
  unique key uq_treasury_transfer_company_id_reverses_id (company_id, reverses_id),
  unique key uq_treasury_transfer_company_id_request_id (company_id, request_id),
  constraint fk_treasury_transfer_from_account_id foreign key (company_id, from_account_id) references financial_account (company_id, id),
  constraint fk_treasury_transfer_to_account_id foreign key (company_id, to_account_id) references financial_account (company_id, id),
  constraint fk_treasury_transfer_reverses_id foreign key (company_id, reverses_id) references treasury_transfer (company_id, id),
  constraint ck_treasury_transfer_amount check (amount > 0),
  constraint ck_treasury_transfer_accounts check (from_account_id <> to_account_id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table cash_movement (
  company_id varchar(64) not null,
  id uuid not null,
  -- A ordem de chegada, que desempata os movimentos do mesmo dia. Tem buracos e não é número de documento.
  entry_number bigint not null auto_increment,
  account_id uuid not null,
  occurred_on date not null,
  -- Com sinal: entrada positiva, saída negativa.
  amount decimal(18, 2) not null,
  description varchar(160) not null,
  -- Só o movimento de uma transferência entre contas próprias a tem; ela não é receita nem despesa.
  transfer_id uuid default null,
  reverses_id uuid default null,
  recorded_at datetime(6) not null default utc_timestamp(6),
  primary key (company_id, id),
  unique key uq_cash_movement_entry_number (entry_number),
  unique key uq_cash_movement_company_id_reverses_id (company_id, reverses_id),
  key ix_cash_movement_statement (company_id, account_id, occurred_on, entry_number, amount),
  constraint fk_cash_movement_account_id foreign key (company_id, account_id) references financial_account (company_id, id),
  constraint fk_cash_movement_transfer_id foreign key (company_id, transfer_id) references treasury_transfer (company_id, id),
  constraint fk_cash_movement_reverses_id foreign key (company_id, reverses_id) references cash_movement (company_id, id),
  constraint ck_cash_movement_amount check (amount <> 0)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;
```

A mesma migração cria os quatro gatilhos (`treasury_transfer` e `cash_movement`, `_append_only_update` e `_append_only_delete`), iguais aos de `removed_record` na `V3__platform_triggers.sql`, com a mensagem `O caixa só aceita inclusão`. `financial_account` entra em `bounded`.

As três leituras do caixa, todas pelo `ix_cash_movement_statement`:

```sql
-- Saldo até uma posição. Início do período: (from, 0); página seguinte: a do cursor; fim: (until, Long.MAX_VALUE). Duas chamadas por pedido.
select coalesce(sum(amount),0) from cash_movement
where company_id=? and account_id=? and occurred_on<=? and (occurred_on<? or entry_number<=?);
-- A página. Com cursor, a primeira data é a dele e entra a última condição, que não é comparação de linha.
select m.id,m.entry_number,m.occurred_on,m.amount,m.description,m.transfer_id,m.reverses_id,r.id as reversed_by
from cash_movement m left join cash_movement r on r.company_id=m.company_id and r.reverses_id=m.id
where m.company_id=? and m.account_id=? and m.occurred_on>=? and m.occurred_on<=? and (m.occurred_on>? or m.entry_number>?)
order by m.occurred_on,m.entry_number limit ?;
-- Os saldos de todas as contas, numa leitura só: uma por conta reprovaria em noQueryPerRow.
select account_id,sum(amount) from cash_movement where company_id=? group by account_id;
```

A última soma o caixa inteiro da empresa. O teto é o tempo que a Tarefa 10 mede; se ele passar, entra um fechamento mensal, em plano próprio.

- [x] **Passo 1:** testes unitários, que falham, um por linha da tabela de regras e mais:

| Teste | Confere |
|---|---|
| `StatementTest.theBalanceOfEachDay` | inicial 100,00 em 10/01/2027; entrada 50,00 em 11/01; saída 30,50 em 12/01; estorno da saída em 15/01: 150,00, 119,50 e 150,00 |
| `StatementTest.theStatementStartsAtTheOpening` | `from` 01/01 com inicial em 10/01 começa em 10/01; `until` 09/01 recusa |
| `StatementTest.withoutDatesItIsTheCurrentMonth` | hoje 15/03/2027: de 01/03 a 15/03 |
| `FinancialAccountTest.theOpeningMayBeOverdrawn` | `"24.62"` com `overdrawn` dá `-24.62`; `"-1"` recusa; zero com `overdrawn` é zero |
| `TransferTest.theReversalSwapsTheAccounts` | contas trocadas, mesmo valor, `reverses` do original |

- [x] **Passo 2:** implementar o domínio; `./gradlew :finance:treasury:pitest -PmutationThreshold=90` verde.
- [x] **Passo 3:** testes de banco, que falham:

| Teste | Confere |
|---|---|
| `TreasuryTest.aTransferMovesBothBalancesAndItsReversalReturnsThem` | 500,00 e 0,00; transfere 120,00: 380,00 e 120,00; estorna: 500,00 e 0,00; os dois extratos têm 2 linhas |
| `TreasuryTest.theRunningBalanceContinuesAcrossPagesOfOneDay` | 101 movimentos de 1,00 no mesmo dia: a primeira linha da página 2 tem o inicial mais 101,00, e o `closing` das duas páginas é igual |
| `TreasuryTest.anOldReversalLeavesTheClosedMonthAlone` | estornar em 05/02 o movimento de 10/01 não muda o `closing` de janeiro |
| `TreasuryTest.theStatementReadsIsoDatesInAnyLanguage` | com `Accept-Language: pt-BR`, `from=2027-01-01` dá 200 e `from=01/01/2027`, 400 |
| `TreasuryTest.theOpeningChangeEntersTheHistoryOnce` | muda, reenvia: uma linha |
| `TreasuryTest.aRepeatedTransferMovesTheCashOnce` | mesma chave: dois movimentos e um fato; com outro valor: 409 |
| `TreasuryTest.aReversalMayLeaveAnInactiveAccountWithBalance` | zera por transferência, inativa, estorna: a conta inativa volta a ter saldo, e `total` a soma |
| `TreasuryTest.theLedgerRefusesUpdateAndDelete` | `update` e `delete` em `cash_movement` e `treasury_transfer` falham com 45000, com a conta da API e com a dona do esquema |
| `TreasuryFieldsTest.balancesLeaveOnlyForWhoMaySeeThem` | sem `treasury.data.balances`: `opening`, `balance` e `total` nulos, 403 no extrato e nas gravações |
| `PortContractTest.theCashJoinsTheTransactionOfTheCaller` | sem transação, `IllegalTransactionStateException`; no rollback de quem chamou, nenhum movimento |
| `PortContractTest.theCashRefusesWhatTheAccountCannotTake` | conta desconhecida, de outra empresa, inativa e data anterior ao inicial; o estorno em conta inativa passa |
| `TreasuryRacesTest`, com `@Races` nas 4 rotas | a mesma chave transfere uma vez; dois estornos, 200 e 409; inativar correndo com uma transferência nunca deixa conta inativa com saldo; duas edições da mesma revisão, 200 e 409 |

- [x] **Passo 4:** implementar o resto. Amostras: conta `0401`, transferência `0431`, estorno com data `2026-11-28`.
- [x] **Passo 5:** demonstração. `matriz`: `0401` "Banco Modelo" (5.000,00 em 01/10/2026), `0402` "Caixa" (300,00 na mesma data) e `0403` "Conta Encerrada", inativa e zerada; transferência `0431` de 500,00 de `0401` para `0402` em 10/11/2026, com os movimentos `0441` e `0442`. `filial` e `outra`: uma conta cada. O perfil "Consulta" ganha `treasury.open` e `treasury.data.balances`, e a conta `0003`, uma regra pessoal que nega `treasury.data.balances`.
- [x] **Passo 6:** ADR 0023: saldo é soma, sem coluna de saldo na conta; o movimento tem sinal no banco e sentido no domínio; a porta `Cash` é `MANDATORY`; quem fez está no histórico. Glossário: Conta financeira, Saldo inicial, Movimento, Transferência, Estorno, Extrato. Mapa e cenários `tesouraria`, `saldos-protegidos` e `tesouraria-em-corrida`.
- [x] **Passo 7:** `Fast`, `Integration` e `Portraits -Update` verdes. Commit: `A tesouraria guarda o caixa em lançamentos que só se somam`.

---

### Tarefa 5: tesouraria, telas

**Arquivos**
- Criar: `frontend/packages/treasury/src/{index.ts,queries.ts,commands.ts}`, `domain/treasury.ts`, `ui/{TreasuryScreen,AccountList,AccountForm,Statement,TransferForm,ReversalForm,useFinancialAccountOptions}.tsx`; `frontend/tests/{treasury.test.tsx,domain-treasury.test.ts}`; `frontend/e2e/treasury.spec.ts`.
- Alterar: o mesmo que a Tarefa 3; `usePagedRead.tsx`.

**Interfaces que produz**

```ts
// Route
| { page: "treasury"; accountId?: string; form?: "account" | "transfer" | "reversal"; transferId?: string; from?: string; until?: string }
// @finance/shared/reads/usePagedRead: a última página, com o que ela traz além dos itens (saldo do extrato, totais dos títulos)
export function usePagedRead<T extends { id: string }, P extends Page<T> = Page<T>>(api, path, refreshKey?): { /* o de hoje */; page: P | null };
// @finance/treasury
export { TreasuryScreen };
/** As contas ativas. null: lendo. */
export function useFinancialAccountOptions(): { options: { value: string; label: string }[] | null; failed: boolean; reload: () => void };
```

- [x] **Passo 1:** testes que falham: `mostra o saldo de cada conta e o total`; `sem ver os saldos, a lista diz que falta a permissão e não abre o extrato`; `o saldo negativo tem o sinal, e não só a cor`; `a conta inativa com saldo aparece mesmo com os inativos escondidos`; `o extrato mostra saldo anterior, corrente e final, e a página seguinte continua a conta`; `o período recusado diz o motivo no filtro`; `a transferência para a mesma conta é recusada antes de enviar`; `o saldo inicial negativo vai com overdrawn`; `estornar pede a data e diz o efeito`; `a transferência estornada não oferece outro estorno`; `dois cliques mandam um pedido só`; cada recusa da Tarefa 4 no campo dela.
- [x] **Passo 2:** implementar. O saldo inicial são dois campos: "Saldo inicial" (`money`) e "Situação do saldo inicial" (opções "Positivo ou zero" e "Negativo (cheque especial)"). O `cited` da data (`/^A data|^Informe uma data|^O estorno/`) vem antes do da conta (`/^A conta|^Escolha/`): o nome da conta aparece na frase.
- [x] **Passo 3:** jornada `treasury.spec.ts`: cria duas contas, transfere, confere os dois saldos e o extrato, estorna, confere de novo; a conta "cadastro" vê os nomes sem os valores.
- [x] **Passo 4:** os portões do front, `E2E` e `Portraits -Update` verdes. Commit: `A tela mostra o saldo, o extrato e as transferências`. Fechamento e PR `Tesouraria` como no passo 5 da Tarefa 3.

---

### Tarefa 6: títulos, lançar e consultar

**Arquivos**
- Criar: `finance/titles-api/src/main/kotlin/finance/titles/api/Titles.kt`; em `finance/titles`, `domain/{Title,TitleDetails,InstallmentPlan,Classification,TitleFilter}.kt`, `application/{TitleCommands,TitleQuery,TitleRepository,TitleViews,TitleNames}.kt`, `adapters/persistence/JdbcTitles.kt`, `adapters/web/{Bodies,PayableController,ReceivableController}.kt`; `V4__titles_create_title.sql`; `seed/demo/V7__demo_titles.sql`, `V8__access_demo_title_rights.sql`; `docs/comportamento/titulos.md`; `docs/adr/0024-um-titulo-so-com-natureza.md`.
- Alterar: `FilteredQuery.kt`, `LedgerTest.EDITABLE` (`title`), `DomainJsonContractTest.Sample` (`YearMonth`).
- Testes: `finance/titles/src/test/kotlin/finance/{TitleTest,InstallmentPlanTest,ClassificationTest,TitleFilterTest}.kt`; em `finance/app`, `TitlesTest.kt` e `TitleRacesTest.kt`; `ValueJsonTest.kt`.

**Interfaces que consome:** `Parties.summaries`, `ChartAccounts.summaries`, `CompanyDirectory.today`.

**Interfaces que produz**

```kotlin
// titles-api
@JvmInline value class TitleId(val value: UUID)
enum class TitleKind(override val key: String) : Keyed { PAYABLE("payable"), RECEIVABLE("receivable") }
data class TitlesChanged(override val company: CompanyId) : CompanyEvent

// finance.titles.domain
enum class TitleStatus(override val key: String) : Keyed { OPEN("open"), SETTLED("settled"), CANCELLED("cancelled") }
data class TitleDetails(val party: PartyId?, val account: ChartAccountId, val description: String, val document: String?, val note: String?,
                        val competence: YearMonth, val dueDate: LocalDate, val amount: Money)
class Title {
    val id: TitleId; val plan: UUID; val kind: TitleKind; val installment: Int; val installments: Int
    val details: TitleDetails; val balance: Money; val cancellation: String?; val revision: Int
    val status: TitleStatus
    fun isOverdue(today: LocalDate): Boolean
    fun change(edit: TitleEdit): Title
    fun cancel(reason: String, revision: Int): Title
}
object InstallmentPlan {
    /** [total] traz o valor inteiro e o primeiro vencimento; todas as parcelas levam a mesma competência. */
    fun issue(plan: UUID, kind: TitleKind, total: TitleDetails, installments: Int): List<Title>
    /** O pedido repetido: refeito, dá os mesmos títulos, e nenhum foi editado. Liquidar não conta como editar. */
    fun replays(issued: List<Title>, kind: TitleKind, total: TitleDetails, installments: Int): Boolean
}
object Classification {
    /** [prior] é o título antes da edição: o que ele já citava continua aceito, mesmo inativo. */
    fun require(kind: TitleKind, details: TitleDetails, party: PartySummary?, account: ChartAccountSummary?, prior: TitleDetails?)
}
// FilteredQuery: a mesma consulta sem página, para os totais
fun whole(): Pair<String, Array<Any>>
```

A `revision` conta as edições e o cancelamento. Liquidar e estornar não a mudam: assim a edição de quem leu antes ouve a recusa certa, a do valor, e o reenvio do lançamento continua reconhecível.

| Regra | Recusa |
|---|---|
| Descrição de 1 a 160; documento até 60; observação até 500 | 400 `Informe uma descrição de até 160 caracteres`; `Informe um documento de até 60 caracteres`; `Informe uma observação de até 500 caracteres` |
| Valor maior que zero, até `Caps.DOCUMENT`, com duas casas | 400 `Informe um valor maior que zero, com até duas casas decimais` |
| De 1 a 60 parcelas, com ao menos um centavo cada | 400 `Informe de 1 a 60 parcelas`; a do kernel |
| Competência de 2000 a 2100; vencimento, o do `DueDate` | 400 `Informe uma competência entre 2000 e 2100`; a do kernel |
| A receber exige um cliente. A pagar aceita nenhum parceiro, ou fornecedor ou colaborador | 400 `Escolha um cliente`; 400 `Escolha um parceiro que seja fornecedor ou colaborador` |
| Parceiro ativo da empresa | 400 `Escolha um parceiro ativo` |
| Conta do plano utilizável da empresa, de receita a receber e de despesa a pagar | 400 `Escolha uma conta ativa do plano`; `Escolha uma conta de receita`; `Escolha uma conta de despesa` |
| Mudar o valor com liquidação de pé (`balance < amount`) | 409 `Estorne as liquidações antes de mudar o valor` |
| Alterar título cancelado | 409 `Este título foi cancelado` |
| Cancelar com motivo de 1 a 500, e sem liquidação de pé | 400 `Informe o motivo com até 500 caracteres`; 409 `Estorne as liquidações antes de cancelar` |
| Cancelar de novo com o mesmo motivo devolve o título, sem outra linha no histórico; com outro motivo | 409 `Este título foi cancelado` |

**Rotas**, iguais sob `/api/companies/{company}/payables` e `/receivables`, em dois controllers finos com a natureza fixa. O id de um título da outra natureza responde 404.

| Rota | Autorização | Observação |
|---|---|---|
| `GET` | `payables.open` | filtros `search` (descrição ou documento), `status`, `overdue`, `from`, `until` (vencimento), `party`, `account`, `after`; resposta `{items, next, totals: {count, amount, balance}}` |
| `POST` | `payables.write` | `requestId`, `installments` e os detalhes; devolve a ficha da primeira parcela |
| `GET /{id}` | `payables.open` | `{title, installments, settlements}`: as parcelas do mesmo `plan_id` e as liquidações |
| `PUT /{id}` | `payables.write` | todos os detalhes e a `revision`; muda só esta parcela |
| `POST /{id}/cancellation` | `payables.write` | `reason` e a `revision` lida |

`overdue=true` mostra só os em aberto com vencimento antes de hoje; sem ele, ou com `false`, não filtra. O cancelado conta em `count` e não soma em `amount` nem em `balance`. Módulos `PAYABLES("payables")`, "Contas a pagar", e `RECEIVABLES("receivables")`, "Contas a receber", cada um com `open`, `write` e `settle`, sem campo protegido; as duas últimas exigem a primeira. Auditoria: `TITLE_CANCEL("titles.cancel")`, "Cancelou título", com "Revisão n" no detalhe: o motivo pode citar uma pessoa.

```sql
-- V4__titles_create_title.sql
create table title (
  company_id varchar(64) not null,
  id uuid not null,
  -- A chave do pedido que lançou, e a identidade do parcelamento: as parcelas irmãs têm a mesma.
  plan_id uuid not null,
  installment smallint not null,
  installments smallint not null,
  kind enum('payable', 'receivable') not null,
  party_id uuid default null,
  account_id uuid not null,
  description varchar(160) not null,
  document varchar(60) default null,
  note varchar(500) default null,
  -- O primeiro dia do mês de competência.
  competence date not null,
  due_date date not null,
  amount decimal(18, 2) not null,
  balance decimal(18, 2) not null,
  -- Preenchido, o título está cancelado.
  cancellation_reason varchar(500) default null,
  revision int not null,
  primary key (company_id, id),
  unique key uq_title_company_id_plan_id_installment (company_id, plan_id, installment),
  key ix_title_company_id_kind_due_date_id (company_id, kind, due_date, id),
  constraint fk_title_company_id foreign key (company_id) references company (id),
  constraint fk_title_party_id foreign key (company_id, party_id) references party (company_id, id),
  constraint fk_title_account_id foreign key (company_id, account_id) references chart_account (company_id, id),
  constraint ck_title_installment check (installment between 1 and installments),
  constraint ck_title_party check (kind = 'payable' or party_id is not null),
  constraint ck_title_competence check (dayofmonth(competence) = 1),
  constraint ck_title_amount check (amount > 0),
  constraint ck_title_balance check (balance between 0 and amount)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;
```

O cursor da lista é `due_date~id`, com a condição `t.due_date>=? and (t.due_date>? or t.id>?)`. A situação vira condição sobre as colunas: em aberto, `cancellation_reason is null and balance>0`; liquidado, `cancellation_reason is null and balance=0`; cancelado, `cancellation_reason is not null`.

- [x] **Passo 1:** testes unitários, que falham, um por linha da tabela de regras e mais:

| Teste | Confere |
|---|---|
| `InstallmentPlanTest.oneHundredInThree` | 100,00 em 3 de 31/01/2027: 33,33 em 31/01, 33,33 em 28/02 e 33,34 em 31/03, todas com competência 2027-01 |
| `InstallmentPlanTest.aPlanHasFromOneToSixtyInstallments` | 0 e 61 recusam; 1 e 60 passam; 0,59 em 60 recusa |
| `InstallmentPlanTest.aReplayRebuildsTheSamePlan` | igual passa, também com a primeira parcela liquidada; cada campo mudado, a natureza, o número de parcelas e uma parcela editada recusam |
| `TitleTest.dueTodayIsNotOverdueAndYesterdayIs` | hoje, não; ontem, sim; ontem liquidado ou cancelado, não |
| `ClassificationTest.whatTheTitleAlreadyCitesStaysAccepted` | editar mantendo parceiro e conta inativos passa; trocar para um inativo recusa |

- [x] **Passo 2:** implementar o domínio; `./gradlew :finance:titles:pitest -PmutationThreshold=90` verde.
- [x] **Passo 3:** testes de banco, que falham:

| Teste | Confere |
|---|---|
| `TitlesTest.aPlanIsIssuedReadAndEdited` | 3 parcelas, a ficha com as irmãs, a edição de uma só |
| `TitlesTest.aLostAnswerIsRepeatedAfterASettlement` | lança 3, baixa o saldo da primeira direto no banco, reenvia: 200 com os mesmos ids, 3 títulos, um fato |
| `TitlesTest.theSameRequestWithOtherDataConflicts` | outro valor, e a mesma chave na outra natureza: 409 |
| `TitlesTest.aPartyOrAnAccountOfAnotherCompanyIsRefused` | as recusas de "ativo", sem dizer que existe em outra |
| `TitlesTest.anInactivePartyStaysReadableAndIsRefusedInANewTitle` | parceiro e conta do plano inativados depois do lançamento: os nomes continuam na lista e na ficha, e o título novo recusa |
| `TitlesTest.aTitleOfTheOtherKindDoesNotExist` | id de a receber em `/payables`: 404 em todas as rotas com `{id}` |
| `TitlesTest.whoOnlySeesReceivablesIsRefusedAtPayables` | 403 |
| `TitlesTest.theListFiltersAndTotals` | cada filtro; `count`, `amount` e `balance` com um cancelado no meio |
| `TitlesTest.thePagesCoverEveryTitleOnce` | 101 títulos no mesmo vencimento: 100 e 1, sem repetir |
| `TitlesTest.overdueFollowsTheDayOfTheCompany` | empresa em `Pacific/Kiritimati` e outra em `Pacific/Pago_Pago`: o mesmo vencimento, vencido só na primeira |
| `TitlesTest.cancellingTwiceEntersTheHistoryOnce` | mesma resposta, uma linha |
| `ValueJsonTest.aMonthTravelsAsYearAndMonth` | `YearMonth.of(2027, 1)` sai e entra como `"2027-01"` |
| `TitleRacesTest`, com `@Races` nas 6 rotas de comando | a mesma chave lança uma vez; duas edições da revisão 1, 200 e 409; cancelar correndo com editar deixa um dos dois, nunca os dois |

- [x] **Passo 4:** implementar. As parcelas entram com `batchUpdate`; a página busca os nomes com uma chamada a `Parties` e uma a `ChartAccounts`.
- [x] **Passo 5:** demonstração em `matriz`: a pagar `0501` 250,00 da Papelaria, vencimento 30/11/2026; `0502` 120,00, vencimento 01/12/2026; `0506` 400,00, vencimento 20/12/2026; `0508` cancelado. A receber, do Cliente Exemplo: `0503`, `0504` e `0505`, 100,00 em 3 de 30/11/2026; `0507` 800,00, vencimento 15/11/2026. `outra`: um de cada natureza. `filial`: só um a pagar, porque não tem cliente. O perfil "Consulta" ganha `payables.open` e `receivables.open`. Amostras: `0501` e `0503`.
- [x] **Passo 6:** ADR 0024: um título com natureza, dois módulos de permissão e dois controllers, em vez de dois contextos iguais; o parcelamento é a chave do pedido. Glossário: Título, A pagar, A receber, Parcela, Competência, Vencimento, Vencido, Cancelado. Mapa e cenários `titulos` e `titulos-em-corrida`.
- [x] **Passo 7:** `Fast`, `Integration` e `Portraits -Update` verdes. No retrato de 01/12/2026, `0501` está vencido e `0502` não. Commit: `Contas a pagar e a receber são o mesmo título, com natureza e parcelas`.

---

### Tarefa 7: títulos, liquidar e estornar

**Arquivos**
- Criar: em `finance/titles`, `domain/Settlement.kt`, `application/{SettlementCommands,SettlementRepository}.kt`, `adapters/persistence/JdbcSettlements.kt`; `V5__titles_create_settlement.sql`; `docs/adr/0025-liquidacao-e-caixa-na-mesma-transacao.md`.
- Alterar: `Title.kt`, `TitleViews.kt`, `Bodies.kt`, os dois controllers, `seed/demo/V7__demo_titles.sql`.
- Testes: `finance/titles/src/test/kotlin/finance/SettlementTest.kt`; em `finance/app`, `SettlementsTest.kt` e `SettlementRacesTest.kt`.

**Interfaces que consome:** `Cash.record`, `Cash.reverse` e `FinancialAccounts.summaries` (Tarefa 4); `Title` (Tarefa 6).

**Interfaces que produz**

```kotlin
enum class PaymentMethod(override val key: String) : Keyed { CASH("cash"), PIX("pix"), CARD("card"), BOLETO("boleto"), TRANSFER("transfer") }
class SettlementDraft { // of(...) confere os textos, a data e o desconto
    val date: LocalDate; val principal: Money; val interest: Money; val fine: Money; val discount: Money
    val account: FinancialAccountId; val method: PaymentMethod
    /** O que passa pelo caixa: principal + juros + multa − desconto. */
    val cash: Money
}
class Settlement { val id: UUID; val title: TitleId; val draft: SettlementDraft; val reversal: SettlementReversal?
    fun reverse(date: LocalDate, reason: String, today: LocalDate): SettlementReversal
    fun replays(title: TitleId, draft: SettlementDraft): Boolean }
data class SettlementReversal(val date: LocalDate, val reason: String)
// Title
fun settle(draft: SettlementDraft): Title      // baixa só o principal
fun restore(principal: Money): Title           // o estorno devolve o principal
val flow: Flow                                 // a receber entra, a pagar sai
```

O id da liquidação é o do movimento dela no caixa, e o do estorno, o do movimento de estorno.

| Regra | Recusa |
|---|---|
| Principal maior que zero e até o saldo | 400 `Informe o principal de até <saldo>`, escrito por `Caps.amount` |
| Juros, multa e desconto de zero a `Caps.DOCUMENT` | 400 `Informe juros, multa e desconto com até duas casas decimais` |
| Desconto menor que principal + juros + multa | 400 `O desconto precisa ser menor que a soma do principal, dos juros e da multa` |
| Data de 2000 a hoje; meio conhecido | a do kernel; 400 `Meio de pagamento desconhecido` |
| Título cancelado | 409 `Este título foi cancelado` |
| Um estorno só, com motivo de 1 a 500 e data entre a da liquidação e hoje | 409 `Esta liquidação já foi estornada`; 400 `Informe o motivo com até 500 caracteres`; 400 `O estorno não pode ser anterior à liquidação` |
| Conta inativa, de outra empresa ou com saldo inicial depois da data | as da Tesouraria |

**Rotas:** `POST /{id}/settlements` e `POST /{id}/settlements/{settlement}/reversal`, nas duas naturezas, com `payables.settle` ou `receivables.settle`. As duas levam `requestId` e devolvem a ficha do título. Auditoria no título: `TITLE_SETTLE("titles.settle")`, "Liquidou título", e `TITLE_SETTLEMENT_REVERSE("titles.settlement.reverse")`, "Estornou liquidação", com o id da liquidação no detalhe.

**A ordem do comando de liquidar**, que é o centro da fase: trava a empresa; lê o título (404); reconhece o reenvio; `title.settle`; `cash.record`; grava a liquidação; baixa o saldo; audita; publica `TitlesChanged`. O caixa vem antes da liquidação por causa da chave estrangeira. Qualquer recusa, em qualquer ponto, desfaz tudo.

```sql
-- V5__titles_create_settlement.sql
create table title_settlement (
  company_id varchar(64) not null,
  -- O mesmo id do movimento no caixa: a chave estrangeira impede a liquidação sem ele.
  id uuid not null,
  title_id uuid not null,
  settled_on date not null,
  principal decimal(18, 2) not null,
  interest decimal(18, 2) not null,
  fine decimal(18, 2) not null,
  discount decimal(18, 2) not null,
  account_id uuid not null,
  method enum('cash', 'pix', 'card', 'boleto', 'transfer') not null,
  request_id uuid not null,
  recorded_at datetime(6) not null default utc_timestamp(6),
  primary key (company_id, id),
  unique key uq_title_settlement_company_id_request_id (company_id, request_id),
  key ix_title_settlement_company_id_settled_on (company_id, settled_on),
  constraint fk_title_settlement_id foreign key (company_id, id) references cash_movement (company_id, id),
  constraint fk_title_settlement_title_id foreign key (company_id, title_id) references title (company_id, id),
  constraint fk_title_settlement_account_id foreign key (company_id, account_id) references financial_account (company_id, id),
  constraint ck_title_settlement_principal check (principal > 0),
  constraint ck_title_settlement_extras check (interest >= 0 and fine >= 0 and discount >= 0),
  constraint ck_title_settlement_discount check (discount < principal + interest + fine)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;

create table title_settlement_reversal (
  company_id varchar(64) not null,
  id uuid not null,
  settlement_id uuid not null,
  reversed_on date not null,
  reason varchar(500) not null,
  request_id uuid not null,
  recorded_at datetime(6) not null default utc_timestamp(6),
  primary key (company_id, id),
  unique key uq_title_settlement_reversal_company_id_settlement_id (company_id, settlement_id),
  unique key uq_title_settlement_reversal_company_id_request_id (company_id, request_id),
  key ix_title_settlement_reversal_company_id_reversed_on (company_id, reversed_on),
  constraint fk_title_settlement_reversal_id foreign key (company_id, id) references cash_movement (company_id, id),
  constraint fk_title_settlement_reversal_settlement_id foreign key (company_id, settlement_id) references title_settlement (company_id, id)
) engine=InnoDB default charset=utf8mb4 collate=utf8mb4_nopad_bin;
```

E os quatro gatilhos, com `A liquidação só aceita inclusão`. A baixa tem teto no próprio comando, e o estorno também:

```kotlin
db.update("update title set balance=balance-? where company_id=? and id=? and balance>=?", …) == 1
db.update("update title set balance=balance+? where company_id=? and id=? and balance+?<=amount", …) == 1
```

- [x] **Passo 1:** testes unitários, que falham, um por linha da tabela e mais `SettlementTest.theWholeCycle`: 100,00; liquida 40,00: em aberto, saldo 60,00; liquida 60,00 com juros 2,00, multa 1,00 e desconto 3,00: caixa 60,00, liquidado; estorna a segunda: em aberto, saldo 60,00. E `SettlementTest.aReplayComparesEveryField`, um campo por vez.
- [x] **Passo 2:** implementar o domínio; mutação de `titles` em 90%.
- [x] **Passo 3:** testes de banco, que falham:

| Teste | Confere |
|---|---|
| `SettlementsTest.aPayableLeavesTheCashAndAReceivableEnters` | o extrato da conta, com o sinal e a descrição do título |
| `SettlementsTest.aRefusalOfTheTreasuryLeavesNothingBehind` | conta inativa, de outra empresa e data anterior ao inicial: título em aberto com o saldo inteiro, nenhum movimento, nenhuma liquidação, nenhuma linha no histórico, nenhum fato |
| `SettlementsTest.theReversalReopensTheTitleAndReturnsTheCash` | saldo do título e da conta como antes; o extrato tem as duas linhas |
| `SettlementsTest.aRepeatedSettlementCountsOnce` | mesma chave: uma liquidação, um movimento e o mesmo corpo; em outro título: 409 |
| `SettlementsTest.aSettledTitleKeepsItsAmountAndIsNotCancelled` | as duas recusas da Tarefa 6, agora com liquidação de verdade |
| `SettlementsTest.theLedgersRefuseUpdateAndDelete` | as duas tabelas, com as duas contas do banco |
| `SettlementsTest.theBooksAgree` | depois de liquidar e estornar em títulos das duas naturezas: soma dos movimentos = soma das liquidações − estornos, com o sinal; `amount − balance` = principal de pé, em cada título |
| `SettlementRacesTest`, com `@Races` nas 4 rotas | duas de 60,00 em 100,00: 200 e 400, saldo 40,00; a mesma chave, uma vez; liquidar correndo com cancelar: um vence; dois estornos: 200 e 409 |

- [x] **Passo 4:** implementar. Conferir que `debitsHaveACeiling` lê a baixa: tirar o `balance>=?` reprova.
- [x] **Passo 5:** demonstração: `0506` com 150,00 liquidados em 20/11/2026 pela conta `0401` (`0521`); `0507` liquidado inteiro em 16/11/2026 (`0522`), os dois com o movimento de mesmo id. Amostras: liquidar `0501` e `0503` em `2026-11-30`; estornar `0521` e `0522` em `2026-11-28`.
- [x] **Passo 6:** ADR 0025: chamada direta, e não evento; uma transação; o id em comum. Glossário: Liquidação, Principal, Juros, Multa (`fine`), Desconto, Meio de pagamento, Estorno. Mapa e cenários `liquidacao`, `liquidacao-em-corrida` e `livros-que-batem`.
- [x] **Passo 7:** `Fast`, `Integration` e `Portraits -Update` verdes. Commit: `A liquidação baixa o título e movimenta o caixa na mesma gravação`.

---

### Tarefa 8: o que os títulos pedem das peças comuns

**Arquivos**
- Alterar: `frontend/packages/shared/src/ui/{entryValues.ts,EntryInput.tsx,EntryForm.tsx}`; `shared/src/format/dates.ts`; `frontend/packages/parties/src/index.ts`.
- Criar: `frontend/packages/shared/src/domain/installments.ts`; `frontend/packages/parties/src/ui/usePartyOptions.ts`.
- Testes: `entry-form.test.tsx`, `parties.test.tsx`; `frontend/tests/domain-installments.test.ts`.

**Interfaces que produz**

```ts
// EntryField
kind?: "text" | "integer" | "money" | "date" | "month";            // month: "aaaa-MM", texto no contrato
/** Com `options`: uma busca acima da lista, que muda as opções no servidor. */
search?: { label: string; value: string; change: (text: string) => void; hint?: string };
// EntryForm
/** O que os valores digitados até agora dão, abaixo dos campos. */
preview?: (raw: Raw) => ReactNode;
// @finance/shared/domain/installments: a conta do servidor, para a prévia. null: ainda não dá para calcular
export function installmentPreview(total: string, parts: number, first: string): { dueDate: string; amount: string }[] | null;
// @finance/shared/format/dates
export function formatMonth(month: string): string;                // "2027-01" → "01/2027"
// @finance/parties
/** Até 100 parceiros ativos de cada papel, juntos e sem repetir, em ordem alfabética. */
export function usePartyOptions(roles: readonly [PartyRole, PartyRole?], search: string): { options: { value: string; label: string }[] | null; more: boolean; failed: boolean; reload: () => void };
```

- [x] **Passo 1: o mês.** Testes que falham: `o mês vai no formato do contrato`; `num navegador sem campo de mês, o texto fora do formato diz como escrever`: com o tipo tratado como `text`, `1/2027` mostra `Competência: informe o mês como 2027-01.` no campo, com foco, e nada é enviado. Implementar com `type="month"` e `pattern="[0-9]{4}-[0-9]{2}"`; a recusa sai de `patternMismatch` em `boundsRefusal`.
- [x] **Passo 2: a busca.** Testes que falham: `a opção escolhida continua na lista, com o nome, quando a busca muda as opções`; `Enter na busca não envia o formulário`; `a busca não vai no envio`. O campo da busca não tem `name`, e o `EntrySelect` guarda a escolhida.
- [x] **Passo 3: a prévia.** Testes que falham: `a prévia acompanha o que se digita`; `com o envio pendente, a prévia é a do que foi enviado`.
- [x] **Passo 4: as parcelas.** `domain-installments.test.ts`, com os casos do `InstallmentPlanTest`: 100,00 em 3 de 31/01/2027; 0,59 em 60 dá `null`; 1 parcela; 31/08 em 2 dá 30/09; 29/02/2028 em 13 termina em 28/02/2029. A conta é em centavos `bigint`, por `minorUnits`.
- [x] **Passo 5:** `usePartyOptions`, com testes: um e dois papéis, o parceiro com os dois aparece uma vez, `more` com página seguinte em qualquer leitura, sem `parties.open` não lê nada.
- [x] **Passo 6:** portões do front verdes, com a mutação de `shared` e `parties`. Um commit por passo.

---

### Tarefa 9: títulos, telas

**Arquivos**
- Criar: `frontend/packages/titles/src/{index.ts,queries.ts,commands.ts}`, `domain/{title,settlement}.ts`, `ui/{TitlesScreen,TitleList,TitleFilters,TitleRecord,TitleForm,SettlementForm,SettlementHistory,ReversalForm,CancellationForm}.tsx`; `frontend/tests/{titles.test.tsx,domain-titles.test.ts}`; `frontend/e2e/titles.spec.ts`.
- Alterar: o mesmo que a Tarefa 3.

**Interfaces que produz**

```ts
| { page: "payables" | "receivables"; titleId?: string; form?: "title" | "settlement" | "cancellation" | "reversal"; settlementId?: string }
```

"Contas a pagar" e "Contas a receber" são o mesmo `TitlesScreen kind`, com os textos num `Record<TitleKind, …>` em `domain/title.ts`. A lista abre em "Em aberto"; "Vencidos" é uma opção do mesmo filtro e manda `status=open&overdue=true`. "Limpar filtros" volta a "Em aberto".

- [x] **Passo 1:** testes que falham, nas duas naturezas onde muda o texto:
  - lista: `abre nos títulos em aberto, com os totais do filtro`; `o vencido é dito por texto, e não só pela cor`; `os filtros vão ao servidor e continuam quando se volta da ficha`; os três estados sem dados;
  - lançar: `a prévia mostra cada parcela com a data e o valor`; `a pagar aceita sem parceiro, e a receber exige um cliente`; `quem não está entre os primeiros 100 é achado pela busca`; `sem consultar Parceiros ou o Plano de contas, a tela diz o que pedir ao administrador`; cada recusa no campo dela; `dois cliques lançam uma vez`; `a resposta perdida se confirma no reenvio, também depois de sair e voltar`;
  - ficha: `mostra as parcelas irmãs e leva a cada uma`; `o valor não se edita com liquidação de pé, e a tela diz por quê`; `a conta e o parceiro inativos continuam escolhidos na edição`; `cancelar pede o motivo e diz o efeito`;
  - liquidar: `o principal começa com o saldo, e a prévia mostra o que passa pelo caixa`; `a data anterior ao saldo inicial da conta é recusada no campo da data`; `quem não liquida não vê os botões`; `estornar pede data e motivo`; `a liquidação estornada continua no histórico, marcada`.
- [x] **Passo 2:** implementar. O texto da falta de permissão: `Para lançar, você precisa consultar também Parceiros e o Plano de contas. Fale com o administrador.`, só com o que falta; ao liquidar, o mesmo com a Tesouraria.
- [x] **Passo 3:** jornada `titles.spec.ts`: lança 100,00 em 3 vezes, confere as parcelas com a prévia, liquida 20,00 da primeira, confere a conta na Tesouraria, estorna, confere de novo, cancela a terceira; a conta "consulta" vê e não grava. As telas em `page-spacing.spec.ts`. Conferência visual como na Tarefa 3, com 100 títulos.
- [x] **Passo 4:** portões do front, `E2E` e `Portraits -Update` verdes. Commit: `A tela lança, parcela, liquida e estorna títulos`.

---

### Tarefa 10: operação, provas negativas e fechamento

**Arquivos:** criar `frontend/operations/titles.spec.ts` e `docs/qa/fase-1-sabotagens.md`; alterar `scripts/acceptance.py`, `docs/plano-mestre.md`, `docs/glossario.md`.

- [x] **Passo 1:** `titles.spec.ts`, no molde de `parties.spec.ts`: 5.000 movimentos na base; liquidações simultâneas com leitura da lista, do extrato e dos saldos (p95 até 2.000 ms); a API derrubada no meio; os pedidos sem resposta reenviados; o banco refeito com a cópia. No fim, pela API: nenhuma liquidação confirmada se perdeu nem dobrou, o saldo de cada conta é o inicial mais o caixa das liquidações de pé, e `amount − balance` é o principal de pé em cada título.
- [x] **Passo 2:** `./scripts/verify.ps1 -Stage Operations` verde, com os tempos anotados no PR. Se os saldos passarem do teto, parar e levar ao dono o fechamento mensal.
- [x] **Passo 3:** as sabotagens, uma por vez, numa cópia descartável, com quem reprovou e a mensagem:

| Sabotagem | Quem deve reprovar |
|---|---|
| Tirar a trava da empresa ao liquidar | `SettlementRacesTest` |
| `Cash` com `REQUIRES_NEW` | `PortContractTest`, `SettlementsTest.aRefusalOfTheTreasuryLeavesNothingBehind` |
| Capturar a recusa da Tesouraria e seguir | `SettlementsTest` |
| Apagar um gatilho de só inclusão | `LedgerTest` |
| `<` por `<=` em `isOverdue` | `TitleTest` e a mutação |
| Somar os juros ao principal na baixa | `SettlementTest`, `SettlementsTest.theBooksAgree` |
| Tirar `balance>=?` da baixa, também com o SQL partido por `+` | `debitsHaveACeiling` |
| Ler `cash_movement` em Títulos | `onlyTheOwnerQueriesItsTables` |
| Gravar "vencido" numa coluna | `overdueIsDerived` |
| Uma leitura de saldo por conta | `noQueryPerRow` |
| Trocar o cursor de `title` pela comparação de linha | conferir: se `readsUseAKey` não pegar, vira regra nova com caso no `HarnessSelfTest` |

A que escapar ganha regra ou teste neste PR, e entra na segunda tabela do documento, como na fundação.

- [x] **Passo 4:** revisão do conjunto por quem não escreveu, com atenção à ordem do comando de liquidar e às recusas que atravessam contextos. Correções no mesmo PR.
- [x] **Passo 5:** `python -m graphify update .`; `verify.ps1 -Stage All`; `inventory.py --update`; situação da fase no plano mestre. PR `Títulos a pagar e a receber` (Tarefas 6 a 10), tudo verde, merge.

## Fim da fase

- [x] Lançar, parcelar, liquidar em parte, estornar e conferir o saldo funciona na tela, e todo comando tem teste de corrida.
- [x] Os livros batem depois da queda e da restauração (Tarefa 10).
- [x] Os portões da seção 4 do plano mestre estão verdes: a `master` só recebe o PR da fase com a "Verificação final" aprovada.
- [x] O [plano da fase 2](plano-fase-2.md) foi revisto contra o código que ficou.
