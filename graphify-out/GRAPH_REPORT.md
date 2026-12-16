# Graph Report - operacao  (2026-12-16)

## Corpus Check
- 380 files · ~161,568 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 29 file(s) not represented in the graph (top: .lockfile 10, (none) 6, .properties 3)

## Summary
- 4036 nodes · 9831 edges · 224 communities (136 shown, 88 thin omitted)
- Extraction: 95% EXTRACTED · 5% INFERRED · 0% AMBIGUOUS · INFERRED: 466 edges (avg confidence: 0.92)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `9e3f234b`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- HarnessSelfTest
- PartiesTest.kt
- PartyId
- AppShell.tsx
- AccessFixture.kt
- uuid
- CompanyId
- administration.ts
- Actor
- ensure
- UserAdministration.tsx
- EntryForm.tsx
- Permission
- frontend/package.json
- inventory.py
- http.ts
- AdminPerson
- BoundariesTest.kt
- AdminProfile
- shared.test.tsx
- SecurityTest.kt
- advisories.py
- coverage.py
- AdministrationJsonTest.kt
- PartyController.kt
- Keyed
- test_infrastructure.py
- PersonEditor.tsx
- steps
- behavior_map.py
- with
- AuthorizationServiceTest.kt
- portrait.spec.ts
- RepoFiles
- run
- modules.py
- FactDiscipline.kt
- BoundariesTest
- AdministrationController.kt
- adr/README.md
- ResponseContractTest.kt
- DomainJsonContractTest.kt
- Money
- QueryChecks.kt
- test_ai_review.py
- exports
- VocabularyTest.kt
- test_code_rules.py
- AccessWeb.kt
- Web.kt
- ValueJson.kt
- vitest
- json
- DirectoryIdentityTest
- ai_review.py
- QueryLog.kt
- Security.kt
- TenantIsolationTest.kt
- complexity
- MagicNumber
- O que veio e o que saiu
- CommandRacesTest.kt
- history.ts
- AGENTS.md
- CompanyFieldProjectionTest
- DirectoryFixture.kt
- Regras de negócio
- ContractTest.kt
- AdministrationRulesTest
- PersonAdministrationTest
- user-administration.test.tsx
- KeycloakDirectory
- TenantAddress
- PortContractTest
- TenantAuthenticationTest.kt
- Test
- PartyRacesTest.kt
- PlatformNullCheckFilter.java
- SchemaModule
- jobs
- DenialConnectionsTest.kt
- Scan
- ReadinessTest.kt
- AccessSchemaTest
- ModuleGraphTest
- PartyRepository
- stryker.config.json
- TenantRepository
- PermissionRulesTest
- Page
- TestInventoryTest
- compilerOptions
- reload-tab.test.tsx
- SpringHarnessTest.kt
- MoneySplitTest
- test_repository.py
- TestLogin.kt
- Estrutura
- 3. Tudo o que muda
- FakeDirectory
- RouteFixture.kt
- AuditTrailTest.kt
- TableOwnershipTest
- DeniedRoutes.kt
- IdentityChangeTest.kt
- AccessRoutesTest
- AuthorityTest
- BehaviorMapTest
- GroupId
- Operação nova num contexto
- AccessDecisionsTest.kt
- KeycloakDirectory.kt
- Contracts.kt
- Command
- PartiesSchemaTest.kt
- HttpPortraitTest.kt
- SystemPortraitTest
- Readiness
- HeldConnections
- file
- ReadLimitsTest.kt
- Regras de negócio
- parties.spec.ts
- package-graph.test.ts
- CompanyProjectionGuardTest
- common.ps1
- LedgerTest
- DenialPoolTest.kt
- HarnessSelfTest.kt
- FoundationRulesTest.kt
- JdbcParties
- with
- FinanceSchemaTest.kt
- environment
- JavaClasses
- Persona
- RecentUpgradeTest.kt
- ReadsFixture.kt
- PartyQuery.kt
- PartyFilterTest
- .of
- Migrations
- PersonRule
- AuthorizationServiceTest
- autowired
- environment
- Counting
- Pontos de atenção
- CompanyProjectionGuard.kt
- AdministrationFixture
- .call
- PersonasTest.kt
- ReadQueriesFixture
- Registrations
- lint-rules.test.ts
- scripts
- access/tsconfig.json
- app/package.json
- app/tsconfig.json
- steps
- e2e
- EnumColumnsTest.kt
- Pontos de atenção
- ApplicationTest.kt
- .token
- access/package.json
- compilerOptions
- services
- api
- environment
- FinanceSchema.kt
- Parceiros
- Application.kt
- ReadsFixture
- TenantController.kt
- AdministratorRoleTest
- ProfileAdministrationTest
- Catálogo de versões
- PortraitClock.kt
- ReadRepositoryFixture
- TitleStatusFixture
- ServerCollationTest.kt
- tsconfig.test.json
- healthcheck
- Documentação do Lufan Financeiro
- JdbcLoopFixture.kt
- QueryLimitsTest.kt
- dependencies
- .prettierrc.json
- steps
- True
- db
- web
- 0005: Uma visão do banco lê outro contexto só pelas visões que ele publica
- 0011: Um módulo do Gradle e um pacote do npm por contexto; os outros só veem o `-api`
- 0021: O documento aceita CNPJ com letras
- TransactionalFixture.kt
- RouteSamples
- plugin
- Consequências
- 0012: Toda regra que dá para reconhecer no código reprova por teste, e cada regra prova que reprova
- Mapa de comportamento
- MagicFixture
- LayersFixture
- app-user.sh

## God Nodes (most connected - your core abstractions)
1. `CompanyId` - 190 edges
2. `Actor` - 105 edges
3. `HarnessSelfTest` - 76 edges
4. `Permission` - 58 edges
5. `GroupId` - 53 edges
6. `PersonRule` - 44 edges
7. `DomainError` - 44 edges
8. `UserAdministrationTest` - 41 edges
9. `AdminPerson` - 37 edges
10. `Keyed` - 37 edges

## Surprising Connections (you probably didn't know these)
- `Consequências` --references--> `TableOwnershipTest`  [INFERRED]
  docs/adr/0005-visoes-publicadas.md → finance/app/src/test/kotlin/finance/TableOwnershipTest.kt
- `Tarefa 13: provas negativas e PR` --references--> `TenantIsolationTest`  [INFERRED]
  docs/plano-fundacao.md → finance/app/src/test/kotlin/finance/TenantIsolationTest.kt
- `Como trabalhar` --references--> `HarnessSelfTest`  [INFERRED]
  AGENTS.md → finance/app/src/test/kotlin/finance/harness/HarnessSelfTest.kt
- `Decisão` --references--> `HarnessSelfTest`  [INFERRED]
  docs/adr/0012-harness-confere-o-comportamento.md → finance/app/src/test/kotlin/finance/harness/HarnessSelfTest.kt
- `Módulos: `ModuleGraphTest`` --references--> `ModuleGraphTest`  [INFERRED]
  AGENTS.md → finance/app/src/test/kotlin/finance/harness/ModuleGraphTest.kt

## Import Cycles
- None detected.

## Communities (224 total, 88 thin omitted)

### Community 0 - "HarnessSelfTest"
Cohesion: 0.06
Nodes (5): Com o banco no ar: estágio `Integration`, HarnessSelfTest, Customizer, RaceRoutes, Recorder

### Community 1 - "PartiesTest.kt"
Cohesion: 0.08
Nodes (24): Consequências, aDocumentBelongsToOnePartyOfTheCompany(), aPartyIsRegisteredReadAndEdited(), aPartyOfAnotherCompanyDoesNotExist(), aRepeatedRequestReturnsTheFirstResult(), body(), call(), companies() (+16 more)

### Community 2 - "PartyId"
Cohesion: 0.08
Nodes (20): Glossário, PartyId, PartyRole, CUSTOMER, EMPLOYEE, SUPPLIER, PartySummary, roles() (+12 more)

### Community 3 - "AppShell.tsx"
Cohesion: 0.07
Nodes (43): AppShell(), CompanyPicker(), Controls(), faults, leaveNow(), noticeOf(), Picker, SignOutIcon() (+35 more)

### Community 4 - "AccessFixture.kt"
Cohesion: 0.06
Nodes (12): JdbcAccounts, byCompany(), JdbcAuthorities, PersonIdentity, AccountRepository, AuthorityRepository, DirectoryIdentity, CompanyEntry (+4 more)

### Community 5 - "uuid"
Cohesion: 0.08
Nodes (20): requireAnotherAdministrator(), requireRoleKept(), Decision, ALLOW, DENY, Conflict, DomainError, ensureNoConflict() (+12 more)

### Community 6 - "CompanyId"
Cohesion: 0.06
Nodes (9): LoopFixture, AdministrationChanged, JdbcCompanies, JdbcPersonPolicies, AdministrationGate, CompanyRepository, PersonPolicyRepository, CompanyId (+1 more)

### Community 7 - "administration.ts"
Cohesion: 0.08
Nodes (49): AuditPage, saveDirectoryEntry(), ModuleChecks(), Rules(), citedFields, commandEntry(), correctable(), DirectoryCommand (+41 more)

### Community 8 - "Actor"
Cohesion: 0.09
Nodes (14): Decisão, LooseFixture, AuthorizationService, DenialAudit, WorkContextQuery, AccessDenied, AccessFixture, Account (+6 more)

### Community 9 - "ensure"
Cohesion: 0.08
Nodes (14): Decisão, Tarefa 6: títulos, liquidação e estorno, Tarefa 2: build e kernel, validatePermissionKey(), validateRules(), ensure(), BusinessDate, Caps (+6 more)

### Community 10 - "UserAdministration.tsx"
Cohesion: 0.10
Nodes (37): administrationPaths, AccessHistory(), AccessIcon(), EffectiveAccess(), ListProps, PeopleDirectory(), PeopleOverview(), PersonDetails() (+29 more)

### Community 11 - "EntryForm.tsx"
Cohesion: 0.09
Nodes (39): Decisão, refusalDetail(), parseDecimal(), EntryArea(), Reported, useAreaReport(), attr(), EntryForm() (+31 more)

### Community 12 - "Permission"
Cohesion: 0.09
Nodes (20): Decisão, Tarefa 1: plano de contas, do domínio à rota, Tarefa 2: DRE, Authorizer, CompanyModule, ADMINISTRATION, PARTIES, RecordScope (+12 more)

### Community 13 - "frontend/package.json"
Cohesion: 0.06
Nodes (40): DOORS, NEUTRAL_VOCABULARY, devDependencies, @eslint/js@10.0.1, eslint-plugin-react-hooks@7.1.1, eslint-plugin-sonarjs@4.2.3, globals@17.14.0, jsdom@26.1.0 (+32 more)

### Community 14 - "inventory.py"
Cohesion: 0.08
Nodes (17): main(), reconcile(), uncovered(), check(), command_routes(), main(), recorded(), results() (+9 more)

### Community 15 - "http.ts"
Cohesion: 0.09
Nodes (35): forgetCompany(), keepInTab(), key(), rememberCompany(), rememberedCompany(), token(), companyToOpen(), Context (+27 more)

### Community 16 - "AdminPerson"
Cohesion: 0.14
Nodes (16): PersonAdministrationService, AccessChange, ruleHistory(), accountFields(), AdminPerson, changed(), encoded(), Field (+8 more)

### Community 17 - "BoundariesTest.kt"
Cohesion: 0.08
Nodes (15): administrationCommandsCloseThroughTheGate(), answersGet(), companyRoutesDeclareTheirModule(), context(), everyRouteDeclaresItsAuthorization(), handlers(), implementationsOf(), isCommand() (+7 more)

### Community 18 - "AdminProfile"
Cohesion: 0.09
Nodes (7): JdbcProfiles, profiles(), ProfileRepository, ProfileAdministrationService, AdminProfile, asRules(), ProfileInput

### Community 19 - "shared.test.tsx"
Cohesion: 0.10
Nodes (29): Tarefa 9: front, ApiClient, hasExtraPlaces(), SYMBOL, TYPED, TYPED_DECIMALS_REFUSAL, TYPED_PATTERN, WHOLE (+21 more)

### Community 20 - "SecurityTest.kt"
Cohesion: 0.11
Nodes (3): Api, Probe, SecurityTest

### Community 21 - "advisories.py"
Cohesion: 0.08
Nodes (10): affected(), blocking(), coordinates(), fetch(), inspect(), main(), rated(), severity() (+2 more)

### Community 22 - "coverage.py"
Cohesion: 0.10
Nodes (13): changes(), evaluate(), executable(), main(), observations(), relative(), scope_metrics(), source() (+5 more)

### Community 23 - "AdministrationJsonTest.kt"
Cohesion: 0.12
Nodes (10): AdministrationQuery, AuditEntry, AuditPage, citedIds(), DirectoryView, AdministrationJsonTest, Account, Granted (+2 more)

### Community 24 - "PartyController.kt"
Cohesion: 0.12
Nodes (7): PartyController, PartySearch, PartyView, CompanyAccess, CompanyRoutes, RequiresAction, Parties

### Community 25 - "Keyed"
Cohesion: 0.08
Nodes (18): ReceiptStatusFixture, PENDING, JdbcAuditLog, AuditLog, AuditAction, ACCESS_PROFILE, ACCESS_RULE, ACCOUNT_CREATE (+10 more)

### Community 26 - "test_infrastructure.py"
Cohesion: 0.08
Nodes (9): EnvironmentTest, lines(), mutated_packages(), MutationTest, outside_data(), ProxyTest, runs_pitest(), SonarTest (+1 more)

### Community 27 - "PersonEditor.tsx"
Cohesion: 0.16
Nodes (24): Credentials(), DeleteConfirmation(), lost(), EditorActions(), EditorProps, FieldRefusal, PersonField(), AccessType() (+16 more)

### Community 28 - "steps"
Cohesion: 0.06
Nodes (31): concurrency, cancel-in-progress, group, ANTHROPIC_API_KEY, BASE, GH_TOKEN, HAS_KEY, PR (+23 more)

### Community 29 - "behavior_map.py"
Cohesion: 0.13
Nodes (16): append_row(), check(), context_files(), context_gaps(), coverage_gaps(), files_of_the_map(), main(), mapped() (+8 more)

### Community 30 - "with"
Cohesion: 0.07
Nodes (30): name, runs-on, steps, name, runs-on, steps, jobs, backend (+22 more)

### Community 31 - "AuthorizationServiceTest.kt"
Cohesion: 0.14
Nodes (11): Decisão, Integrações e configuração, PartyCommands, AuditedOperation, PARTY_DEACTIVATE, CompanyDirectory, CompanyLock, OperationAudit (+3 more)

### Community 32 - "portrait.spec.ts"
Cohesion: 0.17
Nodes (19): checkContext(), checkHeader(), ACCOUNTS, companyPicker(), createProfile(), fillLogin(), firstSignIn(), openAdministration() (+11 more)

### Community 33 - "RepoFiles"
Cohesion: 0.13
Nodes (6): ArchCondition, everyRuleHasASelfTest(), layer(), springFreeTestsAreTagged(), RepoFiles, RepoFilesTest

### Community 34 - "run"
Cohesion: 0.12
Nodes (29): name, runs-on, steps, name, runs-on, steps, steps, name (+21 more)

### Community 35 - "modules.py"
Cohesion: 0.15
Nodes (9): check(), check(), gradle_reports(), build_files(), lockfiles(), modules(), ModulesTest, ResultsTest (+1 more)

### Community 36 - "FactDiscipline.kt"
Cohesion: 0.12
Nodes (5): Tarefa 7: montagem e testes do harness, FactDiscipline, FactDisciplineTest, FactRehearsal, UseCase

### Community 37 - "BoundariesTest"
Cohesion: 0.09
Nodes (20): Camadas: `BoundariesTest`, Como trabalhar, Código: `BoundariesTest`, Front, Módulos: `ModuleGraphTest`, Onde mora cada coisa, Regras, Rotas e autorização: `BoundariesTest` e `PermissionKeysTest` (+12 more)

### Community 38 - "AdministrationController.kt"
Cohesion: 0.14
Nodes (4): AdministrationController, EditedProfile, NewProfile, currentActor()

### Community 39 - "adr/README.md"
Cohesion: 0.10
Nodes (14): 0014: A validação do navegador é só apoio: a frase da recusa é da tela, Consequências, Contexto, 0016: A base técnica foi copiada uma vez e segue sozinha, Consequências, Contexto, Decisão, 0019: Toda empresa mantém um administrador, e só ele mesmo larga o papel (+6 more)

### Community 41 - "DomainJsonContractTest.kt"
Cohesion: 0.13
Nodes (6): 0006: O domínio mata ao menos 90% dos mutantes, em cada módulo, Consequências, Contexto, Decisão, DomainJsonContractTest, Sample

### Community 42 - "Money"
Cohesion: 0.13
Nodes (5): Restrições globais, 3.3 Kernel, DueDate, Money, DueDateTest

### Community 43 - "QueryChecks.kt"
Cohesion: 0.12
Nodes (8): 0001: A consulta sai por SQL direto para o tipo da resposta; o comando passa pelo domínio, Consequências, Contexto, Decisão, Customizer, Plan, QueryChecks, Wrapper

### Community 44 - "test_ai_review.py"
Cohesion: 0.12
Nodes (4): AiReviewTest, ApiError, response(), sdk()

### Community 45 - "exports"
Cohesion: 0.08
Nodes (25): exports, ./api/http, ./api/schema, ./commands/tryStorage, ./commands/useIdempotentCommand, ./domain/plural, ./format/dates, ./format/money (+17 more)

### Community 46 - "VocabularyTest.kt"
Cohesion: 0.12
Nodes (7): Vocabulário: `VocabularyTest`, 0015: O Financeiro é um sistema separado do ERP, com repositório, banco e endereço próprios, Consequências, Contexto, Decisão, KotlinText, VocabularyTest

### Community 47 - "test_code_rules.py"
Cohesion: 0.13
Nodes (10): analyzed_files(), concept(), constants(), duplicated_constants(), generator_builders(), hand_caps(), number(), pinned_versions() (+2 more)

### Community 48 - "AccessWeb.kt"
Cohesion: 0.14
Nodes (4): AccessWeb, GrantedAccess, RequiredActions, WorkContextController

### Community 49 - "Web.kt"
Cohesion: 0.17
Nodes (4): ErrorBody, ErrorHandler, refusal(), WebErrorsTest

### Community 50 - "ValueJson.kt"
Cohesion: 0.13
Nodes (5): Tarefa 3: persistência e web, keyedEnums(), ReadLimits, ShownText, ValueJson

### Community 51 - "vitest"
Cohesion: 0.11
Nodes (12): status(), @testing-library/react@16.3.2, vitest@5.1.2, company, directory, shell(), brokenStorage, identity (+4 more)

### Community 52 - "json"
Cohesion: 0.17
Nodes (11): connect(), constraints(), data_snapshot(), differences(), is_history(), main(), normalize(), rows() (+3 more)

### Community 54 - "ai_review.py"
Cohesion: 0.14
Nodes (11): answer(), capped(), cause(), comment(), gh(), git(), notice(), publish() (+3 more)

### Community 55 - "QueryLog.kt"
Cohesion: 0.16
Nodes (3): Queries, Query, QueryLog

### Community 57 - "TenantIsolationTest.kt"
Cohesion: 0.17
Nodes (3): Route, routes(), TenantIsolationTest

### Community 58 - "complexity"
Cohesion: 0.09
Nodes (22): active, allowedComplexity, complexity, CognitiveComplexMethod, LargeClass, LongParameterList, TooManyFunctions, allowedLines (+14 more)

### Community 59 - "MagicNumber"
Cohesion: 0.09
Nodes (22): active, allowedConditions, complexity, ComplexCondition, CyclomaticComplexMethod, active, allowedComplexity, active (+14 more)

### Community 60 - "O que veio e o que saiu"
Cohesion: 0.17
Nodes (5): O que veio e o que saiu, pageCursor(), FilteredQuery, nameCursor(), FilteredQueryTest

### Community 62 - "history.ts"
Cohesion: 0.16
Nodes (20): HistoryTable(), catalogLabel(), historyLabel(), historyLabels, HistoryNames, historyReason(), historyResult(), historyTarget() (+12 more)

### Community 63 - "AGENTS.md"
Cohesion: 0.17
Nodes (7): Trabalho no Lufan Financeiro, Como trazer uma correção do ERP, Origem da base, Checklist, Como foi verificado, O que muda, Lufan Financeiro

### Community 65 - "DirectoryFixture.kt"
Cohesion: 0.13
Nodes (3): Call, DirectoryFixture, Subscriber

### Community 66 - "Regras de negócio"
Cohesion: 0.10
Nodes (19): 0007: Dinheiro tem duas casas em todo o sistema e viaja como texto, Consequências, Contexto, 0013: Todo decimal digitado tem no máximo duas casas, na tela e na API, Consequências, Contexto, Decisão, Banco (+11 more)

### Community 68 - "AdministrationRulesTest"
Cohesion: 0.24
Nodes (3): AdministrationRulesTest, personInput(), profileInput()

### Community 70 - "user-administration.test.tsx"
Cohesion: 0.11
Nodes (15): Answer, box(), confirmation(), Data, entry, field(), fields, fill() (+7 more)

### Community 71 - "KeycloakDirectory"
Cohesion: 0.27
Nodes (4): KeycloakDirectory, Realm, segment(), unavailable()

### Community 72 - "TenantAddress"
Cohesion: 0.22
Nodes (6): TenantLoginQuery, authUrlOf(), TenantAddress, TenantLogin, TenantLogins, TenantLoginsTest

### Community 73 - "PortContractTest"
Cohesion: 0.17
Nodes (4): Como criar uma feature, Contexto novo, Rodar só o que mudou, PortContractTest

### Community 74 - "TenantAuthenticationTest.kt"
Cohesion: 0.13
Nodes (6): 0008: Cada cliente entra pelo próprio emissor, e a tela pergunta à API onde fica o login, Consequências, Contexto, Decisão, TenantAuthentication, TenantAuthenticationTest

### Community 75 - "Test"
Cohesion: 0.19
Nodes (18): aRequestHoldsOneConnection(), balancesAreCountedInTheDomain(), batchesUseInChunk(), companyTravelsAsCompanyId(), controllersOnlyConvert(), debitsHaveACeiling(), decimalsTravelTypedInContracts(), docsSitOnTheirDeclaration() (+10 more)

### Community 78 - "SchemaModule"
Cohesion: 0.17
Nodes (7): 0010: Cada módulo do banco tem as próprias migrações e o próprio histórico, só para a frente, Consequências, Contexto, Decisão, PlatformSchema, SchemaModule, MigrationsTest

### Community 79 - "jobs"
Cohesion: 0.11
Nodes (18): concurrency, cancel-in-progress, group, name, needs, runs-on, jobs, integration (+10 more)

### Community 81 - "Scan"
Cohesion: 0.18
Nodes (5): Call, Invocation, LoopCalls, ClassVisitor, Scan

### Community 85 - "PartyRepository"
Cohesion: 0.15
Nodes (5): Parties, PartiesChanged, PartyRepository, PublishedParties, CompanyEvent

### Community 86 - "stryker.config.json"
Cohesion: 0.11
Nodes (17): coverageAnalysis, disableTypeChecks, htmlReporter, fileName, inPlace, jsonReporter, fileName, mutate (+9 more)

### Community 87 - "TenantRepository"
Cohesion: 0.15
Nodes (4): JdbcTenants, TenantRepository, Tenants, TrustedIssuers

### Community 89 - "Page"
Cohesion: 0.20
Nodes (3): Page, DecimalText, KernelValuesTest

### Community 90 - "TestInventoryTest"
Cohesion: 0.20
Nodes (3): owner_of(), updated(), TestInventoryTest

### Community 91 - "compilerOptions"
Cohesion: 0.12
Nodes (12): compilerOptions, jsx, lib, module, moduleResolution, noEmit, skipLibCheck, strict (+4 more)

### Community 92 - "reload-tab.test.tsx"
Cohesion: 0.18
Nodes (12): Tarefa 6: endereço do login, UnsavedDialog(), useUnsavedEdits(), ConfirmDialog(), Props, click(), company, name() (+4 more)

### Community 95 - "test_repository.py"
Cohesion: 0.17
Nodes (6): anchors(), broken_links(), DecisionsTest, git(), LinksTest, Repository

### Community 97 - "Estrutura"
Cohesion: 0.12
Nodes (16): Estrutura, Fim da fundação, Fundação do Lufan Financeiro: plano de implementação, O que mudou durante a execução, Pontos de atenção, Restrições globais, Situação em 16/12/2026, Tarefa 10: Parceiros, o primeiro módulo completo (+8 more)

### Community 98 - "3. Tudo o que muda"
Cohesion: 0.12
Nodes (16): 1. Decisões, 2. Arquitetura, 3.4 Acesso, 3.5 Login, 3.6 Harness: o que vem, o que se ajusta e o que é novo, 3.7 O que o legado faz e para onde vai, 3.8 Riscos e o que os impede, 3. Tudo o que muda (+8 more)

### Community 99 - "FakeDirectory"
Cohesion: 0.19
Nodes (7): FakeDirectory, schemaOwner(), allow(), createAccount(), createCompany(), createGroup(), join()

### Community 100 - "RouteFixture.kt"
Cohesion: 0.18
Nodes (3): RouteFixture, UnkeyedFixture, OPEN

### Community 104 - "IdentityChangeTest.kt"
Cohesion: 0.31
Nodes (7): emailInUse(), identityInUse(), identityRefused(), identityTaken(), loginInUse(), requireFreeLogin(), IdentityChangeTest

### Community 108 - "GroupId"
Cohesion: 0.16
Nodes (9): 0004: `CompanyId`, `GroupId` e `Actor` em todas as assinaturas; texto só na borda, Consequências, Contexto, Decisão, Decisões de arquitetura (ADR), Formato, GroupId, Limits (+1 more)

### Community 109 - "Operação nova num contexto"
Cohesion: 0.27
Nodes (6): Operação nova num contexto, Search, replayedCreation(), requireRevision(), staleRecord(), RevisionTest

### Community 113 - "Command"
Cohesion: 0.23
Nodes (3): Command, race(), raceAnswers()

### Community 122 - "Regras de negócio"
Cohesion: 0.15
Nodes (13): Acesso, Autorização, Catálogo de permissões, Dados, Empresa escolhida e sessão, Fatos publicados, Histórico, Login e cliente (+5 more)

### Community 123 - "parties.spec.ts"
Cohesion: 0.18
Nodes (8): failed, logic(), packages, compose(), Party, PartyPage, ROOT, run()

### Community 124 - "package-graph.test.ts"
Cohesion: 0.24
Nodes (11): difference(), fixture(), frontend, imports(), json(), Manifest, pack(), packageOf() (+3 more)

### Community 125 - "CompanyProjectionGuardTest"
Cohesion: 0.29
Nodes (4): Administration, CompanyProjectionGuardTest, Parties, Unmarked

### Community 126 - "common.ps1"
Cohesion: 0.35
Nodes (7): Build-Finance(), Frontend(), Initialize-Python(), Invoke-Isolated(), New-Secret(), Start-Finance(), Wait-Endpoint()

### Community 128 - "LedgerTest"
Cohesion: 0.24
Nodes (6): 0017: Lançamento só aceita inclusão, e o vencido é calculado, Consequências, Contexto, Decisão, LedgerTest, Trigger

### Community 129 - "DenialPoolTest.kt"
Cohesion: 0.24
Nodes (4): 0018: A negativa de acesso é gravada na borda da rota: um pedido usa uma conexão por vez, Consequências, Contexto, DenialPoolTest

### Community 130 - "HarnessSelfTest.kt"
Cohesion: 0.23
Nodes (4): CycleBackFixture, JdbcFixture, CycleFixture, LeakFixture

### Community 133 - "with"
Cohesion: 0.17
Nodes (12): with, args, cache, cache-dependency-path, distribution, fetch-depth, if-no-files-found, java-version (+4 more)

### Community 135 - "environment"
Cohesion: 0.18
Nodes (11): environment, DB_MIGRATE_PASSWORD, DB_MIGRATE_USER, DB_PASSWORD, DB_URL, DB_USER, FINANCE_DEMO, FINANCE_DEMO_ISSUER (+3 more)

### Community 136 - "JavaClasses"
Cohesion: 0.31
Nodes (10): contextsHaveNoCycles(), contextsSeeEachOtherOnlyThroughTheirApi(), enumsCarryAStableKey(), httpStaysInWebAdapters(), layersPointInward(), onlyTheGatePublishesAccessFacts(), routesReceiveEnumKeysAsText(), sqlStaysInPersistenceAdapters() (+2 more)

### Community 137 - "Persona"
Cohesion: 0.20
Nodes (9): auth(), Persona, ADMINISTRATOR, ANONYMOUS, OTHER_ADMINISTRATOR, READER, RESTRICTED, UNGRANTED (+1 more)

### Community 144 - "PersonRule"
Cohesion: 0.27
Nodes (6): EditedPerson, NewPerson, gaps(), PersonRule, ruleChanges(), validateRequirements()

### Community 147 - "environment"
Cohesion: 0.20
Nodes (10): FINANCE_DIRECTORY_SECRET, JAVA_OPTS_KC_HEAP, KC_HOSTNAME, KC_HTTP_RELATIVE_PATH, WEB_ORIGIN, command, environment, image (+2 more)

### Community 149 - "Pontos de atenção"
Cohesion: 0.20
Nodes (10): Fase 2, gestão: plano de implementação, Fim da fase, Os números, por definição, Pontos de atenção, Restrições globais, Tarefa 1: portas de leitura de Títulos e Tesouraria, Tarefa 3: fluxo de caixa, Tarefa 4: painel (+2 more)

### Community 150 - "CompanyProjectionGuard.kt"
Cohesion: 0.29
Nodes (4): 3.2 Nomes, Company, company(), CompanyProjectionGuard

### Community 151 - "AdministrationFixture"
Cohesion: 0.27
Nodes (4): AdministrationFixture, PublisherFixture, UngatedFixture, WholeUngatedFixture

### Community 156 - "lint-rules.test.ts"
Cohesion: 0.20
Nodes (6): eslint@10.15.0, css, eslint, rules(), untyped, eslint

### Community 157 - "scripts"
Cohesion: 0.20
Nodes (10): scripts, api:types, build, dev, e2e, format, lint, mutation (+2 more)

### Community 158 - "access/tsconfig.json"
Cohesion: 0.20
Nodes (9): compilerOptions, composite, emitDeclarationOnly, noEmit, outDir, extends, include, ../../tsconfig.json (+1 more)

### Community 159 - "app/package.json"
Cohesion: 0.24
Nodes (9): dependencies, @finance/access@*, @finance/shared@*, @finance/shared, name, private, type, version (+1 more)

### Community 160 - "app/tsconfig.json"
Cohesion: 0.20
Nodes (9): compilerOptions, composite, emitDeclarationOnly, noEmit, outDir, extends, include, ../../tsconfig.json (+1 more)

### Community 161 - "steps"
Cohesion: 0.20
Nodes (10): name, needs, runs-on, steps, BASE, NEEDS, PR_NUMBER, SONAR (+2 more)

### Community 162 - "e2e"
Cohesion: 0.20
Nodes (10): name, needs, runs-on, strategy, evidence, stage, e2e, include (+2 more)

### Community 164 - "Pontos de atenção"
Cohesion: 0.22
Nodes (9): Fase 1, núcleo: plano de implementação, Fim da fase, Pontos de atenção, Tarefa 2: plano de contas, tela, Tarefa 3: tesouraria, do domínio à rota, Tarefa 4: tesouraria, telas, Tarefa 5: títulos, emissão e consulta, Tarefa 7: títulos, telas (+1 more)

### Community 167 - "access/package.json"
Cohesion: 0.25
Nodes (8): dependencies, @finance/shared@*, exports, @finance/shared, name, private, type, version

### Community 168 - "compilerOptions"
Cohesion: 0.22
Nodes (8): compilerOptions, composite, emitDeclarationOnly, noEmit, outDir, extends, include, ../../tsconfig.json

### Community 169 - "services"
Cohesion: 0.25
Nodes (7): environment, secrets, demonstracao.secret, services, volumes, identity-data, mariadb-data

### Community 170 - "api"
Cohesion: 0.25
Nodes (8): command, depends_on, image, secrets, volumes, condition, db, api

### Community 171 - "environment"
Cohesion: 0.25
Nodes (8): environment, FINANCE_APP_PASSWORD, MARIADB_AUTO_UPGRADE, MARIADB_DATABASE, MARIADB_PASSWORD, MARIADB_RANDOM_ROOT_PASSWORD, MARIADB_ROOT_HOST, MARIADB_USER

### Community 173 - "Parceiros"
Cohesion: 0.25
Nodes (5): Dados, Fatos publicados, Parceiros, Regras de negócio, Rotas

### Community 179 - "Catálogo de versões"
Cohesion: 0.29
Nodes (7): Ambiente, Back-end, Catálogo de versões, Front, Scripts, Testes e qualidade do back-end, Testes e qualidade do front

### Community 182 - "TitleStatusFixture"
Cohesion: 0.29
Nodes (6): SettlementPartFixture, LATE_FEE, TitleStatusFixture, CLOSED_LATE, OPEN, OVERDUE

### Community 184 - "tsconfig.test.json"
Cohesion: 0.29
Nodes (6): compilerOptions, types, extends, include, ./tsconfig.json, references

### Community 185 - "healthcheck"
Cohesion: 0.33
Nodes (6): healthcheck, interval, retries, start_period, test, timeout

### Community 186 - "Documentação do Lufan Financeiro"
Cohesion: 0.33
Nodes (6): Como rodar, Como verificar, Documentação do Lufan Financeiro, Onde está cada coisa, Onde está o código, Por onde começar

### Community 189 - "dependencies"
Cohesion: 0.33
Nodes (6): dependencies, keycloak-js@26.2.0, react@19.2.4, react-dom@19.2.4, keycloak-js, react-dom

### Community 190 - ".prettierrc.json"
Cohesion: 0.33
Nodes (5): endOfLine, printWidth, semi, singleQuote, trailingComma

### Community 191 - "steps"
Cohesion: 0.33
Nodes (6): verify, if, name, needs, runs-on, steps

### Community 192 - "True"
Cohesion: 0.33
Nodes (6): types, branches, True, pull_request, push, workflow_dispatch

### Community 193 - "db"
Cohesion: 0.40
Nodes (5): command, image, ports, volumes, db

### Community 194 - "web"
Cohesion: 0.40
Nodes (5): web, depends_on, image, ports, volumes

### Community 195 - "0005: Uma visão do banco lê outro contexto só pelas visões que ele publica"
Cohesion: 0.40
Nodes (4): 0005: Uma visão do banco lê outro contexto só pelas visões que ele publica, Consequências, Contexto, Decisão

### Community 196 - "0011: Um módulo do Gradle e um pacote do npm por contexto; os outros só veem o `-api`"
Cohesion: 0.40
Nodes (4): 0011: Um módulo do Gradle e um pacote do npm por contexto; os outros só veem o `-api`, Consequências, Contexto, Decisão

### Community 197 - "0021: O documento aceita CNPJ com letras"
Cohesion: 0.40
Nodes (5): 0021: O documento aceita CNPJ com letras, Consequências, Contexto, Decisão, Fontes

### Community 201 - "Consequências"
Cohesion: 0.50
Nodes (4): 0009: O comando trava o que decide antes de ler e grava tudo ou nada, Consequências, Contexto, Decisão

### Community 202 - "0012: Toda regra que dá para reconhecer no código reprova por teste, e cada regra prova que reprova"
Cohesion: 0.50
Nodes (4): 0012: Toda regra que dá para reconhecer no código reprova por teste, e cada regra prova que reprova, Consequências, Contexto, Decisão

### Community 203 - "Mapa de comportamento"
Cohesion: 0.50
Nodes (4): Arquivos, Formato, Mapa de comportamento, Quando a mudança traz algo novo

## Knowledge Gaps
- **44 isolated node(s):** `OPEN`, `ANONYMOUS`, `UNKNOWN`, `UNGRANTED`, `READER` (+39 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 949 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **88 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Operação nova num contexto` connect `Operação nova num contexto` to `CompanyFieldProjectionTest`, `LedgerTest`, `PartyId`, `ContractTest.kt`, `EnumColumnsTest.kt`, `uuid`, `RouteSamples`, `ResponseContractTest.kt`, `PortContractTest`, `DomainJsonContractTest.kt`, `administration.ts`, `Permission`, `ensure`, `Money`, `HttpPortraitTest.kt`, `PartyController.kt`, `TenantIsolationTest.kt`, `AuthorizationServiceTest.kt`?**
  _High betweenness centrality (0.109) - this node is a cross-community bridge._
- **Are the 9 inferred relationships involving `CompanyId` (e.g. with `Tipos e textos: `BoundariesTest`` and `0004: `CompanyId`, `GroupId` e `Actor` em todas as assinaturas; texto só na borda`) actually correct?**
  _`CompanyId` has 9 INFERRED edges - model-reasoned connections that need verification._
- **What connects `OPEN`, `ANONYMOUS`, `UNKNOWN` to the rest of the system?**
  _44 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `HarnessSelfTest` be split into smaller, more focused modules?**
  _Cohesion score 0.061711079943899017 - nodes in this community are weakly interconnected._
- **Why does `PermissionKey` connect `administration.ts` to `PersonEditor.tsx`, `Operação nova num contexto`?**
  _High betweenness centrality (0.092) - this node is a cross-community bridge._
- **Are the 5 inferred relationships involving `Actor` (e.g. with `Tipos e textos: `BoundariesTest`` and `0004: `CompanyId`, `GroupId` e `Actor` em todas as assinaturas; texto só na borda`) actually correct?**
  _`Actor` has 5 INFERRED edges - model-reasoned connections that need verification._
- **Should `PartiesTest.kt` be split into smaller, more focused modules?**
  _Cohesion score 0.07687894434882386 - nodes in this community are weakly interconnected._