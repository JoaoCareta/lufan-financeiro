# Como criar uma feature

O molde é Parceiros: `finance/parties-api`, `finance/parties` e os testes `Part*Test`; nas telas, `frontend/packages/parties`, `tests/parties.test.tsx` e `e2e/parties.spec.ts`. Copie a forma dele; nada aqui pede um arquivo que ele não tenha. Escreva primeiro o teste que reprova, e depois o código.

A maior parte dos esquecimentos reprova sozinha, com uma mensagem que diz o que falta. Onde nada reprova, está dito.

## Operação nova num contexto

Um campo, uma rota ou uma regra num contexto que já existe, de dentro para fora:

1. **Regra, no `domain`**, com teste `@Tag("unit")`. Cada valor digitado é um tipo com construtor privado e uma fábrica `of`, que limpa, confere e recusa (`PartyName`, `TaxDocument`). O agregado não tem setter: cada comportamento devolve o estado seguinte, e a edição confere antes a revisão lida (`requireRevision` em `Party.change`). As recusas de uma regra nascem aqui, com `ensure` e `conflict` do kernel; em outra camada, `refusalsAreBornInTheDomain` reprova. Antes de criar um tipo, veja os do kernel: `Text`, `Email`, `Money`, `BusinessDate`, `DueDate`, `Search`, `Page`.
   - Uma transição com regra, permissão ou valor próprio é um método próprio do agregado e um comando próprio, com a rota dele: num título, liquidar, estornar e cancelar. A situação que só acompanha o cadastro, como a do parceiro inativo, vai na edição.
2. **Caso de uso, na `application`**, que só coordena:
   - o comando recebe a concessão (`CompanyAccess`), trava a empresa (`CompanyLock`), lê (o registro que não existe é `notFound`, aqui mesmo), chama a regra, grava, audita o que é sensível (`OperationAudit`, sem dado pessoal no detalhe; o contexto dá o nome dos registros dele pela porta `RecordNames`, para o histórico não mostrar o id) e, por último, publica o fato;
   - a consulta fica noutra classe, com `@Transactional(readOnly = true)`, e devolve um tipo próprio da tela (`PartyView`), nunca o agregado;
   - o campo novo da resposta é protegido? Se for, ele só sai com a permissão (`takeIf { seesContacts }`). `CompanyFieldProjectionTest` reprova o campo que sai para quem só consulta, até alguém o pôr na lista dos abertos ou na dos protegidos. Noutro contexto, `everyProtectedFieldChangesTheAnswer` reprova sozinha a rota do módulo que responde igual sem a permissão do campo. Ela não vê a resposta que esconde um campo e mostra outro, nem o campo de um módulo mostrado na rota de outro: por isso o contexto que protege um campo leva também o próprio teste igual a esse, e a falta dele **nada reprova**;
   - a criação recebe um `requestId` e começa por `replayedCreation`; a edição recebe a revisão lida, começa por `replayedEdit` e a entrega ao agregado. O que é o mesmo pedido, o agregado diz (`Party.replays`), comparando tudo o que ele manda: o campo esquecido ali confirmaria uma edição que não foi gravada, e isso **nada reprova**. Um comando que exclui responde à repetição como à primeira vez, só a quem excluiu (`AdministrationGate.requireRemoved`, no Acesso).
3. **Banco**, se a tabela muda: uma migração nova em `finance/app/src/main/resources/db/finance`, `V<n>__<contexto>_<o_que_muda>.sql`. O contexto no nome é o dono da tabela, e só as migrações dele a citam. As dos outros só apontam a chave estrangeira para ela e leem, numa visão, o que ele publica: `onlyTheOwnerChangesItsTables` reprova o resto, até a coluna com o mesmo nome. Nunca edite uma migração que já está na `master`. Toda chave leva `company_id`, e todo comando SQL o compara. O registro volta pelas fábricas do domínio dentro de `rehydrated`: a regra que aperta leva na mesma migração a correção dos dados gravados. Uma coluna `enum` nova entra no mapa do `EnumColumnsTest` com o enum dela, e o teste reprova até entrar. O valor novo de um enum leva a migração da coluna: a diferença reprova ali também.
   - Toda tabela nova conta como a que cresce com o uso, e essa é lançamento: só aceita inclusão, com os dois gatilhos que recusam alterar e apagar (modelo: `removed_record`, em `V3__platform_triggers.sql`). Se a linha muda, como a de um cadastro, marque a tabela em `EDITABLE`, no `LedgerTest`. Sem uma coisa nem outra, `ledgersAreAppendOnly` reprova.
4. **Rota, em `adapters/web`**, que só converte. Quem escreve leva `@RequiresAction`; quem lê e esconde campo leva `@ScopedProjection` e pergunta ao `Authorizer` na consulta. Um enum chega na rota como texto e vira tipo no domínio (`PartyFilter`).
5. **Contrato**: a rota e os esquemas em `docs/openapi.json`, e `npm run api:types` em `frontend/`. Toda rota que pede login declara o 401 e o 503 dele. Sem a rota, ou sem eles, `ContractTest` reprova; sem os tipos, o estágio `Fast`. O corpo que a rota lê tem uma classe própria em `Bodies.kt`, com os mesmos campos do contrato, os mesmos obrigatórios e os mesmos que aceitam nulo: `ContractTest` compara os dois, por dentro também. Uma edição nomeia todo campo, e o opcional sem valor vai nulo: no esquema ele é obrigatório e `nullable`, e no corpo leva `@param:JsonProperty(required = true)` (`EditedParty`). Supor o que falta apagaria o gravado, e `anEditNamesEveryField` reprova: ele manda o corpo de exemplo da rota sem um campo de cada vez e espera a recusa.
6. **Testes de banco**, em `finance/app/src/test/kotlin/finance`: o fluxo e as recusas pela rota, o reenvio de cada comando sem dobrar histórico nem fato (`PartiesTest`), a mesma coisa por outra empresa, e cada comando correndo contra uma repetição ou um rival (`@Tag("concurrency")` com `@Races`). Faltando:
   - o teste que pede a segunda página de cada lista paginada nova, **nada reprova**: o `readsUseAKey` só confere os cursores que algum teste usa. O `pageByName` é só dos cadastros: em `title` e `cash_movement`, ele releria todas as páginas anteriores, e nenhum teste o recusa;
   - a corrida, `python scripts/test_inventory.py` diz qual rota;
   - a resposta de cada rota no `ResponseContractTest`, a própria classe diz qual;
   - a amostra da rota em `RouteSamples`: o `{id}` de um registro do `seed/demo`, que o `HttpPortraitTest` cobra, e, se ela grava, um corpo que a validação aceite, que o `TenantIsolationTest` cobra.
7. **Mapa**: as linhas da rota, da regra e do fato em `docs/comportamento/<contexto>.md`, cada uma com o teste que a prova. `python scripts/behavior_map.py` diz o que falta.
8. **Retratos**: `./scripts/verify.ps1 -Stage Portraits -Update` grava o que o sistema responde agora. Leia a diferença no git: ela é o que mudou para quem usa a API, e só o esperado pode estar ali. O que a rota nova devolve entra também em `domain-json.txt`: apague-o e rode o `DomainJsonContractTest` duas vezes.
9. **Tudo**: faça o commit e rode `./scripts/verify.ps1 -Stage All`. O teste novo ainda não está no inventário e reprova no fim; com o resto verde, `python scripts/inventory.py --update` o põe lá.

Permissão nova: a constante em `Permission`, o nome e o que ela exige em `PermissionCatalog`, e a chave no tipo `PermissionKey` do `openapi.json`. Operação sensível nova: a constante em `AuditedOperation` e o nome dela em `frontend/packages/access/src/domain/history.ts`.

## Contexto novo

Além do que está acima:

| Passo | Se faltar |
|---|---|
| `finance/<contexto>-api` com o `build.gradle.kts` (`finance.kotlin`) e só o que outro contexto usa: o id, um resumo, a porta e o fato | nada reprova até alguém precisar; nasça pequeno |
| `finance/<contexto>` com o `build.gradle.kts` (`finance.spring`) e os pacotes `domain`, `application`, `adapters/persistence` e `adapters/web` | `BoundariesTest` reprova outra camada |
| `include` dos dois em `settings.gradle.kts` | o Gradle não acha o projeto que `finance/app` declara |
| os dois em `finance/app/build.gradle.kts` | `ModuleGraphTest` diz "não junta" |
| os locks: `./gradlew :finance:<contexto>-api:dependencies :finance:<contexto>:dependencies :finance:app:dependencies --write-locks` | o módulo não compila |
| `@CompanyRoutes` no controller, com o módulo em `CompanyModule` e as permissões no catálogo | a rota nega todos, e `BoundariesTest` reprova |
| a porta da `api` no construtor do `PortContractTest`, com o contrato dela conferido | `everyPublishedPortIsExercisedHere` reprova |
| registros de exemplo numa migração nova em `seed/demo`, inventados e em mais de uma empresa | nada reprova se a rota não tem `{id}` |
| os cenários de aceite em `scripts/acceptance.py` | o próprio script reprova o contexto sem cenário |
| `docs/comportamento/<contexto>.md`, com a linha ``Contexto: `<pacote>`.`` | `python scripts/behavior_map.py` reprova |
| os termos em `docs/glossario.md` | **nada reprova**: é com quem revisa |

O que não tem passo, porque é descoberto: a pasta `db/finance` já é um módulo do banco, o dono da tabela vem do nome da migração, a tabela nova já entra na conferência de leitura sem chave, e a cobertura, a mutação, as regras de arquitetura e o isolamento entre empresas valem para o módulo e para a rota assim que existem.

## Telas

Os tipos vêm do contrato, e as peças, de `@finance/shared`. A tela não repete regra do servidor: só formata, limita o tamanho e avisa antes de enviar.

| Passo | Se faltar |
|---|---|
| `frontend/packages/<contexto>` com o `package.json` (`@finance/<contexto>`, que exporta só `./src/index.ts`) e o `tsconfig.json`; depois, `npm install` em `frontend/` | `package-graph.test.ts` reprova, e o CI recusa o lock antigo |
| o pacote nas `references` de `frontend/tsconfig.json` e `tsconfig.test.json`, e nas `references` e no `package.json` de `packages/app` | `package-graph.test.ts` cobra o `app`; nos outros dois, **nada reprova** |
| a rota em `shared/src/navigation/routes.ts`, com o id aberto e `editing` no endereço | sem `editing`, o Voltar pula o formulário, e o envio sem resposta não reaparece depois de recarregar |
| a leitura dela em `app/src/navigation.ts`, o item em `app/src/menu.ts`, com a permissão de abrir, e a tela em `app/src/pages.tsx` | os dois de rota não compilam; sem o item, ninguém chega à tela |
| `domain/` com o que é puro: nomes, máscaras e o filtro, com teste | a mutação (90%) reprova o que ninguém confere |
| `queries.ts` e `commands.ts`: os caminhos e os corpos, com os tipos do contrato | o corpo sem um campo não compila |
| a lista com `usePagedRead`, e o filtro guardado na tela de fora, para voltar da ficha como estava | **nada reprova**: o Voltar devolve a lista sem a busca |
| três estados sem dados: cadastro vazio e nada encontrado, numa região `role="status"` que nunca sai da tela, e leitura que falhou (`ReadError`) | **nada reprova** |
| o formulário com `EntryForm`: um `command` por registro, sem a forma de uma permissão (`edit-party/<id>`), `cited` em cada campo, `reload` na edição e a revisão num campo `hidden` | `PermissionKeysTest` reprova o nome `parties.alguma`; sem `cited`, a recusa sai no fim do formulário; sem a revisão escondida, o envio pendente pode ir com outra |
| inativar e reativar com `SituationCommand`; outro comando sem campos, com `EntryForm`, `ask` com o efeito e uma `key` que muda a cada confirmação | **nada reprova**: ele vai sem perguntar; sem a `key`, a confirmação aparece duas vezes |
| o que a pessoa vê e faz decidido por `usePermission`, com o texto de quem não vê no lugar do campo vazio | **nada reprova**: o nulo de quem não tem permissão parece dado que falta |
| estilo do `base.css`, em que todo `<section>` é um cartão; a tabela dentro de `.table-scroll`, com `role="region"`, nome e `tabIndex={0}` | `shared.test.tsx` reprova a tabela solta e a classe que ninguém usa |
| `tests/<contexto>.test.tsx`: dois cliques com um envio só, cada recusa no campo dela, o servidor fora do ar, a resposta perdida que o reenvio confirma, também depois de sair e voltar, o conflito de revisão, a resposta que chega depois de sair e cada permissão | a cobertura (90% por pacote) reprova só o código que não roda |
| a recusa que um teste de tela simula, com `refuse` ou `said` de `tests/support/serverTexts.ts`: a frase é a do código do servidor | `server-texts.test.ts` reprova a recusa montada à mão e o `cited` que não reconhece frase nenhuma; a frase que o servidor não diz reprova o próprio teste |
| `e2e/<contexto>.spec.ts`, com a conta que não vê os campos protegidos, e as telas em `page-spacing.spec.ts` | **nada reprova** |
| a jornada em `scripts/acceptance.py`, e as linhas em `## Telas e ações` do mapa | `python scripts/behavior_map.py` reprova o item do menu sem linha |
| o retrato: `./scripts/verify.ps1 -Stage Portraits -Update`, com a diferença lida | `portrait.spec.ts` reprova |

Olhe cada tela em 1280 e 375 px, com o mouse em cima, só pelo teclado, com o maior texto que o servidor aceita e com 100 itens. Nenhum teste vê tela feia.

## Rodar só o que mudou

- Regra: `./gradlew :finance:<contexto>:test -PtestSuite=unit` e `./gradlew :finance:<contexto>:pitest` (90% das mutações do `domain`).
- Tela: em `frontend/`, `npx vitest run tests/<contexto>.test.tsx` e `npm run mutation -- <pacote>`.
- Estilo e arquitetura: `./gradlew ktlintFormat`, e depois `./gradlew ktlintCheck detekt test -PtestSuite=architecture`.
- Banco: `./scripts/verify.ps1 -Stage Integration`, que confere os retratos antes dos testes e sobe e apaga o próprio banco. `-DatabasePort` troca a porta quando outra execução a usa.
