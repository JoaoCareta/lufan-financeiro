# Graph Report - Lufan Financeiro  (2026-12-16)

## Corpus Check
- 399 files · ~178,643 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 28 file(s) not represented in the graph (top: .lockfile 10, (none) 5, .properties 3)

## Summary
- 4226 nodes · 10353 edges · 211 communities (137 shown, 74 thin omitted)
- Extraction: 95% EXTRACTED · 5% INFERRED · 0% AMBIGUOUS · INFERRED: 505 edges (avg confidence: 0.92)
- Token cost: 0 input · 0 output

## Graph Freshness
- Built from commit: `abf13480`
- Run `git rev-parse HEAD` and compare to check if the graph is stale.
- Run `graphify update .` after code changes (no API cost).

## Community Hubs (Navigation)
- HarnessSelfTest
- UserAdministrationTest
- JdbcParties.kt
- shared.test.tsx
- IdentityChange
- uuid
- CompanyId
- administration.ts
- Actor
- ensure
- usePagedRead.tsx
- EntryForm.tsx
- Permission
- eslint.config.js
- inventory.py
- http.ts
- AdminPerson
- BoundariesTest.kt
- AdminProfile
- PartyRecord.tsx
- SecurityTest.kt
- advisories.py
- coverage.py
- AccessFixture.kt
- PartyController.kt
- Keyed
- test_infrastructure.py
- domain-access.test.ts
- steps
- behavior_map.py
- with
- AuthorizationServiceTest.kt
- user-administration.test.tsx
- RepoFiles
- jobs
- modules.py
- FactDiscipline.kt
- BoundariesTest
- AdministrationController.kt
- adr/README.md
- ResponseContractTest.kt
- DomainJsonContractTest.kt
- .monthly
- QueryChecks.kt
- test_ai_review.py
- exports
- VocabularyTest.kt
- test_code_rules.py
- AccessMvc.kt
- WebErrorsTest.kt
- ValueJson.kt
- parties.test.tsx
- json
- DirectoryIdentityTest
- ai_review.py
- QueryLog.kt
- Security.kt
- TenantIsolationTest
- complexity
- MagicNumber
- O que veio e o que saiu
- CommandRacesTest
- AccessHistory.tsx
- docs/README.md
- CompanyFieldProjectionTest
- DirectoryFixture.kt
- Regras de negócio
- ContractTest.kt
- PartyId
- PersonAdministrationTest
- PartyTest
- KeycloakDirectory
- TenantAddress
- PortContractTest
- TenantAuthenticationTest.kt
- Test
- PartyRacesTest.kt
- PlatformNullCheckFilter.java
- SchemaModule
- sonar
- CompanyProjectionGuardTest.kt
- Scan
- ReadinessTest.kt
- AccessSchemaTest
- ModuleGraphTest
- PartyRepository
- stryker.config.json
- TenantRepository
- Money
- KernelValuesTest
- ProtectedFieldsTest.kt
- compilerOptions
- reload-tab.test.tsx
- SpringHarnessTest.kt
- MoneySplitTest
- test_repository.py
- TestLogin.kt
- ValueJsonTest.kt
- Lufan Financeiro: plano mestre
- FakeDirectory
- RouteFixture.kt
- AuditTrailTest.kt
- TableOwnershipTest
- DeniedRoutes.kt
- IdentityChange.kt
- AccessRoutesTest
- AuthorityTest
- BehaviorMapTest
- devDependencies
- Operação nova num contexto
- kernel/Inputs.kt
- KeycloakDirectory.kt
- Contracts.kt
- Command
- AccessMvc
- HttpPortraitTest.kt
- SystemPortraitTest.kt
- Readiness
- HeldConnections
- MigrationLayoutTest.kt
- ReadLimitsTest.kt
- parties/tsconfig.json
- .build
- parties/package.json
- package-graph.test.ts
- PermissionKeysTest
- common.ps1
- DatabaseStatus
- LedgerTest
- DenialPoolTest.kt
- HarnessSelfTest.kt
- Tarefa 7: montagem e testes do harness
- JdbcParties
- with
- ValueJson
- environment
- JavaClasses
- Persona
- coverage
- ReadsFixture.kt
- PartyCommands
- PartyFilterTest
- TaxDocument
- integration
- JdbcFixture
- vite
- autowired
- environment
- Counting
- Pontos de atenção
- jsdom@26.1.0
- AdministrationFixture
- @stryker-mutator/vitest-runner@10.1.1
- PersonasTest.kt
- ReadQueriesFixture
- @types/react@19.2.14
- lint-rules.test.ts
- scripts
- access/tsconfig.json
- app/package.json
- app/tsconfig.json
- env
- e2e
- Pontos de atenção
- ApplicationTest.kt
- access/package.json
- compilerOptions
- services
- api
- environment
- Parceiros
- PortraitClock.kt
- ReadsFixture
- TenantController.kt
- Catálogo de versões
- ReadRepositoryFixture
- TitleStatusFixture
- tsconfig.test.json
- healthcheck
- Documentação do Lufan Financeiro
- frontend/package.json
- .prettierrc.json
- run
- True
- db
- web
- 0011: Um módulo do Gradle e um pacote do npm por contexto; os outros só veem o `-api`
- TransactionalFixture.kt
- plugin
- Consequências
- Mapa de comportamento
- MagicFixture
- LayersFixture
- app-user.sh

## God Nodes (most connected - your core abstractions)
1. `CompanyId` - 193 edges
2. `Actor` - 109 edges
3. `HarnessSelfTest` - 76 edges
4. `Permission` - 60 edges
5. `GroupId` - 53 edges
6. `UserAdministrationTest` - 45 edges
7. `PersonRule` - 44 edges
8. `DomainError` - 44 edges
9. `Keyed` - 41 edges
10. `AdminPerson` - 39 edges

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

## Communities (211 total, 74 thin omitted)

### Community 0 - "HarnessSelfTest"
Cohesion: 0.06
Nodes (5): Com o banco no ar: estágio `Integration`, HarnessSelfTest, Customizer, RaceRoutes, Recorder

### Community 1 - "UserAdministrationTest"
Cohesion: 0.08
Nodes (25): Consequências, aDocumentBelongsToOnePartyOfTheCompany(), aPartyIsRegisteredReadAndEdited(), aPartyOfAnotherCompanyDoesNotExist(), aRepeatedEditReturnsTheSavedParty(), aRepeatedRequestReturnsTheFirstResult(), body(), call() (+17 more)

### Community 2 - "JdbcParties.kt"
Cohesion: 0.21
Nodes (7): details(), EditedParty, NewParty, Contacts, PartyDetails, PartyName, PartyRoles

### Community 3 - "shared.test.tsx"
Cohesion: 0.06
Nodes (55): AppShell(), CompanyPicker(), Controls(), faults, leaveNow(), noticeOf(), Picker, SignOutIcon() (+47 more)

### Community 4 - "IdentityChange"
Cohesion: 0.05
Nodes (12): JdbcLoopFixture, JdbcAccounts, PersonIdentity, AccountRepository, DirectoryIdentity, requireAnotherAdministrator(), requireRoleKept(), IdentityChange (+4 more)

### Community 5 - "uuid"
Cohesion: 0.10
Nodes (13): PartyRole, CUSTOMER, EMPLOYEE, SUPPLIER, EffectiveModule, personId(), DomainError, Unavailable (+5 more)

### Community 6 - "CompanyId"
Cohesion: 0.06
Nodes (11): LoopFixture, Parties, PartiesChanged, AdministrationChanged, JdbcCompanies, JdbcPersonPolicies, AdministrationGate, CompanyRepository (+3 more)

### Community 7 - "administration.ts"
Cohesion: 0.06
Nodes (67): Telas, administrationPaths, saveDirectoryEntry(), DeleteConfirmation(), lost(), AccessIcon(), EffectiveAccess(), ListProps (+59 more)

### Community 8 - "Actor"
Cohesion: 0.09
Nodes (21): 0004: `CompanyId`, `GroupId` e `Actor` em todas as assinaturas; texto só na borda, Consequências, Contexto, Decisão, Decisão, Decisões de arquitetura (ADR), Formato, Glossário (+13 more)

### Community 9 - "ensure"
Cohesion: 0.10
Nodes (7): validatePermissionKey(), validateRules(), ensure(), Invalid, BusinessDate, Text, KernelInputsTest

### Community 10 - "usePagedRead.tsx"
Cohesion: 0.22
Nodes (11): ListNav(), NavProps, Page, Rest, Shown, takeFocusInPlace(), usePagedRead(), visible() (+3 more)

### Community 11 - "EntryForm.tsx"
Cohesion: 0.05
Nodes (67): Decisão, hasExtraPlaces(), parseDecimal(), SYMBOL, TYPED, TYPED_DECIMALS_REFUSAL, TYPED_PATTERN, WHOLE (+59 more)

### Community 12 - "Permission"
Cohesion: 0.07
Nodes (29): Decisão, Tarefa 1: plano de contas, do domínio à rota, Tarefa 2: DRE, CompanyModule, ADMINISTRATION, PARTIES, Permission, ADMIN_OPEN (+21 more)

### Community 13 - "eslint.config.js"
Cohesion: 0.13
Nodes (12): DOORS, NEUTRAL_VOCABULARY, @eslint/js@10.0.1, eslint-plugin-react-hooks@7.1.1, eslint-plugin-sonarjs@4.2.3, globals@17.14.0, typescript-eslint@8.72.2, @eslint/js (+4 more)

### Community 14 - "inventory.py"
Cohesion: 0.10
Nodes (11): check(), command_routes(), main(), owner_of(), recorded(), results(), test_sources(), unraced() (+3 more)

### Community 15 - "http.ts"
Cohesion: 0.11
Nodes (31): forgetCompany(), keepInTab(), key(), rememberCompany(), rememberedCompany(), companyToOpen(), faultOf(), useAccountContext() (+23 more)

### Community 16 - "AdminPerson"
Cohesion: 0.19
Nodes (14): AccessChange, accountFields(), AdminPerson, changed(), encoded(), Field, identityHistory(), personHistory() (+6 more)

### Community 17 - "BoundariesTest.kt"
Cohesion: 0.08
Nodes (12): administrationCommandsCloseThroughTheGate(), answersGet(), context(), ArchCondition, implementationsOf(), isCommand(), isUseCase(), layer() (+4 more)

### Community 18 - "AdminProfile"
Cohesion: 0.11
Nodes (6): JdbcProfiles, profiles(), ProfileRepository, AdminProfile, asRules(), ProfileInput

### Community 19 - "PartyRecord.tsx"
Cohesion: 0.09
Nodes (48): Tarefa 9: front, Edition, editParty(), PartyDetails, registerParty(), Registration, documentText(), isFiltered() (+40 more)

### Community 20 - "SecurityTest.kt"
Cohesion: 0.12
Nodes (3): Api, Probe, SecurityTest

### Community 21 - "advisories.py"
Cohesion: 0.08
Nodes (10): affected(), blocking(), coordinates(), fetch(), inspect(), main(), rated(), severity() (+2 more)

### Community 22 - "coverage.py"
Cohesion: 0.10
Nodes (13): changes(), evaluate(), executable(), main(), observations(), relative(), scope_metrics(), source() (+5 more)

### Community 23 - "AccessFixture.kt"
Cohesion: 0.09
Nodes (15): AdministrationQuery, CompanyEntry, WorkCompany, WorkContext, AuditEntry, AuditPage, citedIds(), PersonEntry (+7 more)

### Community 24 - "PartyController.kt"
Cohesion: 0.16
Nodes (5): PartyController, PartyQuery, PartySearch, PartyView, RequiresAction

### Community 25 - "Keyed"
Cohesion: 0.06
Nodes (20): EnumColumnsTest, JdbcAuditLog, AuditLog, AuditAction, ACCESS_PROFILE, ACCESS_RULE, ACCOUNT_CREATE, ACCOUNT_PASSWORD_RESET (+12 more)

### Community 26 - "test_infrastructure.py"
Cohesion: 0.07
Nodes (11): EnvironmentTest, lines(), mutated_packages(), MutationTest, outside_data(), ProxyTest, RealmTest, RefusalTest (+3 more)

### Community 27 - "domain-access.test.ts"
Cohesion: 0.13
Nodes (33): Credentials(), EditorActions(), EditorProps, FieldRefusal, PersonField(), ModuleChecks(), AccessType(), blank (+25 more)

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
Nodes (11): Decisão, Consequências, Integrações e configuração, AuditedOperation, PARTY_DEACTIVATE, CompanyDirectory, CompanyLock, OperationAudit (+3 more)

### Community 32 - "user-administration.test.tsx"
Cohesion: 0.05
Nodes (44): checkContext(), checkHeader(), ACCOUNTS, companyPicker(), createProfile(), fillLogin(), firstSignIn(), loseAnswer() (+36 more)

### Community 34 - "jobs"
Cohesion: 0.08
Nodes (25): name, runs-on, name, runs-on, concurrency, cancel-in-progress, group, name (+17 more)

### Community 35 - "modules.py"
Cohesion: 0.08
Nodes (18): main(), reconcile(), uncovered(), check(), check(), all_reports(), cases(), gradle_reports() (+10 more)

### Community 36 - "FactDiscipline.kt"
Cohesion: 0.13
Nodes (4): FactDiscipline, FactDisciplineTest, FactRehearsal, UseCase

### Community 37 - "BoundariesTest"
Cohesion: 0.14
Nodes (16): Camadas: `BoundariesTest`, Como trabalhar, Código: `BoundariesTest`, Front, Módulos: `ModuleGraphTest`, Onde mora cada coisa, Regras, Rotas e autorização: `BoundariesTest` e `PermissionKeysTest` (+8 more)

### Community 38 - "AdministrationController.kt"
Cohesion: 0.11
Nodes (6): AdministrationController, EditedPerson, EditedProfile, NewPerson, NewProfile, currentActor()

### Community 39 - "adr/README.md"
Cohesion: 0.07
Nodes (21): 0005: Uma visão do banco lê outro contexto só pelas visões que ele publica, Consequências, Contexto, Decisão, 0014: A validação do navegador é só apoio: a frase da recusa é da tela, Consequências, Contexto, 0015: O Financeiro é um sistema separado do ERP, com repositório, banco e endereço próprios (+13 more)

### Community 41 - "DomainJsonContractTest.kt"
Cohesion: 0.16
Nodes (5): 0006: O domínio mata ao menos 90% dos mutantes, em cada módulo, Consequências, Contexto, Decisão, DomainJsonContractTest

### Community 43 - "QueryChecks.kt"
Cohesion: 0.10
Nodes (9): 0001: A consulta sai por SQL direto para o tipo da resposta; o comando passa pelo domínio, Consequências, Contexto, Decisão, Customizer, Plan, QueryChecks, Wrapper (+1 more)

### Community 44 - "test_ai_review.py"
Cohesion: 0.12
Nodes (4): AiReviewTest, ApiError, response(), sdk()

### Community 45 - "exports"
Cohesion: 0.07
Nodes (27): exports, ./api/http, ./api/schema, ./commands/tryStorage, ./commands/useIdempotentCommand, ./domain/plural, ./format/dates, ./format/money (+19 more)

### Community 46 - "VocabularyTest.kt"
Cohesion: 0.15
Nodes (3): Vocabulário: `VocabularyTest`, KotlinText, VocabularyTest

### Community 47 - "test_code_rules.py"
Cohesion: 0.13
Nodes (10): analyzed_files(), concept(), constants(), duplicated_constants(), generator_builders(), hand_caps(), number(), pinned_versions() (+2 more)

### Community 48 - "AccessMvc.kt"
Cohesion: 0.09
Nodes (6): AccessWeb, GrantedAccess, RequiredActions, WorkContextController, WorkContextQuery, Module

### Community 49 - "WebErrorsTest.kt"
Cohesion: 0.17
Nodes (4): ErrorBody, ErrorHandler, refusal(), WebErrorsTest

### Community 50 - "ValueJson.kt"
Cohesion: 0.18
Nodes (3): keyedEnums(), ReadLimits, ShownText

### Community 51 - "parties.test.tsx"
Cohesion: 0.06
Nodes (19): status(), @testing-library/react@16.3.2, company, directory, shell(), angela, Answer, Call (+11 more)

### Community 52 - "json"
Cohesion: 0.17
Nodes (11): connect(), constraints(), data_snapshot(), differences(), is_history(), main(), normalize(), rows() (+3 more)

### Community 53 - "DirectoryIdentityTest"
Cohesion: 0.07
Nodes (18): Estrutura, Fim da fundação, Fundação do Lufan Financeiro: plano de implementação, O que mudou durante a execução, Pontos de atenção, Restrições globais, Situação em 16/12/2026, Tarefa 11: regras novas do harness (+10 more)

### Community 54 - "ai_review.py"
Cohesion: 0.14
Nodes (11): answer(), capped(), cause(), comment(), gh(), git(), notice(), publish() (+3 more)

### Community 55 - "QueryLog.kt"
Cohesion: 0.18
Nodes (3): Queries, Query, QueryLog

### Community 56 - "Security.kt"
Cohesion: 0.09
Nodes (3): Security, TenantAuthentication, TrustedIssuers

### Community 57 - "TenantIsolationTest"
Cohesion: 0.15
Nodes (3): RouteSamples, Sample, TenantIsolationTest

### Community 58 - "complexity"
Cohesion: 0.09
Nodes (22): active, allowedComplexity, complexity, CognitiveComplexMethod, LargeClass, LongParameterList, TooManyFunctions, allowedLines (+14 more)

### Community 59 - "MagicNumber"
Cohesion: 0.09
Nodes (22): active, allowedConditions, complexity, ComplexCondition, CyclomaticComplexMethod, active, allowedComplexity, active (+14 more)

### Community 60 - "O que veio e o que saiu"
Cohesion: 0.15
Nodes (6): Como trazer uma correção do ERP, O que veio e o que saiu, Origem da base, Tarefa 2: build e kernel, FilteredQuery, FilteredQueryTest

### Community 62 - "AccessHistory.tsx"
Cohesion: 0.11
Nodes (26): AuditPage, AccessHistory(), HistoryTable(), AccessModule, catalogLabel(), historyLabel(), historyLabels, HistoryNames (+18 more)

### Community 63 - "docs/README.md"
Cohesion: 0.14
Nodes (8): Trabalho no Lufan Financeiro, 0016: A base técnica foi copiada uma vez e segue sozinha, Contexto, Decisão, Checklist, Como foi verificado, O que muda, Lufan Financeiro

### Community 65 - "DirectoryFixture.kt"
Cohesion: 0.12
Nodes (3): Call, DirectoryFixture, Subscriber

### Community 66 - "Regras de negócio"
Cohesion: 0.11
Nodes (16): 0010: Cada módulo do banco tem as próprias migrações e o próprio histórico, só para a frente, Consequências, Contexto, Decisão, Banco, Comando repetido, Datas, Dinheiro, números e texto (+8 more)

### Community 68 - "PartyId"
Cohesion: 0.14
Nodes (7): PartyId, PartySummary, roles(), Party, Conflict, ensureNoConflict(), NotFound

### Community 69 - "PersonAdministrationTest"
Cohesion: 0.07
Nodes (7): AdministrationRulesTest, AdministratorRoleTest, AuthorizationServiceTest, personInput(), profileInput(), PersonAdministrationTest, ProfileAdministrationTest

### Community 71 - "KeycloakDirectory"
Cohesion: 0.27
Nodes (4): KeycloakDirectory, Realm, segment(), unavailable()

### Community 72 - "TenantAddress"
Cohesion: 0.22
Nodes (6): TenantLoginQuery, authUrlOf(), TenantAddress, TenantLogin, TenantLogins, TenantLoginsTest

### Community 73 - "PortContractTest"
Cohesion: 0.18
Nodes (4): Como criar uma feature, Contexto novo, Rodar só o que mudou, PortContractTest

### Community 74 - "TenantAuthenticationTest.kt"
Cohesion: 0.17
Nodes (5): 0008: Cada cliente entra pelo próprio emissor, e a tela pergunta à API onde fica o login, Consequências, Contexto, Decisão, TenantAuthenticationTest

### Community 75 - "Test"
Cohesion: 0.14
Nodes (22): aRequestHoldsOneConnection(), balancesAreCountedInTheDomain(), batchesUseInChunk(), companyRoutesDeclareTheirModule(), companyTravelsAsCompanyId(), controllersOnlyConvert(), debitsHaveACeiling(), decimalsTravelTypedInContracts() (+14 more)

### Community 78 - "SchemaModule"
Cohesion: 0.06
Nodes (8): FinanceSchema, FinanceSchemaTest, RecentUpgradeTest, ServerCollationTest, PlatformSchema, Migrations, SchemaModule, MigrationsTest

### Community 79 - "sonar"
Cohesion: 0.22
Nodes (9): sonar, permissions, contents, id-token, if, name, needs, permissions (+1 more)

### Community 80 - "CompanyProjectionGuardTest.kt"
Cohesion: 0.06
Nodes (13): 0018: A negativa de acesso é gravada na borda da rota: um pedido usa uma conexão por vez, Consequências, Contexto, 3.2 Nomes, CompanyRoutes, company(), CompanyProjectionGuard, Administration (+5 more)

### Community 81 - "Scan"
Cohesion: 0.18
Nodes (5): Call, Invocation, LoopCalls, ClassVisitor, Scan

### Community 83 - "AccessSchemaTest"
Cohesion: 0.07
Nodes (15): Acesso, Autorização, Catálogo de permissões, Dados, Empresa escolhida e sessão, Fatos publicados, Histórico, Login e cliente (+7 more)

### Community 86 - "stryker.config.json"
Cohesion: 0.11
Nodes (17): coverageAnalysis, disableTypeChecks, htmlReporter, fileName, inPlace, jsonReporter, fileName, mutate (+9 more)

### Community 88 - "Money"
Cohesion: 0.15
Nodes (9): 3.1 O que vem do ERP, 3.3 Kernel, 3.4 Acesso, 3.5 Login, 3.6 Harness: o que vem, o que se ajusta e o que é novo, 3.7 O que o legado faz e para onde vai, 3.8 Riscos e o que os impede, 3. Tudo o que muda (+1 more)

### Community 91 - "compilerOptions"
Cohesion: 0.11
Nodes (12): compilerOptions, jsx, lib, module, moduleResolution, noEmit, skipLibCheck, strict (+4 more)

### Community 92 - "reload-tab.test.tsx"
Cohesion: 0.14
Nodes (15): Tarefa 6: endereço do login, holdBack(), Ask, Question, UnsavedDialog(), useUnsavedEdits(), ConfirmDialog(), Props (+7 more)

### Community 93 - "SpringHarnessTest.kt"
Cohesion: 0.13
Nodes (3): Demo, Probe, SpringHarnessTest

### Community 95 - "test_repository.py"
Cohesion: 0.17
Nodes (6): anchors(), broken_links(), DecisionsTest, git(), LinksTest, Repository

### Community 97 - "ValueJsonTest.kt"
Cohesion: 0.18
Nodes (4): Side, LEFT, RIGHT, ValueJsonTest

### Community 98 - "Lufan Financeiro: plano mestre"
Cohesion: 0.20
Nodes (10): 1. Decisões, 2. Arquitetura, 4. Padrão 10/10: os portões, 5. O que muda no ERP, 6. Hospedagem, 7. Fases, 8. Decisões que faltam, Adotadas neste plano, para você rever (+2 more)

### Community 99 - "FakeDirectory"
Cohesion: 0.21
Nodes (9): O que escapava e foi consertado, O que saber, Sabotagens da fundação, FakeDirectory, allow(), createAccount(), createCompany(), createGroup() (+1 more)

### Community 100 - "RouteFixture.kt"
Cohesion: 0.15
Nodes (3): RouteFixture, UnkeyedFixture, OPEN

### Community 104 - "IdentityChange.kt"
Cohesion: 0.27
Nodes (7): emailInUse(), identityInUse(), identityRefused(), identityTaken(), loginInUse(), requireFreeLogin(), IdentityChangeTest

### Community 106 - "AuthorityTest"
Cohesion: 0.12
Nodes (5): 0003: O acesso vale por empresa: administrador, regra pessoal e perfil, e a rota que não se declara é negada, Consequências, Contexto, AccessDecisionsTest, AuthorityTest

### Community 108 - "devDependencies"
Cohesion: 0.13
Nodes (15): devDependencies, openapi-typescript@7.13.0, @playwright/test@1.60.0, @stryker-mutator/core@10.1.1, @types/node@24.19.4, @types/react-dom@19.2.3, typescript@5.9.3, vitest@5.1.2 (+7 more)

### Community 109 - "Operação nova num contexto"
Cohesion: 0.17
Nodes (8): Decisão, Operação nova num contexto, PersonAdministrationService, ProfileAdministrationService, replayedCreation(), replayedEdit(), requireRevision(), staleRecord()

### Community 110 - "kernel/Inputs.kt"
Cohesion: 0.18
Nodes (6): 0013: Todo decimal digitado tem no máximo duas casas, na tela e na API, Consequências, Contexto, Decisão, isMoneyText(), moneyText()

### Community 113 - "Command"
Cohesion: 0.23
Nodes (3): Command, race(), raceAnswers()

### Community 114 - "AccessMvc"
Cohesion: 0.17
Nodes (3): AccessMvc, Json, Tenants

### Community 115 - "HttpPortraitTest.kt"
Cohesion: 0.10
Nodes (7): 0012: Toda regra que dá para reconhecer no código reprova por teste, e cada regra prova que reprova, Consequências, Contexto, Decisão, assertMatchesContract(), sha256(), HttpPortraitTest

### Community 116 - "SystemPortraitTest.kt"
Cohesion: 0.12
Nodes (3): Route, routes(), SystemPortraitTest

### Community 121 - "parties/tsconfig.json"
Cohesion: 0.20
Nodes (9): compilerOptions, composite, emitDeclarationOnly, noEmit, outDir, extends, include, ../../tsconfig.json (+1 more)

### Community 123 - "parties/package.json"
Cohesion: 0.25
Nodes (8): dependencies, @finance/shared@*, exports, @finance/shared, name, private, type, version

### Community 124 - "package-graph.test.ts"
Cohesion: 0.24
Nodes (11): difference(), fixture(), frontend, imports(), json(), Manifest, pack(), packageOf() (+3 more)

### Community 126 - "common.ps1"
Cohesion: 0.35
Nodes (7): Build-Finance(), Frontend(), Initialize-Python(), Invoke-Isolated(), New-Secret(), Start-Finance(), Wait-Endpoint()

### Community 130 - "HarnessSelfTest.kt"
Cohesion: 0.16
Nodes (6): CycleBackFixture, ReceiptStatusFixture, PENDING, CycleFixture, LeakFixture, LooseFixture

### Community 131 - "Tarefa 7: montagem e testes do harness"
Cohesion: 0.21
Nodes (3): Tarefa 7: montagem e testes do harness, FoundationRulesTest, ClientAddress

### Community 133 - "with"
Cohesion: 0.17
Nodes (12): with, args, cache, cache-dependency-path, distribution, fetch-depth, if-no-files-found, java-version (+4 more)

### Community 135 - "environment"
Cohesion: 0.18
Nodes (11): environment, DB_MIGRATE_PASSWORD, DB_MIGRATE_USER, DB_PASSWORD, DB_URL, DB_USER, FINANCE_DEMO, FINANCE_DEMO_ISSUER (+3 more)

### Community 136 - "JavaClasses"
Cohesion: 0.20
Nodes (14): Consequências, contextsHaveNoCycles(), contextsSeeEachOtherOnlyThroughTheirApi(), enumsCarryAStableKey(), everyRouteDeclaresItsAuthorization(), handlers(), httpStaysInWebAdapters(), layersPointInward() (+6 more)

### Community 137 - "Persona"
Cohesion: 0.20
Nodes (9): auth(), Persona, ADMINISTRATOR, ANONYMOUS, OTHER_ADMINISTRATOR, READER, RESTRICTED, UNGRANTED (+1 more)

### Community 138 - "coverage"
Cohesion: 0.50
Nodes (4): name, needs, runs-on, coverage

### Community 142 - "TaxDocument"
Cohesion: 0.15
Nodes (7): 0021: O documento aceita CNPJ com letras, Consequências, Contexto, Decisão, Fontes, TaxDocument, TaxDocumentTest

### Community 143 - "integration"
Cohesion: 0.50
Nodes (4): name, needs, runs-on, integration

### Community 147 - "environment"
Cohesion: 0.20
Nodes (10): FINANCE_DIRECTORY_SECRET, JAVA_OPTS_KC_HEAP, KC_HOSTNAME, KC_HTTP_RELATIVE_PATH, WEB_ORIGIN, command, environment, image (+2 more)

### Community 149 - "Pontos de atenção"
Cohesion: 0.20
Nodes (10): Fase 2, gestão: plano de implementação, Fim da fase, Os números, por definição, Pontos de atenção, Restrições globais, Tarefa 1: portas de leitura de Títulos e Tesouraria, Tarefa 3: fluxo de caixa, Tarefa 4: painel (+2 more)

### Community 151 - "AdministrationFixture"
Cohesion: 0.27
Nodes (4): AdministrationFixture, PublisherFixture, UngatedFixture, WholeUngatedFixture

### Community 156 - "lint-rules.test.ts"
Cohesion: 0.29
Nodes (5): eslint@10.15.0, eslint, rules(), untyped, eslint

### Community 157 - "scripts"
Cohesion: 0.20
Nodes (10): scripts, api:types, build, dev, e2e, format, lint, mutation (+2 more)

### Community 158 - "access/tsconfig.json"
Cohesion: 0.20
Nodes (9): compilerOptions, composite, emitDeclarationOnly, noEmit, outDir, extends, include, ../../tsconfig.json (+1 more)

### Community 159 - "app/package.json"
Cohesion: 0.21
Nodes (11): dependencies, @finance/access@*, @finance/parties@*, @finance/shared@*, @finance/shared, name, private, type (+3 more)

### Community 160 - "app/tsconfig.json"
Cohesion: 0.20
Nodes (9): compilerOptions, composite, emitDeclarationOnly, noEmit, outDir, extends, include, ../../tsconfig.json (+1 more)

### Community 161 - "env"
Cohesion: 0.40
Nodes (5): BASE, NEEDS, PR_NUMBER, SONAR, env

### Community 162 - "e2e"
Cohesion: 0.20
Nodes (10): name, needs, runs-on, strategy, evidence, stage, e2e, include (+2 more)

### Community 164 - "Pontos de atenção"
Cohesion: 0.11
Nodes (16): 0007: Dinheiro tem duas casas em todo o sistema e viaja como texto, Consequências, Contexto, Decisão, Fase 1, núcleo: plano de implementação, Fim da fase, Pontos de atenção, Restrições globais (+8 more)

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
Nodes (8): Dados, Fatos publicados, Parceiros, Regras de negócio, Rotas, Telas e ações, Tarefa 10: Parceiros, o primeiro módulo completo, search()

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

### Community 189 - "frontend/package.json"
Cohesion: 0.16
Nodes (13): dependencies, keycloak-js@26.2.0, react@19.2.4, react-dom@19.2.4, prettier@3.10.1, name, private, type (+5 more)

### Community 190 - ".prettierrc.json"
Cohesion: 0.33
Nodes (5): endOfLine, printWidth, semi, singleQuote, trailingComma

### Community 191 - "run"
Cohesion: 0.34
Nodes (16): steps, steps, steps, steps, steps, steps, steps, steps (+8 more)

### Community 192 - "True"
Cohesion: 0.33
Nodes (6): types, branches, True, pull_request, push, workflow_dispatch

### Community 193 - "db"
Cohesion: 0.40
Nodes (5): command, image, ports, volumes, db

### Community 194 - "web"
Cohesion: 0.40
Nodes (5): web, depends_on, image, ports, volumes

### Community 196 - "0011: Um módulo do Gradle e um pacote do npm por contexto; os outros só veem o `-api`"
Cohesion: 0.40
Nodes (4): 0011: Um módulo do Gradle e um pacote do npm por contexto; os outros só veem o `-api`, Consequências, Contexto, Decisão

### Community 201 - "Consequências"
Cohesion: 0.29
Nodes (4): 0009: O comando trava o que decide antes de ler e grava tudo ou nada, Consequências, Contexto, RevisionTest

### Community 203 - "Mapa de comportamento"
Cohesion: 0.50
Nodes (4): Arquivos, Formato, Mapa de comportamento, Quando a mudança traz algo novo

## Knowledge Gaps
- **47 isolated node(s):** `OPEN`, `ANONYMOUS`, `UNKNOWN`, `UNGRANTED`, `READER` (+42 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 1018 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **74 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Operação nova num contexto` connect `Operação nova num contexto` to `LedgerTest`, `JdbcParties.kt`, `uuid`, `CompanyId`, `Actor`, `ensure`, `Permission`, `TaxDocument`, `PartyController.kt`, `Keyed`, `domain-access.test.ts`, `AuthorizationServiceTest.kt`, `ResponseContractTest.kt`, `DomainJsonContractTest.kt`, `.monthly`, `TenantIsolationTest`, `CompanyFieldProjectionTest`, `ContractTest.kt`, `PartyId`, `PortContractTest`, `Money`, `HttpPortraitTest.kt`?**
  _High betweenness centrality (0.120) - this node is a cross-community bridge._
- **Are the 9 inferred relationships involving `CompanyId` (e.g. with `Tipos e textos: `BoundariesTest`` and `0004: `CompanyId`, `GroupId` e `Actor` em todas as assinaturas; texto só na borda`) actually correct?**
  _`CompanyId` has 9 INFERRED edges - model-reasoned connections that need verification._
- **What connects `OPEN`, `ANONYMOUS`, `UNKNOWN` to the rest of the system?**
  _47 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `HarnessSelfTest` be split into smaller, more focused modules?**
  _Cohesion score 0.058678611422172455 - nodes in this community are weakly interconnected._
- **Why does `O que foi sabotado` connect `ContractTest.kt` to `CompanyFieldProjectionTest`, `LedgerTest`, `FakeDirectory`, `BoundariesTest`, `TableOwnershipTest`, `PartyTest`, `PartyRacesTest.kt`, `test_code_rules.py`, `ModuleGraphTest`, `TenantIsolationTest`?**
  _High betweenness centrality (0.114) - this node is a cross-community bridge._
- **Are the 5 inferred relationships involving `Actor` (e.g. with `Tipos e textos: `BoundariesTest`` and `0004: `CompanyId`, `GroupId` e `Actor` em todas as assinaturas; texto só na borda`) actually correct?**
  _`Actor` has 5 INFERRED edges - model-reasoned connections that need verification._
- **Should `UserAdministrationTest` be split into smaller, more focused modules?**
  _Cohesion score 0.08207282913165266 - nodes in this community are weakly interconnected._