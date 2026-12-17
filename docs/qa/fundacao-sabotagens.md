# Sabotagens da fundação

Um portão é uma conferência automática que barra um erro antes de ele entrar no projeto. Ele só vale se reprovar de verdade. Por isso cada erro abaixo foi posto de propósito, um por vez, numa cópia descartável do projeto, e o portão dele foi rodado. Nada do que está aqui foi para o repositório.

Feito em 16/12/2026, sobre o commit `c2610a4`. Sem sabotagem nenhuma, a verificação completa passa.

## O que foi sabotado

| O que foi mudado | Quem reprovou | O que a mensagem diz |
|---|---|---|
| A rota de cadastrar parceiro perdeu a autorização | `BoundariesTest`, `everyRouteDeclaresItsAuthorization` | `PartyController.register(…) sem autorização: ponha @RequiresAction, ou chame o Authorizer no caso de uso` |
| Parceiros leu a tabela `account`, que é de acesso | `TableOwnershipTest`, `onlyTheOwnerQueriesItsTables` | `JdbcParties.kt cita account, que é de access: peça o dado pela api de access` |
| A lista de parceiros perdeu o filtro da empresa (`company_id`) | `TenantIsolationTest`, `noListShowsARecordOfTheOtherClient` (**escapava**, veja abaixo) | `GET /api/companies/{company}/parties mostra registro de outro cliente: falta a empresa no where` |
| O comando de criar parceiro perdeu a trava da empresa | `PartyRacesTest`, os dois testes de criação | `o segundo pedido não esperou o primeiro: o comando trava a empresa com companies.lock antes de ler` |
| Uma consulta passou a poder gravar | `BoundariesTest`, `readsNeverWrite` | `PartyController.page(…) chama PartyQuery.page(…) sem readOnly = true` |
| Uma condição do domínio de Parceiros foi invertida | `PartyTest`, e por isso o Pitest nem começa | `1 tests did not pass without mutation`, com o nome do teste |
| Os testes dessa condição ficaram sem nenhuma conferência | Pitest, com o piso de 90% | `Mutation score of 85 is below threshold of 90` |
| Um teste de Parceiros foi apagado | `inventory.py` | `ausente: unit\|finance.PartyTest#onlyAnActivePartyIsDeactivated`, e como aceitar, se for de propósito |
| Mudaram um botão, um parágrafo e uma coluna de tela | Retrato das telas, `portrait.spec.ts` | O texto antigo e o novo de cada um, e o comando que aceita a mudança |
| Uma coluna da V1 mudou de tamanho depois de publicada | Ensaio de atualização, `upgrade.ps1` | `uma migração já publicada mudou: devolva o arquivo como estava e ponha a correção numa migração nova` |
| O domínio de Parceiros usou uma anotação do Spring | `BoundariesTest`, `layersPointInward` | `Class Party is annotated with Component` |
| Parceiros usou uma classe interna de acesso | `ModuleGraphTest`, dois testes, e `BoundariesTest` | `:finance:parties depende da implementação :platform:access` |
| Uma tabela nova que só cresce veio sem gatilho | `LedgerTest`, `ledgersAreAppendOnly` | O nome do gatilho que falta e um modelo para copiar |
| Uma migração de acesso alterou a tabela `party` | `TableOwnershipTest`, `onlyTheOwnerChangesItsTables` | `V4__platform_party_login.sql cita party, que é de parties` |
| Um campo novo do pedido ficou fora do contrato da API | `ContractTest`, `everyRequestBodyHasTheFieldsOfItsClass` | A rota, a classe e os dois conjuntos de campos |
| O documento do parceiro saiu para quem não pode vê-lo | `CompanyFieldProjectionTest` | `precisam da permissão dos contatos e saíram sem ela: [document]` |
| `@Suppress` no Kotlin | `BoundariesTest`, `lintIsNeverSilenced` | O arquivo e a anotação |
| `!!` no Kotlin | `BoundariesTest`, `noNotNullAssertion` | `JdbcParties.kt:50: troque o !! por checkNotNull, com a mensagem, ou por one(...) numa consulta` |
| `eslint-disable` no front | ESLint | O comentário não tem efeito, e o erro que ele tentava esconder aparece |
| `NOSONAR` | `test_code_rules.py` | O arquivo, a linha e `conserte o código e o tire` |
| Conta de dinheiro com `number` no front | ESLint | `Conta de dinheiro só nos helpers de @finance/shared` |
| Código sem teste num módulo só: uma vez no back-end, outra no front | `coverage.py` | `platform/persistence/total linhas: 39/71, abaixo de 90%`, e o arquivo que lista o que falta |
| Uma action do CI sem o SHA do commit | `test_infrastructure.py` | A linha do workflow e `troque a versão pelo SHA do commit dela` |
| Um job novo fora da "Verificação final" | `test_infrastructure.py` | O nome do job e ``ponha o job no `needs` do `verify` `` |

## O que escapava e foi consertado

| Erro que passava | Por que passava | Como ficou |
|---|---|---|
| Lista sem o filtro da empresa | O `TenantIsolationTest` só conferia rotas com um id no caminho. Quem pegava a lista eram os testes de Parceiros, e a de um módulo novo dependia de alguém lembrar | Um teste novo lê todas as listas, as de hoje e as que vierem, com os dois clientes. Ele também pegou o mesmo erro em pessoas, perfis e histórico |
| Tabela de outro módulo depois de uma vírgula (`from party p,account a`) ou num texto partido (`"select id from " + "account"`) | A regra só olhava a palavra logo depois de `from` ou `join`, e um texto de cada vez | Vale o nome em qualquer lugar do comando, e os textos ligados por `+` contam como um só |
| `!!` depois de uma chave (`firstOrNull { … }!!`) | A regra só conhecia letra, parêntese e colchete antes do `!!` | A chave entrou na regra |
| Conta com principal ou multa no front (`principal + fine`) | A regra reconhece dinheiro pelo nome da variável, e esses dois faltavam | Os dois nomes entraram |

O teste novo das listas foi visto reprovar em cada uma das quatro. Os outros três consertos têm o exemplo ruim no teste da própria regra.

As mensagens também mudaram. A tela e o log do CI mostravam só a linha do teste que falhou, sem a explicação: agora a explicação aparece. E doze mensagens passaram a dizer o que consertar: onze só mostravam a diferença, e a do ensaio de atualização trazia um conselho errado do Flyway.

## O que saber

- **Ensaio de atualização.** A `master` ainda não tem banco, e por isso o ensaio do dia a dia compara a revisão com ela mesma e avisa disso. A prova usou uma base que já tem a V1: `upgrade.ps1 -From c2610a4`. Até a fundação entrar na `master`, uma V1 editada e já commitada só é pega assim.
- **Mutação.** O Pitest roda toda noite no CI, e não a cada push. A condição invertida é pega antes, pelo teste de unidade.
- **Dinheiro no front.** A regra depende do nome da variável. Um nome de dinheiro que ela não conhece passa: quem criar um acrescenta em `MONEY_NAME`, no `eslint.config.js`.
