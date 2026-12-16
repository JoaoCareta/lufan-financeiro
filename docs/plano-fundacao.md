# Fundação do Lufan Financeiro: plano de implementação

> **Para quem executa:** use superpowers:subagent-driven-development ou superpowers:executing-plans, tarefa por tarefa. Os passos usam caixas (`- [ ]`) para acompanhar.

**Objetivo:** construir do zero, num repositório Git próprio, o Financeiro em Kotlin, TypeScript e MariaDB, com login, acessos e Parceiros, sob os mesmos portões de qualidade do ERP Industrial. Ele roda sozinho na sua máquina e no CI.

**Resultado final:** o projeto no GitHub, em `JoaoCareta/lufan-financeiro` (público), na `master`, com o CI verde. Criar o repositório, commitar, enviar, abrir PR e fazer merge com tudo verde fazem parte do trabalho e não pedem nova autorização.

**Fora deste plano:** publicar e ligar ao ERP. Isso vem depois, em plano próprio. Nenhuma tarefa daqui depende da hospedagem ou muda o ERP.

**Arquitetura:** monólito modular em Kotlin e React, em repositório novo. A parte técnica que o ERP já provou (kernel, segurança, harness, CI) é copiada uma vez e adaptada; as regras financeiras são escritas do zero. Um módulo Gradle e um pacote npm por contexto. O login é um Keycloak próprio do ambiente.

**Tecnologias:** as versões do ERP, sem mudança: Kotlin 2.3.20, Spring Boot 4.0.10, MariaDB 11.8.10, Keycloak 26.6.1, React 19.2.4, TypeScript 5.9.3, Node 24.12, JDK 25 (alvo 21).

**Especificação:** [plano-mestre.md](plano-mestre.md). Leia antes. Os nomes trocados estão na seção 3.2 dela.

## Situação em 16/12/2026

**A construção para na fundação**, por decisão do dono. As fases 1 e 2 não começam sem um novo pedido; os planos delas estão escritos como rascunho ([fase 1](plano-fase-1.md), [fase 2](plano-fase-2.md)).

"Feita" quer dizer revista por quem não a escreveu e com os portões verdes.

| Tarefa | Estado | O que falta |
|---|---|---|
| 1 e 1b. Repositório e CI | feitas | — |
| 2 a 8. Kernel, acesso, harness e ambiente local | feitas | — |
| 9. Front | telas, jornadas e retratos escritos, revistos e corrigidos | conferir a última correção |
| 10. Parceiros | back-end escrito, revisto e junto das regras e dos documentos | conferir a correção da junção; telas e jornada |
| 11. Regras novas do harness | escritas, revistas e junto do back-end de Parceiros | conferir a correção da junção |
| 12. CI, Sonar e documentação | documentação escrita, revista e junto do código; catálogo, mapa de comportamento, Sonar e teste de operação ligados no CI e no `verify.ps1` | conferir a correção da junção e a ligação no CI; o Sonar, que o dono liga |
| 13. Provas negativas e PR | não começou | tudo |

Nada está na `master` ainda: o PR nº 1 segue em rascunho até a Tarefa 13.

### O que mudou durante a execução

- As Tarefas 9, 10 e 12 foram divididas, para correr em paralelo: telas e jornadas; back-end e telas de Parceiros; documentação e ligação no CI.
- `parties.write` exige `parties.data.contacts`: quem não vê os contatos não grava, porque os apagaria. A conta de demonstração "cadastro sem contatos" virou "consulta sem contatos".
- Toda empresa mantém ao menos um administrador, e um administrador não muda o login, o e-mail, a senha nem o papel de outro.
- A negativa de acesso é gravada na borda da rota, depois da transação do comando, para cada pedido usar uma conexão só.
- A empresa escolhida vale por aba do navegador.
- O dono e o crescimento de cada tabela são descobertos, sem lista para editar (Tarefa 10, passo 8).
- A regra do lançamento só de inclusão confere o banco migrado, e não o texto das migrações. A do vocabulário, no front, é do ESLint.
- O Sonar só entra no CI quando o dono importar o repositório no SonarCloud e criar a variável `SONAR_ENABLED`.
- Dar a uma pessoa que já existe acesso a outra empresa do grupo ficou fora da fundação.

## Restrições globais

- Origem da base: ERP em `D:\Documentos\Lufan\ERP Industrial`, commit **`7d33acc5`**, lido só por `git archive` e `git show`. **Nunca alterar esse repositório.**
- `legado/` e os documentos de apoio (`docs/erp/`, `docs/mapeamento/`) nunca entram no git: o repositório é público.
- Código em inglês; telas, mensagens, documentos e commits em português. Commit em uma frase no presente, sem prefixo.
- Nenhuma supressão de lint: nada de `@Suppress`, `NOSONAR`, `eslint-disable`, `!!`. As do kernel do ERP (`NOTHING_TO_INLINE`) são aviso do compilador e ficam.
- Regra que atrapalha muda por ADR, nunca por exceção.
- Arquivo Kotlin e módulo `-api` até 250 linhas; arquivo do front até 200.
- Cobertura mínima de 90% de linhas e desvios por módulo; mutação do domínio, 90%.
- Teste primeiro: ele falha pelo motivo esperado antes do código.
- Comandos no PowerShell 7, na raiz `D:\Documentos\Lufan\Lufan Financeiro`.
- Nada vai para produção neste plano.

## Pontos de atenção

Casos que a especificação implica e que costumam escapar. Cada um tem teste na tarefa indicada.

1. CNPJ com letras, digitado com pontuação e minúsculas, é aceito e gravado sem pontuação (Tarefa 10).
2. O Keycloak pode estar em outro endereço: o login usa o `authUrl` do cliente, não o endereço aberto (Tarefas 6 e 9).
3. Pessoa desligada no Financeiro perde o acesso, mesmo com a tela aberta (Tarefa 7).
4. Endereço antigo do legado, como `/lancamentos`, abre o sistema novo, sem erro 404 (Tarefa 9).
5. Dois cliques em "Salvar" criam um parceiro só (Tarefa 10).

## Estrutura

```
build-logic/  gradle/  tools/mutation-filter/
platform/  kernel  persistence  web  access-api  access
finance/   app  parties-api  parties
frontend/packages/  shared  access  parties  app
infra/  scripts/  docs/  .github/workflows/
```

---

### Tarefa 1: repositório protegido

**Arquivos:** criar `.gitignore`, `.gitattributes`, `.editorconfig`, `README.md`, `scripts/test_repository.py`.

**Repositório:** `JoaoCareta/lufan-financeiro`, público. Se não existir, criar com `gh repo create JoaoCareta/lufan-financeiro --public`.

- [x] **Passo 1:** escrever `scripts/test_repository.py`:

```python
"""O legado e os segredos nunca entram no repositório."""
import subprocess
import unittest


def git(*args):
    return subprocess.run(["git", *args], capture_output=True, text=True, check=False)


class Repository(unittest.TestCase):
    def test_legacy_is_ignored(self):
        self.assertEqual(git("check-ignore", "-q", "legado/public_html/.env").returncode, 0)

    def test_nothing_private_is_tracked(self):
        tracked = git("ls-files").stdout.splitlines()
        private = [f for f in tracked if f.startswith("legado/") or f.rsplit("/", 1)[-1].startswith(".env")]
        self.assertEqual(private, [])


if __name__ == "__main__":
    unittest.main()
```

- [x] **Passo 2:** `git init -b master`; `python scripts/test_repository.py`. Esperado: `test_legacy_is_ignored` falha.
- [x] **Passo 3:** copiar `.gitignore`, `.gitattributes` e `.editorconfig` do ERP; trocar `.erp-local` por `.finance-local`; acrescentar `/legado/`, `.env*` e `/.worktrees/`.
- [x] **Passo 4:** rodar o teste de novo. Esperado: 2 testes OK.
- [x] **Passo 5:** `git add` só de `.gitignore`, `.gitattributes`, `.editorconfig`, `README.md`, `docs` e `scripts`. Conferir em `git status --short` que `legado/` não aparece. Commit: `Repositório do Lufan Financeiro com o plano`.
- [x] **Passo 6:** ligar o remoto, enviar a `master` e criar a branch `feature/fundacao`. As Tarefas 2 a 13 acontecem nela, com envio ao GitHub ao fim de cada tarefa, e viram **um PR**.

---

### Tarefa 1b: CI antes do código

O dono pediu o CI configurado antes de tudo. Ele nasce com o que já existe e cada tarefa liga o job do que entrega, no mesmo commit.

**Arquivos:** `.github/workflows/verify.yml`, `.github/gradle/central.gradle`, `.github/pull_request_template.md`.

- [x] **Passo 1:** `verify.yml` com os jobs `harness` (testes de `scripts/test_*.py` e Actions fixadas por SHA) e `verify` ("Verificação final"), que exige o sucesso de todos os outros.
- [x] **Passo 2:** abrir o PR da fundação em rascunho, para o CI rodar a cada envio.
- [x] **Passo 3:** proteger a `master` já: só por PR, com "Verificação final" obrigatória.
- [ ] **Passo 4:** as Tarefas 2 a 10 acrescentam os jobs do ERP conforme o alvo passa a existir: `backend-unit` (2), `backend-quality` (2 e 7), `integration` (8), `frontend-quality` e `frontend-unit` (9), `e2e`, `coverage` e `acceptance` (9 e 10). A Tarefa 12 fecha com `sonar`, mutação e revisão por IA.

---

### Tarefa 2: build e kernel

**Arquivos:**
- Copiar: `build-logic/`, `gradle/`, `gradlew*`, `tools/mutation-filter/`, `detekt.yml`, `detekt-layers.yml`, `platform/kernel/`.
- Criar: `settings.gradle.kts`, `platform/kernel/src/main/kotlin/finance/shared/kernel/DueDate.kt`, `docs/origem-da-base.md`.
- Testes: `KernelValuesTest`, `KernelInputsTest`, `FilteredQueryTest` (do ERP), `DueDateTest` e `MoneySplitTest` (novos), em `platform/kernel/src/test/kotlin/finance/`.

**Interfaces que produz:**

```kotlin
value class CompanyId(val value: String)          // era PlantId
interface CompanyEvent { val company: CompanyId } // era PlantEvent
operator fun Money.minus(other: Money): Money
fun Money.split(parts: Int): List<Money>
object DueDate {
    fun of(date: LocalDate): LocalDate                       // de BusinessDate.FIRST a BusinessDate.LAST_QUERY
    fun monthly(first: LocalDate, index: Int): LocalDate     // index 0 devolve first
}
```

- [x] **Passo 1:** extrair a base do commit fixo:

```powershell
git -C "D:/Documentos/Lufan/ERP Industrial" archive 7d33acc5 -o "$env:TEMP/erp-base.zip" build-logic gradle gradlew gradlew.bat tools detekt.yml detekt-layers.yml ruff.toml platform/kernel
Expand-Archive "$env:TEMP/erp-base.zip" . -Force
```

- [x] **Passo 2:** aplicar os nomes da seção 3.2. Os plugins viram `finance.kotlin`, `finance.spring` e `finance.app`; o binário, `lufan-financeiro`; os alvos do Pitest, `finance.*.domain.*` e `finance.shared.kernel.*`. `settings.gradle.kts` inclui só `:platform:kernel` e `:tools:mutation-filter`.
- [x] **Passo 3:** registrar em `docs/origem-da-base.md` o commit, a data, o que veio, o que saiu e como trazer uma correção (comparar o arquivo no ERP desde `7d33acc5` e aplicar à mão, com teste).
- [x] **Passo 4:** escrever os testes novos, com `@Tag("unit")`:

```kotlin
@Test fun leavesTheDifferenceInTheLastPart() =
    assertEquals(listOf("33.33", "33.33", "33.34"), Money.ofCents(10_000).split(3).map { it.toString() })

@Test fun refusesPartsBelowOneCent() {
    val error = assertThrows<DomainError.Invalid> { Money.ofCents(2).split(3) }
    assertEquals("O valor não alcança um centavo por parcela", error.message)
}

@Test fun monthlyKeepsTheEndOfTheMonth() = assertEquals(
    listOf("2027-01-31", "2027-02-28", "2027-03-31"),
    (0..2).map { DueDate.monthly(LocalDate.of(2027, 1, 31), it).toString() },
)

@Test fun acceptsAFutureDate() = assertEquals(LocalDate.of(2030, 5, 10), DueDate.of(LocalDate.of(2030, 5, 10)))
```

`split(0)` também recusa, com `Informe ao menos uma parcela`. Data fora da faixa: `Informe um vencimento entre 2000 e 2100`.

- [x] **Passo 5:** `./gradlew :platform:kernel:test -PtestSuite=unit`. Esperado: falha de compilação nos nomes novos.
- [x] **Passo 6:** implementar o que entra e retirar o que sai (seção 3.3), com os testes correspondentes. `monthly` soma os meses sempre a partir de `first`.
- [x] **Passo 7:** `./gradlew :platform:kernel:test -PtestSuite=unit ktlintCheck detekt` e `./gradlew :platform:kernel:pitest -PmutationThreshold=90`. Esperado: verde.
- [x] **Passo 8:** regravar os `gradle.lockfile` com `--write-locks`. Commit: `O kernel fala de empresa, parcela e vencimento`.

---

### Tarefa 3: persistência e web

**Arquivos:** copiar `platform/persistence/` e `platform/web/`; alterar `settings.gradle.kts`, `Security.kt`, `Web.kt`, `ValueJson.kt`.

**Interfaces que produz:** `SchemaModule(key, location, order, baseline)`, `Migrations`, `TrustedIssuers.jwks(issuer)`, `TenantAuthentication.forFinance(audience)`, `PUBLIC_ROUTES = listOf("/api/ready", "/api/tenant")`.

- [x] **Passo 1:** ajustar o teste da audiência: `forFinance(listOf("financeiro-api"))` é verdadeiro; `listOf("erp-api")`, lista vazia e `null` são falsos.
- [x] **Passo 2:** `./gradlew :platform:web:test -PtestSuite=unit`. Esperado: falha.
- [x] **Passo 3:** renomear e trocar a audiência; retirar `materialItem`, `materialQuantity` e, no `ValueJson`, `RouteStep`, `Quantity` e `Shown.Reach`, com os testes deles.
- [x] **Passo 4:** `./gradlew test -PtestSuite=unit ktlintCheck detekt`. Esperado: verde.
- [x] **Passo 5:** commit: `A API aceita só tokens emitidos para o Financeiro`.

---

### Tarefa 4: acesso, contrato e domínio

**Arquivos:** copiar `platform/access-api/` e `platform/access/src/*/kotlin/**/domain`, com `AuthorityTest`, `PermissionRulesTest`, `AdministrationRulesTest` e `TenantLoginsTest`. Apagar `PlantSectors.kt`; levar `PersonScopes` para `Authorization.kt` só se sobrar uso.

**Interfaces que produz:**

```kotlin
enum class Permission(override val key: String) : Keyed {
    PARTIES_OPEN("parties.open"), PARTIES_WRITE("parties.write"), PARTIES_CONTACTS("parties.data.contacts"),
    ADMIN_OPEN("admin.open");
    val module: String
}
enum class CompanyModule(override val key: String) : Keyed { ADMINISTRATION("administration"), PARTIES("parties") }
annotation class RequiresAction(vararg val actions: Permission)
annotation class CompanyRoutes(val module: CompanyModule)
annotation class ScopedProjection
data class CompanyAccess(val company: CompanyId, val group: GroupId, val actor: Actor, val actorName: String)
class RecordScope(val group: GroupId, val granted: Boolean, private val fieldPermission: (String) -> Boolean) {
    fun allowsField(field: Permission): Boolean
}
interface Authorizer {
    fun require(actor: Actor, action: Permission, company: CompanyId): CompanyAccess
    fun scope(actor: Actor, action: Permission, company: CompanyId): RecordScope           // nega e audita
    fun availableScope(actor: Actor, action: Permission, company: CompanyId): RecordScope  // pode vir sem concessão
}
fun interface CompanyLock { fun lock(company: CompanyId) }
interface CompanyDirectory { fun timeZone(company: CompanyId): ZoneId; fun today(company: CompanyId): LocalDate }

data class PersonRule(val key: String, val decision: Decision)
data class Authority(
    val accountId: UUID, val group: GroupId, val administrator: Boolean,
    val personal: List<PersonRule>, val profile: Set<String>,
)
```

`PARTIES_CONTACTS` protege CPF/CNPJ, e-mail, telefone e endereço. `AuditedOperation` fica com `PARTY_DEACTIVATE("parties.deactivate")`. `Correction` e `CorrectionAudit` saem.

- [x] **Passo 1:** reescrever `AuthorityTest` com estes casos: administrador alcança tudo; ninguém mais alcança `admin.open`, nem com regra pessoal; a regra pessoal vence o perfil, para permitir e para negar; `parties.write` sem `parties.open` não vale; `parties.data.contacts` sem `parties.open` não aparece; chave desconhecida não concede nada.
- [x] **Passo 2:** `./gradlew :platform:access:test -PtestSuite=unit`. Esperado: falha.
- [x] **Passo 3:** implementar. Retirar setor, equipe, conta legada, `canonical`, `legacy`, `.unit` e `groupWideOnly`. O catálogo tem o módulo "Parceiros", com "Consultar", "Cadastrar e alterar" e o campo "Documentos e contatos".
- [x] **Passo 4:** testes unitários, `ktlintCheck`, `detekt` e `:platform:access:pitest -PmutationThreshold=90`. Esperado: verde.
- [x] **Passo 5:** commit: `O acesso vale por empresa, com perfil e regra pessoal`.

---

### Tarefa 5: acesso, banco, serviços e rotas

**Arquivos:**
- Criar em `platform/access/src/main/resources/db/platform/`: `V1__platform_tables.sql`, `V2__platform_views.sql`, `V3__platform_triggers.sql`.
- Copiar e adaptar `application/` e `adapters/`, menos `JdbcTeams`, `JdbcPlantSectors` e `TeamAdministrationService`, com `DirectoryIdentityTest` e `UnitProjectionGuardTest` (vira `CompanyProjectionGuardTest`).

**Interfaces que produz:** rotas sob `/api/companies/{company}/administration`: `GET` raiz, `GET /history`, `GET|POST /people`, `GET|PUT|DELETE /people/{id}`, `POST /profiles`, `PUT|DELETE /profiles/{id}`; e `GET /api/me/context`, `GET /api/ready`, `GET /api/ready/detail`.

- [x] **Passo 1:** escrever a V1 com as 10 tabelas da seção 3.4 do plano mestre, no estilo do ADR 0011 do ERP (InnoDB, `utf8mb4_nopad_bin`, nomes explícitos `fk_`, `ix_`, `uq_`, `ck_`). Diferenças em relação ao ERP:
  - `company(id, group_id, name, time_zone not null default 'America/Sao_Paulo')`;
  - `person_rule` sem setor, única por `(company_id, account_id, permission_key)`;
  - `removed_record.kind` só com `account` e `profile`.
- [x] **Passo 2:** V2 com `account_display`; V3 com os gatilhos de inclusão apenas em `access_audit` e `removed_record`, e o da empresa em `access_profile_right`.
- [x] **Passo 3:** adaptar serviços, repositórios e controllers às interfaces da Tarefa 4. Todo comando trava antes de ler e termina em `AdministrationGate.done`.
- [x] **Passo 4:** `./gradlew :platform:access:test -PtestSuite=unit ktlintCheck detekt`. Esperado: verde. Os testes com banco rodam a partir da Tarefa 8.
- [x] **Passo 5:** commit: `As tabelas e as rotas de acesso nascem sem setores nem equipes`.

---

### Tarefa 6: endereço do login

**Arquivos:** `Tenants.kt`, `TenantLoginQuery.kt`, `TenantController.kt` e `TenantLoginsTest`.

**Interfaces que produz:**

```kotlin
data class TenantLogin(val name: String, val realm: String, val authUrl: String, val clientId: String = "financeiro-web")
fun authUrlOf(issuer: String, realm: String): String
```

- [x] **Passo 1:** testes unitários:
  - `authUrlOf("https://login.exemplo.com/auth/realms/demonstracao", "demonstracao")` devolve `https://login.exemplo.com/auth`;
  - emissor que não termina em `/realms/<realm>` falha com `Emissor fora do padrão do realm`.
- [x] **Passo 2:** `./gradlew :platform:access:test -PtestSuite=unit`. Esperado: falha.
- [x] **Passo 3:** implementar. `/api/tenant` devolve `name`, `realm`, `authUrl` e `clientId`.
- [x] **Passo 4:** rodar de novo, com `ktlintCheck` e `detekt`. Esperado: verde.
- [x] **Passo 5:** commit: `A tela pergunta à API onde fica o login`.

---

### Tarefa 7: montagem e testes do harness

**Arquivos:**
- Criar: `finance/app/` com `Application.kt`, `FinanceSchema.kt` e `application.properties`.
- Copiar de `erp/app/src/test/kotlin/erp/`: `harness/`, `portrait/`, `BoundariesTest`, `TableOwnershipTest`, `MigrationLayoutTest`, `PermissionKeysTest`, `PortContractTest`, `DomainJsonContractTest`, `ContractTest`, `ResponseContractTest`, `FactDiscipline`, `FoundationRulesTest`, `QueryLimitsTest`, `ServerCollationTest`, `RecentUpgradeTest`, `ErpSchemaTest` (vira `FinanceSchemaTest`), `AccessDecisionsTest`, `AccessSchemaTest`, `AuditTrailTest`, `TenantIsolationTest`, `TestTenants`, `UserAdministrationTest`, `CommandRacesTest`, `UnitFieldProjectionTest` (vira `CompanyFieldProjectionTest`) e as classes `*Fixture`.
- Não copiar: os outros testes de `erp/app`, inclusive `CutoverTest`.

- [x] **Passo 1:** copiar e renomear. Nas listas fixas (seção 3.6 do plano mestre), o contexto conhecido é `access`; `parties` entra na Tarefa 10.
- [x] **Passo 2:** mover os exemplos errados de `erp.stock` e `erp.costs` para o contexto `access`. Em `HarnessSelfTest`, toda regra mantém seu caso errado.
- [x] **Passo 3:** dos testes com banco, manter só os cenários de acesso, login, isolamento e auditoria. `CompanyFieldProjectionTest` fica com o mecanismo e ganha os campos de Parceiros na Tarefa 10. Em `CommandRacesTest`, ficam os 6 comandos da administração. Em `UserAdministrationTest`, conferir que a pessoa desligada recebe recusa no pedido seguinte, com um token ainda válido.
- [x] **Passo 4:** `FinanceSchema` registra `finance` (`db/finance`, ordem 20) e, com `FINANCE_DEMO=true`, `demo` (`seed/demo`, ordem 30). Enquanto não houver `db/finance`, só a demonstração.
- [x] **Passo 5:** em `application.properties`, trocar os nomes; manter o limite de 30 s por consulta, 10 conexões e `READ_COMMITTED`.
- [x] **Passo 6:** `./gradlew ktlintCheck detekt test -PtestSuite=architecture` e depois `-PtestSuite=unit`. Esperado: verde, com os testes de `HarnessSelfTest` aprovados.
- [x] **Passo 7:** commit: `O harness do ERP confere o Financeiro`.

---

### Tarefa 8: ambiente local e estágios

**Arquivos:** copiar e adaptar `compose.yaml`, `infra/` (menos o tema `estacao`), `scripts/{common,setup,up,down,verify,upgrade}.ps1`, `scripts/*.py` do harness e os testes deles; criar `seed/demo/V1__demo.sql` e `infra/realm.json` (realm `demonstracao`).

Não copiar agora os scripts que só servem em produção; eles vêm no plano de publicação: `deploy_release`, `upload_release`, `public_release`, `pull_release`, `merged_release`, `configure_directory`, `check_directory`, `rotate_secrets`, `onboard_tenant`, `offboard_tenant`, com os testes, `infra/realm-template.json` e as unidades do systemd.

- [x] **Passo 1:** aplicar nomes e portas da seção 3.2. Projeto do Compose: `lufan-financeiro-dev`; o de verificação, `finance-check-<guid>`.
- [x] **Passo 2:** demonstração com 2 grupos, 3 empresas e estas contas: administrador, consulta, cadastro sem contatos, sem concessão e administrador do outro grupo.
- [x] **Passo 3:** `upgrade.ps1` sem o ramo do corte. Se a base não tem `platform/access/src/main/resources/db`, o ensaio usa `HEAD` como origem. Assim o primeiro PR percorre o mesmo caminho, sem pular a etapa.
- [x] **Passo 4:** `verify.ps1 -Stage All` passa a rodar também `detekt`, ruff e todos os `scripts/test_*.py`. Fica igual ao CI, menos o Sonar.
- [x] **Passo 5:** `advisories.py` reprova HIGH e CRITICAL. Criar `scripts/test_advisories.py` com um aviso HIGH que reprova e um MEDIUM que passa.
- [x] **Passo 6:** ajustar `CONTEXTS` em `coverage.py` e `behavior_map.py` e os cenários de `acceptance.py` para acesso e plataforma. O inventário passa a `docs/qa/testes.txt`.
- [x] **Passo 7:** `./scripts/setup.ps1`; `./scripts/verify.ps1 -Stage Integration`. Na primeira vez, gerar os retratos com `-Stage Portraits -Update` e **ler** o resultado antes de aceitar. Esperado: verde.
- [x] **Passo 8:** commit: `O ambiente local e os estágios de verificação sobem sozinhos`.

---

### Tarefa 9: front

**Arquivos:** copiar configurações de `frontend/`, `packages/{shared,access,app}` e os testes `access-layout`, `account-context`, `decimal-input`, `domain-access`, `domain-access-history`, `entry-form`, `lint-rules`, `package-graph`, `reload-tab`, `shared`, `tenant`, `ui`, `user-administration`, `support/`; e `e2e/{access,user-administration,history,portrait,page-spacing}.spec.ts`. De cada um, só os cenários de acesso.

**Interfaces que produz:** `Company`, `CompanySession`, `useCompanySession()`, `useApi()`, `usePermission(action)`; `Tenant = { name, realm, authUrl, clientId }`; `Route = { page: "parties"; partyId?: string } | { page: "access" }`.

- [x] **Passo 1:** testes primeiro:
  - `tenant.test.ts`: o `Keycloak` recebe `url` igual ao `authUrl` do cliente, e não `origin + "/auth"`;
  - `navigation.test.ts`: `/lancamentos`, `/login` e `/dashboard` abrem a primeira tela liberada;
  - `user-administration.test.tsx`: incluir pessoa pede nome, login, e-mail e senha provisória.
- [x] **Passo 2:** `npm test` em `frontend/`. Esperado: falha nesses casos.
- [x] **Passo 3:** implementar. Remover os componentes e módulos listados no plano mestre e os estilos que sobrarem. Marca: "Lufan Financeiro". Sem conta legada, `managed` e `useAllowed` deixam de existir.
- [x] **Passo 4:** em `infra/nginx.conf`, CSP ativa: `default-src 'self'; connect-src 'self' <origem do authUrl>; frame-ancestors 'none'; object-src 'none'; base-uri 'none'`. No Compose, a origem é a do próprio ambiente.
- [x] **Passo 5:** `docs/openapi.json` só com as rotas existentes; `npm run api:types`.
- [ ] **Passo 6:** `npm run lint`, `npm run typecheck`, `npm test`, `npm run mutation` e `./scripts/verify.ps1 -Stage E2E`. Esperado: verde. Olhar as telas no navegador, em 1280 px e em 375 px.
- [x] **Passo 7:** commit: `A tela entra pelo login do cliente e administra pessoas e perfis`.

---

### Tarefa 10: Parceiros, o primeiro módulo completo

**Arquivos:** criar `finance/parties-api/`, `finance/parties/`, `finance/app/src/main/resources/db/finance/V1__parties_create_party.sql`, `frontend/packages/parties/`, `docs/comportamento/parceiros.md`; alterar `settings.gradle.kts`, `finance/app/build.gradle.kts`, o menu e as listas fixas do harness.

**Interfaces que produz:**

```kotlin
// parties-api
@JvmInline value class PartyId(val value: UUID)
enum class PartyRole(override val key: String) : Keyed { CUSTOMER("customer"), SUPPLIER("supplier"), EMPLOYEE("employee") }
data class PartySummary(val id: PartyId, val name: String, val roles: Set<PartyRole>, val active: Boolean)
interface Parties { fun summaries(company: CompanyId, ids: Set<PartyId>): Map<PartyId, PartySummary> }
data class PartiesChanged(override val company: CompanyId) : CompanyEvent

// parties, domain
class TaxDocument private constructor(val text: String) { companion object { fun of(raw: String): TaxDocument } }
```

Rotas, sob `/api/companies/{company}/parties`: `GET` (paginada, com `search`, `role` e `active`), `POST`, `GET /{id}`, `PUT /{id}`. Não há exclusão: o parceiro é inativado.

Tabelas, donas de `parties`: `party(company_id, id, name, document, email, phone, address, active, revision, request_id)`, única por `(company_id, document)` e por `(company_id, request_id)`; `party_role(company_id, party_id, role)`.

- [x] **Passo 1:** testes do documento:

```kotlin
@Test fun acceptsTheAlphanumericCnpj() = assertEquals("12ABC34501DE35", TaxDocument.of("12.abc.345/01de-35").text)
@Test fun acceptsTheNumericCnpj() = assertEquals("11222333000181", TaxDocument.of("11.222.333/0001-81").text)
@Test fun acceptsTheCpf() = assertEquals("52998224725", TaxDocument.of("529.982.247-25").text)
@ParameterizedTest @ValueSource(strings = ["111.111.111-11", "529.982.247-26", "12.ABC.345/01DE-36", "123"])
fun refusesAnInvalidDocument(raw: String) =
    assertEquals("CPF ou CNPJ inválido", assertThrows<DomainError.Invalid> { TaxDocument.of(raw) }.message)
```

Dígito do CNPJ: módulo 11 sobre `código do caractere − 48`, com pesos de 2 a 9 da direita para a esquerda; resto 0 ou 1 dá 0. Conferir a regra vigente na Receita Federal e citar a fonte no ADR.

- [x] **Passo 2:** testes das regras: nome de 1 a 160 caracteres (`Informe um nome de até 160 caracteres`); ao menos um papel (`Escolha ao menos um papel`); documento opcional; documento repetido na empresa (`Já existe um parceiro com este documento`); revisão desatualizada (`Este cadastro mudou; recarregue antes de salvar`).
- [x] **Passo 3:** rodar, ver falhar e implementar o domínio.
- [x] **Passo 4:** migração, repositório, serviço e controller pela receita `docs/como-criar-feature.md`. Quem não tem `parties.data.contacts` recebe o parceiro sem documento, e-mail, telefone e endereço, e não pode gravar. Inativar grava a auditoria `parties.deactivate`.
- [x] **Passo 5:** testes de integração: fluxo completo; isolamento entre empresas e entre grupos; porta em `PortContractTest`; campos protegidos em `CompanyFieldProjectionTest`. Concorrência, com `@Races`: o mesmo `request_id` duas vezes cria um parceiro só; dois documentos iguais com pedidos diferentes, um entra e o outro recebe 409; dois `PUT` com a mesma revisão, um entra.
- [ ] **Passo 6:** front: lista com busca e filtro por papel, ficha de criar e editar, inativar e reativar. Teste de componente e jornada `e2e/parties.spec.ts`, com a conta sem contatos incluída.
- [ ] **Passo 7:** escrever `frontend/operations/parties.spec.ts`, no molde de `operations/shift.spec.ts` do ERP: carga de leituras e cadastros simultâneos, parada forçada da API, cópia e restauração do banco e conferência com `database_compare.py`.
- [x] **Passo 8:** acrescentar `parties` em `BoundariesTest`, `TableOwnershipTest` (donos e `bounded`), `CONTEXTS` dos dois scripts, `acceptance.py`, glossário e mapa de comportamento.
- [ ] **Passo 9:** `./scripts/verify.ps1 -Stage Portraits -Update`, revisar a diferença e rodar `Fast`, `Integration`, `E2E` e `Operations`. Esperado: verde.
- [ ] **Passo 10:** commit: `Parceiros reúne clientes, fornecedores e colaboradores`.

---

### Tarefa 11: regras novas do harness

**Arquivos:** `BoundariesTest.kt`, `TableOwnershipTest.kt`, `HarnessSelfTest.kt`, `AGENTS.md`.

- [x] **Passo 1:** em `HarnessSelfTest`, o caso errado de cada regra, que precisa ser acusado:

| Regra | Caso errado | Confere |
|---|---|---|
| `neutralVocabulary` | `val sector = "corte"`; `import erp.stock.Item` | nenhum identificador com `plant`, `sector`, `stock`, `kanban`, `workbook`, `machine` ou `production`, nem pacote `erp.`, em `src/main` e em `packages/*/src` |
| `readsNeverWrite` | `@GetMapping` que chama um serviço com `@Transactional` sem `readOnly` | todo caso de uso chamado por `GET` tem `readOnly = true`. A auditoria de acesso negado continua em transação própria, dentro do `Authorizer` |
| `ledgersAreAppendOnly` | tabela em `LEDGERS` sem o gatilho `<tabela>_append_only_delete` ou `_update` | os dois gatilhos existem. Começa com `access_audit` e `removed_record` |
| `overdueIsDerived` | `status enum('open','overdue')` | `overdue`, `late` e `vencido` fora de `db/` e de enums do domínio |

- [x] **Passo 2:** `./gradlew :finance:app:test -PtestSuite=architecture`. Esperado: falha, porque as regras não existem.
- [x] **Passo 3:** implementar as quatro, no mesmo formato das atuais: função no `companion object` que devolve a lista de violações.
- [x] **Passo 4:** rodar de novo. Esperado: verde, e o código atual sem violação.
- [x] **Passo 5:** descrever as quatro em `AGENTS.md`. Commit: `O harness barra consulta que grava, lançamento editável e vencido gravado`.

---

### Tarefa 12: CI, Sonar e documentação

**Depende do dono:** importar o repositório no SonarCloud (projeto `JoaoCareta_lufan-financeiro`, organização `web-tracker`).

**Arquivos:** `.github/workflows/{verify,mutation,ai-review}.yml`, `.github/pull_request_template.md`, `sonar-project.properties`, `AGENTS.md`, `CLAUDE.md`, `docs/{README,glossario,versoes,como-criar-feature}.md`, `docs/adr/`, `docs/comportamento/`.

- [ ] **Passo 1:** completar os workflows criados na Tarefa 1b, mantendo as Actions fixadas por SHA. Os jobs `merged-release` e `deploy` e os testes dos scripts de publicação ficam fora; entram no plano de publicação.
- [ ] **Passo 2:** ADRs, renumerados a partir de 0001:
  - herdados e reescritos: leitura por SQL; SPI no consumidor; autorização por empresa; identificadores tipados; visões publicadas; piso de mutação; dinheiro com duas casas; login por cliente; toda ação é atômica; migrações por módulo; módulos por contexto; harness confere o comportamento; campo digitado com duas casas; validação nativa é apoio;
  - novos: sistema separado do ERP; base copiada uma vez; lançamento só de inclusão e vencido calculado; CNPJ com letras.
- [ ] **Passo 3:** reescrever `AGENTS.md` com as regras que existem aqui, sem citar teste ou regra ausente. Trazer só os termos válidos do glossário.
- [ ] **Passo 4:** `python scripts/catalog.py` e `python scripts/behavior_map.py`. Esperado: verde. Gerar o grafo com `python -m graphify update .`.
- [ ] **Passo 5:** commit: `O CI do Financeiro exige os mesmos portões do ERP`.

---

### Tarefa 13: provas negativas e PR

Um portão só vale se reprovar. Cada sabotagem é feita numa cópia de trabalho descartável, nunca commitada na `feature/fundacao`.

- [ ] **Passo 1:** executar e registrar em `docs/qa/fundacao-sabotagens.md`:

| Sabotagem | Quem reprova |
|---|---|
| Rota sem autorização | `everyRouteDeclaresItsAuthorization` |
| `parties` lendo a tabela `account` | `onlyTheOwnerQueriesItsTables` |
| Retirar `company_id` do `where` da lista | `TenantIsolationTest` |
| Retirar a trava do comando de criar | teste de corrida |
| Consulta que grava | `readsNeverWrite` |
| Inverter uma condição do domínio | Pitest |
| Apagar um teste | `inventory.py` |
| Mudar um texto de tela | retrato das telas |
| Editar a V1 depois do merge | ensaio de atualização |

- [ ] **Passo 2:** `./scripts/verify.ps1` completo. Esperado: verde.
- [ ] **Passo 3:** abrir o PR `Fundação do Lufan Financeiro`. Esperado: todos os jobs verdes e **zero** issue no Sonar.
- [ ] **Passo 4:** proteger a `master`: só por PR, com "Verificação final" obrigatória. Com tudo verde, fazer o merge.

---

## Fim da fundação

- [ ] Os portões da seção 4 do plano mestre estão verdes na `master` do repositório novo.
- [ ] As sabotagens estão registradas, todas reprovadas.
- [ ] O sistema sobe na sua máquina com `./scripts/up.ps1`, com login, acessos e Parceiros.
- [ ] As regras "antes da fase 1" (seção 8 do plano mestre) estão confirmadas. Sem resposta do dono, vale a coluna "Proposta".
- [ ] O projeto está na `master` do GitHub.
- [x] O plano de tarefas da fase 1 (plano de contas, tesouraria e títulos) está escrito, como rascunho: [plano-fase-1.md](plano-fase-1.md).
