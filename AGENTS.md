# Trabalho no Lufan Financeiro

Comece pelo [plano mestre](docs/plano-mestre.md) e pelo [plano da fundação](docs/plano-fundacao.md). A [origem da base](docs/origem-da-base.md) diz de onde veio o código comum.

## Como trabalhar

- O código cumpre todas as regras abaixo. Mudança nova não abre exceção nem cala uma regra: se ela atrapalha, um ADR a revê.
- Código em inglês. Tela, mensagens, documentos e commits em português. O repositório é público: nenhum segredo e nenhum dado de servidor, de cliente ou de pessoa real. A exceção é do [ADR 0030](docs/adr/0030-o-servidor-busca-a-versao-aprovada-no-staging.md): o endereço público e os nomes de instalação (realm, portas locais, pastas, serviços) podem; senha, token, chave, IP e dado de cliente, nunca.
- O teste vem antes do código. Uma regra nova traz, no `HarnessSelfTest`, o exemplo que ela reprova, e uma linha neste arquivo.
- Use o PowerShell 7. `./scripts/setup.ps1` prepara a cópia. `./scripts/up.ps1` sobe o sistema com a demonstração em `http://localhost:18090`, e `./scripts/down.ps1` o desliga; com `-Volumes`, apaga também os dados.
- `./scripts/verify.ps1` confere tudo o que o CI confere, menos o Sonar. Um estágio só: `-Stage Fast` (sem Docker; roda antes de cada push), `Integration`, `Portraits`, `E2E` ou `Operations`.
- O [grafo do projeto](graphify-out/GRAPH_REPORT.md) mostra quem chama o quê: `python -m graphify query "<pergunta>"`. Ele é refeito uma vez por PR, com `python -m graphify update .`, na branch de integração e antes de pedir revisão, e não a cada commit. Nenhum teste cobra isso: na dúvida, vale o código.
- Uma suíte só: `./gradlew test -PtestSuite=architecture` (ou `unit`). Mutação do domínio: `./gradlew pitest --continue -PmutationThreshold=90` e, em `frontend/`, `npm run mutation`.

## Onde mora cada coisa

- `platform/`: o núcleo (`kernel`), a persistência, a borda web e o acesso. `finance/app`: a aplicação e os testes do sistema inteiro.
- Um contexto tem o módulo `-api`, que os outros podem usar (`finance/parties-api`), e o da implementação (`finance/parties`), com as camadas `domain`, `application`, `adapters/persistence` e `adapters/web`, as migrações em `db/finance`, numa sequência só para todos os contextos do negócio, e um pacote em `frontend/packages/`. O passo a passo está em [como criar uma feature](docs/como-criar-feature.md).

## Regras

Cada linha diz o que a regra protege. O nome é o do teste que reprova.

### Módulos: `ModuleGraphTest`

- `platformNeverDependsOnFinance`: a plataforma não depende de nenhum módulo do Financeiro. Do negócio ela só tem os nomes: o catálogo de permissões, os módulos das rotas e as operações que entram no histórico.
- `contextsMeetOnlyThroughTheirApi`: um módulo só alcança outro contexto pelo `-api` dele.
- `apiModulesStayPlain`: um `-api` depende só do kernel e de outros `-api`, sem Spring.
- `onlyTheAppDependsOnImplementations`: só `finance:app` junta as implementações.
- `declaredDependenciesAreTheImportedOnes`: a dependência declarada é a importada, sem sobra nem falta.
- `everyModuleHoldsCodeOfItsOwnPackages`: todo módulo tem código, e só dos pacotes dele.
- `contractsAndFilesStaySmall`: módulo `-api` e arquivo Kotlin de produção têm até 250 linhas de código.

### Camadas: `BoundariesTest`

- `contextsSeeEachOtherOnlyThroughTheirApi`: uma classe só usa a `api` de outro contexto.
- `contextsHaveNoCycles`: os contextos não dependem um do outro em círculo.
- `layersPointInward`: toda classe de um contexto mora numa das quatro camadas, e o domínio não conhece Spring, JDBC nem JSON.
- `sqlStaysInPersistenceAdapters`: SQL só em `adapters/persistence`.
- `httpStaysInWebAdapters`: HTTP só em `adapters/web`.
- `controllersOnlyConvert`: o controller converte e repassa, sem decidir nem calcular.
- `mappersOnlyReadColumns`: o repositório lê colunas, e quem decide é o domínio.
- `refusalsAreBornInTheDomain`: a recusa de uma regra de negócio nasce no domínio.
- `balancesAreCountedInTheDomain`: a conta de saldo mora no domínio, e não no serviço.

### Transações, comandos e consultas: `BoundariesTest`

- `transactionsBelongToUseCases`: `@Transactional` só em `application`.
- `aRequestHoldsOneConnection`: um pedido nunca segura uma conexão enquanto pede outra.
- `readsNeverWrite`: todo caso de uso chamado por um `GET` é `readOnly = true`. `ReadOnlyTransactionTest` prova que o banco então recusa a gravação.
- `debitsHaveACeiling`: a baixa de saldo confere o teto no próprio `update`.
- `noQueryInALoop`: nenhuma consulta dentro de laço.
- `batchesUseInChunk`: o lote de ids usa o `IN_CHUNK`.
- `sqlNumbersHaveNames`: número dentro do SQL é parâmetro ou constante com nome.
- `administrationCommandsCloseThroughTheGate`: todo comando da administração termina em `AdministrationGate.done`, que audita e publica juntos.
- `onlyTheGatePublishesAccessFacts`: só o portão publica fatos do acesso.

### Rotas e autorização: `BoundariesTest` e `PermissionKeysTest`

- `everyRouteDeclaresItsAuthorization`: toda rota exige uma ação, chama o `Authorizer` ou se declara pública ou da própria conta.
- `companyRoutesDeclareTheirModule`: o controller das rotas de empresa declara o módulo com `@CompanyRoutes`.
- `routesReceiveEnumKeysAsText`: a rota recebe a chave do enum como texto.
- `reportsNameTheirRegime`: toda resposta de relatório diz o regime em que conta (`regime: Regime`).
- `everyPermissionLiteralIsInTheCatalog`: toda permissão citada existe no catálogo.
- `theFrontTypesListEveryKeyTheBackSends`: o contrato lista as chaves que o back manda.

### Tipos e textos: `BoundariesTest`

- `enumsCarryAStableKey`: o enum trafega pela chave, e não pelo nome em Kotlin.
- `companyTravelsAsCompanyId`: a empresa trafega como `CompanyId`, e quem age, como `Actor`.
- `moneyTravelsTypedInContracts`: dinheiro é `Money` nos contratos, e taxa tem tipo próprio.
- `decimalsTravelTypedInContracts`: nenhum `BigDecimal` nos contratos.
- `moneyIsRoundedInTheKernel`: só o kernel arredonda e divide dinheiro.
- `moneyTextLivesInTheKernel`: só o kernel confere o dinheiro digitado.
- `screenTextStaysOutOfTheBack`: texto de tela não é montado no domínio nem no serviço.
- `kernelHelpersAreReused`: o erro usa o atalho do kernel.

### Vocabulário: `VocabularyTest`

- `neutralVocabulary`: nenhum nome em Kotlin, SQL ou CSS vem da fábrica ou do sistema de origem. Os do TypeScript quem confere é o ESLint, com a mesma lista, `frontend/factory-words.json`.
- `overdueIsDerived`: o vencido é calculado na leitura, e nunca é coluna, valor ou chave de enum.

### Código: `BoundariesTest`

- `noNotNullAssertion`: nenhum `!!`.
- `lintIsNeverSilenced`: nenhum `@Suppress`.
- `docsSitOnTheirDeclaration`: o KDoc fica na declaração que ele descreve.
- `springFreeTestsAreTagged`: teste sem Spring leva a tag da suíte dele.
- `everyRuleHasASelfTest`: toda regra tem no `HarnessSelfTest` o exemplo que ela reprova, e uma linha neste arquivo.

### Banco: `TableOwnershipTest` e `MigrationLayoutTest`

- `everyTableHasExactlyOneOwner`: toda tabela tem um contexto dono.
- `onlyTheOwnerQueriesItsTables`: só o dono consulta a tabela.
- `onlyTheOwnerChangesItsTables`: só as migrações do dono citam a tabela, a visão ou o gatilho. O nome é para sempre de quem o criou, mesmo depois de excluído. Passam a chave estrangeira, o corpo de uma visão (a regra das visões o confere) e, na demonstração, o destino do `insert into`.
- `eachModuleCreatesOnlyItsOwnTables`: cada módulo cria só as suas, e a plataforma não aponta para as dos outros.
- `viewsReadOtherContextsOnlyThroughPublishedViews`: uma visão só lê de outro contexto o que ele publica.
- `everyModuleNumbersItsMigrationsWithoutGapsOrRepeats`: as migrações de um módulo seguem a sequência.
- `everyMigrationFolderIsRegistered`: toda pasta de migrações tem um `SchemaModule`.
- `theCollationCallbackIsTheOnlyFileOutsideTheModules`: fora das pastas dos módulos só há o callback da collation.

### Com o banco no ar: estágio `Integration`

- `ledgersAreAppendOnly`, no `LedgerTest`: toda tabela cresce com o uso, menos o cadastro pequeno marcado em `bounded`. A que cresce é lançamento, e o banco recusa alterar e apagar nela, menos a marcada como editável. A regra lê os gatilhos e as chaves do banco que as migrações deixaram, e confere que toda marca é de uma tabela dele e que as regras leram todas as dele nas migrações.
- `everyProtectedFieldChangesTheAnswer`, no `ProtectedFieldsTest`: toda rota de um módulo responde diferente a quem só não tem a permissão de um campo protegido (`<módulo>.data.<campo>`). As rotas e as permissões são descobertas. Ela confere que a resposta muda, e não que todo o protegido sumiu: isso é do teste de campos de cada contexto.
- `QueryChecks`: nenhuma requisição repete a mesma leitura (`noQueryPerRow`), e toda leitura de tabela que cresce consegue usar um índice: o que só aparece como possível não conta (`readsUseAKey`). A escolha do banco pelo custo, com o volume real, fica fora da regra: é o caso da `V7__treasury_index_movement_day.sql`.
- `FactDiscipline`: o fato só sai depois da gravação, e a repetição de um comando não o publica de novo.
- `RaceRoutes`: o teste que declara uma corrida com `@Races` faz mesmo correr as rotas dela.
- `SpringHarnessTest`: as conferências de leitura e de corrida estão ligadas.
- `TenantIsolationTest`: um cliente não alcança nada do outro.
- `PortContractTest`: toda porta publicada responde como quem a consome espera.
- `ContractTest` e `ResponseContractTest`: o `docs/openapi.json` descreve as rotas, os corpos e as respostas que a API tem, com o 401 e o 503 do login em toda rota que o pede, e a edição sem um dos campos é recusada.
- `DomainJsonContractTest`, da suíte `unit`: o JSON do que cada rota devolve só muda de propósito.
- `EnumColumnsTest`: toda coluna de enum aceita exatamente as chaves do enum dela.
- `SystemPortraitTest` e `HttpPortraitTest`: rotas, beans, permissões, respostas e número de consultas só mudam com o retrato revisado.
- `scripts/upgrade.ps1`: a versão nova sobe sobre o banco da anterior sem perder registro.

### Front

- `frontend/eslint.config.js`, provado por `lint-rules.test.ts`: conta e texto de dinheiro só em `@finance/shared`, rede e armazenamento do navegador só pela porta de cada um, arquivo de até 200 linhas, nenhum número solto, nenhum nome da fábrica, nenhum `!` e nenhum comentário que cale uma regra.
- `shared.test.tsx`: a tela chama quem acessa de pessoa, e nunca de usuário; toda tabela rola na própria caixa; o campo recusado tem um estilo só, o do `base.css`; as cores do tema têm contraste.
- `server-texts.test.ts`: a recusa que um teste de tela simula, e a que a tela reconhece, é uma frase que o servidor diz.
- `page-spacing.spec.ts`: o estilo de cada tela vem depois do `base.css` também no sistema compilado.
- `portrait.spec.ts`: os textos, botões, colunas e campos de cada tela só mudam com o retrato revisado. Data e contagem vão em `<time>` e `<data>`: fora deles, o número do dia entra no retrato.
- `scripts/check_onboarding.py`, no estágio `Operations`: o cadastro de um cliente do ERP, rodado duas vezes num Keycloak e num MariaDB de verdade, não muda nada do ERP, e o Keycloak recusa com 403 o diretório que tenta mudar uma pessoa.
- `operations/parties.spec.ts`, no estágio `Operations`: a API derrubada e o banco refeito com a cópia não perdem cadastro confirmado, e o pedido reenviado não duplica.
- `package-graph.test.ts`: um contexto só usa outro pelo `index.ts` dele, e a dependência declarada é a importada.

### Scripts e qualidade

- `scripts/test_code_rules.py`: constante com um lar só, teto de mensagem vindo do kernel, versão de dependência só no catálogo do Gradle e nenhum comentário que cale o Sonar.
- `scripts/test_infrastructure.py`: nenhum deploy sem a variável `DEPLOY_ENABLED`, sem a verificação inteira ou, na produção, sem o staging; ação do CI fixada pelo commit, nenhum pacote baixado fora do `package-lock.json`, o texto de um PR que nunca vira comando, a verificação final à espera de todos os jobs, que só perdoa o Sonar desligado, a mutação com todos os módulos de domínio, medidos também depois de um abaixo do piso, e todos os pacotes do front, o Sonar com todos os módulos e os relatórios deles, o endereço da conexão no histórico, a página própria para o login fora do ar, a página que só fala com o próprio endereço e com o login declarado, a volta do login só para a raiz, o escopo do diretório no Keycloak, o login e o e-mail que só o sistema muda nele e nenhuma variável deixada no terminal.
- `scripts/test_onboard_tenant.py`: o cadastro de um cliente do ERP dá ao diretório só papéis de leitura e à página um token sem papéis, recusa antes de gravar, só grava com `--apply`, não cria realm, pessoa nem senha, não toca nos clientes do ERP, não mostra segredo e, repetido, só cria o que falta.
- `scripts/test_deploy_release.py`: a versão nova só fica no ar se a API responder pronta; a que falha ou para no meio devolve a anterior; a primeira só entra numa pasta pública vazia e, se falhar, a deixa vazia; nenhum valor de um ambiente é do outro nem do ERP.
- `scripts/test_package_release.py` e `scripts/test_pull_release.py`: o pacote tem a API inteira e só o que a página publica; o servidor só aceita o pacote do próprio ambiente, de um push na `master` deste repositório, com o resumo que o GitHub registrou; e o ensaio completo, de instalar a voltar atrás.
- `scripts/test_public_release.py` e `scripts/test_merged_release.py`: o job só termina com o recibo do próprio pacote, os arquivos iguais aos verificados, os cabeçalhos de segurança e o `http://` que leva ao `https://`; a produção para se o staging já tem outra versão; e só o merge de um PR é publicado.
- `scripts/test_server_files.py` e `scripts/test_backup.py`: os arquivos de `infra/` que vão para o servidor usam os valores do `deploy_release.py`, nada do ERP e os cabeçalhos do `nginx.conf`; o Apache de verdade, no CI, recusa outro endereço, leva quem chega sem HTTPS para ele, só repassa `/api/` e manda os cabeçalhos em `/` e `/index.html`, sem os herdados do ERP; e a cópia do banco só apaga as próprias, depois de uma nova que terminou.
- `scripts/test_repository.py`: nada privado entra no git, e todo link entre os documentos leva a um arquivo ou pasta e a um título que existem.
- `scripts/inventory.py`: nenhum teste some nem fica pulado, o novo entra em `docs/qa/testes.txt`, e toda rota de comando tem teste de concorrência.
- `scripts/acceptance.py`: todo contexto tem cenário de aceite, e todos passaram.
- `scripts/behavior_map.py`, no fim do `All` e na verificação final do CI: toda rota, permissão, página e fato está no [mapa de comportamento](docs/comportamento/README.md), uma vez só, e toda prova citada passou nesta execução.
- `scripts/catalog.py`, no `Fast` e no CI: toda dependência está no [catálogo de versões](docs/versoes.md), com a versão dos arquivos de lock.
- `scripts/coverage.py`: 90% de linhas e de ramos em cada módulo, no total e no que mudou.
- `scripts/check_test_results.py`: nenhuma execução passa com teste falho, pulado ou ausente.
- `scripts/advisories.py`: nenhuma dependência com aviso de segurança alto ou crítico.
- `ktlint`, `detekt` e `ruff`: estilo, tamanho e complexidade.
- `detektLayers`, tarefa do Gradle que roda com o `detekt`: fora do domínio, o código quase não tem ramos.
- Mutação: o domínio mata ao menos 90% dos mutantes.
