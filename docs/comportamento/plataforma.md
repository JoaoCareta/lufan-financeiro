# Plataforma

Contexto: `shared`.

O que vale para todos os contextos: erros, limites de leitura, dinheiro, datas, migrações e as peças comuns das telas. O código fica em `platform/kernel`, `platform/persistence`, `platform/web`, `finance/app` e `frontend/packages/shared`.

## Telas e ações

A plataforma não tem tela própria. Estas são as peças que toda tela usa.

| Tela | Ação | Rota | Permissão | Prova |
|---|---|---|---|---|
| Formulário | Saber o que corrigir: a frase diz o campo, que fica marcado e recebe o foco | a da tela | a da tela | `entry-form.test.tsx › o campo barrado pelo navegador sai como frase da tela, marcado e com o foco, até mudar` `entry-form.test.tsx › o texto longo demais é recusado pela tela, sem ser cortado nem enviado` `entry-form.test.tsx › a recusa que cita um campo aparece junto dele, marcado e com o foco, até ele mudar; o que foi digitado fica` |
| Formulário | Reenviar quando a resposta não chega, sem gravar duas vezes | a da tela | a da tela | `entry-form.test.tsx › sem resposta, os campos ficam travados e o reenvio leva a mesma chave e os mesmos valores` `entry-form.test.tsx › o envio que voltou com a tela e foi recusado mantém o que foi digitado; o confirmado limpa` `parties.spec.ts › cadastra com a resposta perdida no caminho, edita, inativa e reativa um parceiro` |
| Formulário | Ler o efeito do comando e confirmar antes de enviar | a da tela | a da tela | `entry-form.test.tsx › o comando com pergunta só vai depois da confirmação, e o reenvio não pergunta de novo` |
| Formulário | Sair sem esperar a resposta: ela não traz a pessoa de volta nem apaga o que ela digita em outra tela | a da tela | a da tela | `parties.test.tsx › a resposta que chega depois > de quem já abriu outro parceiro não tira a tela nem o que se digita` `parties.test.tsx › a resposta que chega depois > de quem já trocou de empresa não abre na empresa nova o parceiro da outra` `parties.test.tsx › a resposta que chega depois > durante o envio, Cancelar espera: ele não desfaz o que já foi` |
| Formulário | Saber, já em outra tela, que o envio foi recusado: um aviso com o nome do formulário e o motivo fica no alto até ser fechado ou até o seguinte, também quando as permissões mudam. Ele só aparece na empresa em que o envio foi feito. A confirmação não avisa | a da tela | a da tela | `entry-form.test.tsx › a resposta que chega depois de sair do formulário > a recusa que chega depois de sair do formulário avisa com o nome dele e o motivo` `entry-form.test.tsx › a resposta que chega depois de sair do formulário > a confirmação que chega depois de sair não avisa` `shared.test.tsx › o aviso da empresa fica na tela nova até ser fechado` `account-context.test.tsx › o aviso do envio recusado depois de sair do formulário > continua na tela quando as permissões mudam` `account-context.test.tsx › o aviso do envio recusado depois de sair do formulário > continua na tela quando o próprio 403 mostra que a permissão foi tirada` `account-context.test.tsx › o aviso do envio recusado depois de sair do formulário > só aparece na empresa dele, também quando a resposta chega com outra aberta` |
| Formulário | Recarregar o cadastro que outra pessoa mudou, sem perder sem aviso o que foi digitado | a da tela | a da tela | `entry-form.test.tsx › o cadastro que outra pessoa mudou > oferece recarregar, e só troca o que foi digitado depois de perguntar` `entry-form.test.tsx › o cadastro que outra pessoa mudou > o comando sem campos recarrega na hora; outra recusa, ou quem não sabe recarregar, não oferece` |
| Campo de valor | Digitar em português: vírgula nos centavos, ponto só no milhar | sem rota | a da tela | `shared.test.tsx › decimal > lê o que se digita em português: vírgula nos centavos, ponto só no milhar` `shared.test.tsx › decimal > recusa o ambíguo e o malformado, sem adivinhar` |
| Lista | Filtrar, e ver a página seguinte por "Mostrar mais", sem a tabela sumir entre uma resposta e outra | a da tela | a da tela | `shared.test.tsx › leituras > o filtro novo volta à primeira página e mantém a lista na tela até a resposta` `shared.test.tsx › leituras > Mostrar mais junta a página seguinte à lista, e some na última` `shared.test.tsx › leituras > a página seguinte que falha não tira a lista da tela, e a nova tentativa lê só ela` `shared.test.tsx › leituras > voltar a um filtro anterior começa da primeira página, e não da última que ele mostrou` `shared.test.tsx › leituras > o registro que mudou de página entre uma leitura e outra aparece uma vez, como está agora` |
| Endereço da página | Voltar, avançar e abrir um endereço guardado; o desconhecido abre a primeira tela liberada | sem rota | a da tela | `shared.test.tsx › rotas na URL > a mesma rota não repete a entrada no histórico, e o Voltar restaura a anterior` `navigation.test.ts › o endereço antigo /login abre a primeira tela liberada` `shared.test.tsx › rotas na URL > a tela que fecha um formulário fica no lugar dele no histórico: o Voltar não o reabre` |
| Link de uma tela | Abrir sem recarregar a página, ou em outra aba | sem rota | a da tela | `shared.test.tsx › rotas na URL > o link troca de tela sem recarregar, e com uma tecla de outra aba fica por conta do navegador` |

## Rotas

| Rota | Autorização | O que faz | Prova |
|---|---|---|---|
| `GET /api/ready` | pública | Diz só se a API está pronta: 200 com todas as migrações aplicadas na subida, o diretório de pessoas configurado e o banco respondendo, 503 sem isso. A migração que falhou numa versão mais nova não conta, para a volta à anterior ficar pronta | `ReadinessTest#readyOnlyWithMigrationsAndDirectory()` `ReadinessTest#notReadyWithoutAppliedMigrationsOrDirectory()` `ReadinessTest#notReadyWithAFailedMigration()` `ReadinessTest#aFailedMigrationOfANewerVersionDoesNotCount()` `ReadinessTest#notReadyWhileAnyModuleLacksMigrations()` `ReadinessTest#notReadyWithoutTheDatabase()` `ReadinessTest#theMigrationsAreReadOnceAtTheStart()` |
| `GET /api/ready/detail` | quem entrou | Diz quantas migrações foram aplicadas e se o diretório está configurado; sem login, 401 | `ReadinessTest#readyOnlyWithMigrationsAndDirectory()` `ResponseContractTest#theOpenRoutesMatchTheirSchemas()` |
| `* /error` | interna do Spring | Responde ao erro que nenhuma rota tratou. Só o servidor chega a ela: um pedido de fora sem token recebe 401 | `SecurityTest#theErrorAddressIsNotOpen()` `SystemPortraitTest#systemMatchesTheRecordedPortrait()` |

## Regras de negócio

### Pedidos e respostas

| Regra | Recusa | Prova |
|---|---|---|
| Cada tipo de recusa tem um código: dado inválido 400, não encontrado 404, conflito 409, serviço fora 503 | `{"error": "frase."}` | `WebErrorsTest#eachDomainErrorHasItsStatusAndTheDenialHasNoBody()` `ContractTest#everyErrorHasTheSameBody()` |
| A falha que ninguém previu não encerra a sessão nem mostra o detalhe interno | 500 | `SecurityTest#anUnexpectedFailureIsNotTheEndOfTheSessionEither()` |
| A falta de permissão não diz nada além do código | 403 sem corpo | `WebErrorsTest#eachDomainErrorHasItsStatusAndTheDenialHasNoBody()` |
| Toda recusa é uma frase com ponto final | nenhuma | `WebErrorsTest#everyRefusalEndsWithAFullStop()` |
| O pedido malformado não recebe de volta o detalhe do erro; o log guarda o tipo e o lugar dele, sem o texto digitado | 400 "Dados inválidos." | `WebErrorsTest#malformedInputGetsAFixedMessageAndItsKindGoesToTheLog()` |
| O valor de uma lista fixa só é lido pela chave dele, nunca pela posição | 400 "Dados inválidos." | `ValueJsonTest#anEnumIsReadByItsKeyAndNeverByItsPosition()` |
| A chave repetida no banco vira conflito, sem citar a chave | 409 "Já existe um cadastro com esses dados." | `WebErrorsTest#aDuplicateKeyIsAConflictThatDoesNotQuoteTheKey()` |
| No impasse entre duas gravações, o banco desfaz uma inteira, e a resposta dela pede para tentar de novo, em qualquer rota: nada foi gravado nele, e a exceção vai ao log como aviso. A espera esgotada por uma trava e a consulta que passa de 30 segundos continuam em 500. A frase é a da API: o formulário mostra o resultado pendente, para reenviar a mesma operação | 503 "Outra pessoa está gravando os mesmos dados; tente de novo." | `WebErrorsTest#aLockFailureAsksToTryAgain()` |
| O corpo do pedido tem limite de tamanho, profundidade e dígitos | 400 "Dados inválidos." | `ValueJsonTest#jsonReadingHasLimits()` `ReadLimitsTest#theSpringMapperIsBornWithTheReadLimits()` |
| O contrato publicado é o que a API responde, e a tela é compilada contra ele | nenhuma | `ContractTest#openApiMatchesHandlers()` `ContractTest#declaredResponsesAreTheOnesTheRoutesProduce()` `ResponseContractTest#theAdministrationMatchesItsSchemas()` |
| A página só chama `/api/` no próprio endereço | "Endereço inválido." | `shared.test.tsx › porta para o servidor > o pedido nunca sai de /api/ na própria origem` |
| As páginas do sistema só carregam o que é do próprio endereço, e só chamam a ele e ao login que a instalação declara: todas levam a política de segurança (CSP), e nada do sistema esbarra nela, nem a ida ao login, nem a renovação da sessão com ele em outro endereço. O endereço que não existe abre o sistema | o navegador bloqueia | `access.spec.ts › o endereço antigo abre o sistema, com a política de segurança da página ativa` `access.spec.ts › com o login em outro endereço, o link direto volta à tela pedida, a sessão se renova e o Sair encerra` |
| Do destino guardado na aba enquanto a pessoa entra só sai uma tela do sistema, no próprio endereço | abre a raiz ou o painel | `login-return.test.tsx › do destino guardado só sai uma rota da aplicação: %s` |
| O endereço gravado no histórico é o da conexão, com até 45 caracteres, e nunca o que o pedido diz em `X-Forwarded-For` | nenhuma | `FoundationRulesTest#clientAddressIsTheCurrentRequestAddressUpTo45Characters()` `history.spec.ts › o histórico guarda quem fez o quê, com a tentativa negada` |

### Comando repetido

| Regra | Recusa | Prova |
|---|---|---|
| O comando sem resposta guarda a intenção na aba e é reenviado com a mesma chave; a recusa a descarta; dois cliques enviam um pedido | "Resultado pendente. Reenvie para consultar a mesma operação." | `shared.test.tsx › comando idempotente > resposta perdida mantém a intenção; recusa a descarta; clique duplo envia uma vez` |
| Com o armazenamento do navegador bloqueado ou cheio, a intenção fica na memória da página: volta com a tela, e recarregar ou fechar pergunta antes | "Resultado pendente. Reenvie antes de sair ou recarregar a página: o navegador não guardou este envio." | `shared.test.tsx › comando idempotente > com o armazenamento %s, o comando pendente volta com a tela, e recarregar pergunta antes até ele se resolver` `entry-form.test.tsx › com o armazenamento %s, o aviso pede para reenviar antes de sair, e o reenvio leva a mesma chave` |
| O formulário tem uma chave só até o servidor confirmar, também depois de uma recusa; o seguinte leva outra | nenhuma | `entry-form.test.tsx › a chave é uma só até o servidor confirmar, também depois de uma recusa, e o formulário seguinte leva outra` |
| A revisão lida vai com o envio pendente: a leitura mais nova não a troca debaixo do que foi digitado | nenhuma | `entry-form.test.tsx › a revisão lida vai com o envio pendente: a leitura mais nova não a troca debaixo do que foi digitado` |
| Sair apaga os comandos guardados | nenhuma | `shared.test.tsx › comando idempotente > sair apaga os comandos guardados e preserva o resto da aba` |

### Dinheiro, números e texto

| Regra | Recusa | Prova |
|---|---|---|
| Dinheiro tem duas casas, compara pelo valor e viaja como texto ([ADR 0007](../adr/0007-dinheiro-com-duas-casas.md)) | nenhuma | `KernelValuesTest#moneyKeepsCentsAndComparesByValue()` `ValueJsonTest#moneyTravelsAsDecimalText()` `shared.test.tsx › dinheiro > preserva centavos além do inteiro seguro` |
| O valor digitado tem no máximo duas casas e um teto ([ADR 0013](../adr/0013-campo-digitado-com-duas-casas.md)) | na tela, "Informe no máximo 2 casas decimais."; na API, 400 com a recusa do campo | `KernelInputsTest#moneyHasTwoPlacesAndACeiling()` `shared.test.tsx › decimal > o número bem formado com mais de 2 casas recebe uma recusa própria` |
| A divisão em parcelas soma o total: a diferença de centavos fica na última | 400 "Informe ao menos uma parcela." ou "O valor não alcança um centavo por parcela." | `MoneySplitTest#thePartsAlwaysAddUpToTheWhole()` `MoneySplitTest#leavesTheDifferenceInTheLastPart()` `MoneySplitTest#refusesPartsBelowOneCent()` |
| O texto perde caracteres invisíveis e de controle e tem limite | 400 com o limite | `KernelInputsTest#textDropsControlAndInvisibleCharactersAndLimitsLength()` |
| A busca tem limite, e `%` e `_` digitados valem como texto | 400 "Busque com até 100 caracteres." | `KernelInputsTest#searchIsCleanAndBounded()` `FilteredQueryTest#aSearchFindsTheTextAnywhereAndReadsWildcardsLiterally()` |

### Datas

| Regra | Recusa | Prova |
|---|---|---|
| A data de um lançamento fica entre 2000 e hoje; o hoje é o do fuso da empresa | 400 "Informe uma data entre 01/01/2000 e hoje." | `KernelInputsTest#businessDatesStayBetween2000AndToday()` `PortContractTest#theDayOfACompanyFollowsItsTimeZone()` `shared.test.tsx › datas no fuso da empresa > o dia civil depende do fuso, não do navegador` |
| O período de consulta não começa depois de terminar, fica entre 2000 e 2100 e tem no máximo um ano | 400 "A data inicial não pode ser posterior à data final.", "Informe um período entre 2000 e 2100." ou "O período máximo é de 1 ano." | `KernelInputsTest#aPeriodStartsNoLaterThanItEnds()` `KernelInputsTest#queryPeriodsMayTouchBothEndsOfTheSupportedRange()` |
| O vencimento pode ser futuro, até 2100. O mensal conta a partir da primeira data: quem vence no dia 31 cai no último dia do mês curto e volta ao 31 no seguinte | 400 "Informe um vencimento entre 2000 e 2100." | `DueDateTest#acceptsAFutureDate()` `DueDateTest#monthlyKeepsTheEndOfTheMonth()` `DueDateTest#staysInsideTheSupportedRange()` |
| O relógio da aplicação é UTC | nenhuma | `FoundationRulesTest#applicationClockIsUtc()` |

### Banco

| Regra | Recusa | Prova |
|---|---|---|
| As migrações rodam na subida, módulo a módulo, a plataforma primeiro; ela recusa um banco que não conhece ([ADR 0010](../adr/0010-migracoes-por-modulo.md)) | a API não sobe | `MigrationsTest#platformFirstAndOnlyItRefusesAnUnknownDatabase()` `ApplicationTest#theMainFunctionStartsAReadyApplication()` |
| O banco da versão anterior, a da `master`, sobe para esta sem perder registro. | a verificação reprova | `RecentUpgradeTest#migratesTheRecentInstallationToTheCurrentSchema()` `RecentUpgradeTest#keepsEveryRecordOfTheRecentInstallation()` |
| O banco criado com outra ordenação de texto fica igual ao nosso | nenhuma | `ServerCollationTest#migratesADatabaseCreatedWithTheServerDefaultCollation()` |
| Os dados de demonstração só entram quando pedidos | a API não sobe se a demonstração vier sem o login dela | `FinanceSchemaTest#demoOnlyWhenEnabled()` `FinanceSchemaTest#demoWithoutItsLoginDoesNotStart()` |
| A conta que a API usa no banco não muda o esquema nem apaga os gatilhos | o banco recusa | `AuditTrailTest#theApiAccountCannotChangeTheSchemaOrDropTheGuards()` |
| Sem o banco, o pedido espera uma conexão por 5 segundos, e não mais | 500; em `GET /api/ready`, 503 | `ApplicationTest#aMissingDatabaseIsToldInSeconds()` `SecurityTest#anUnexpectedFailureIsNotTheEndOfTheSessionEither()` `ReadinessTest#notReadyWithoutTheDatabase()` |
| Nenhuma consulta passa de trinta segundos | o banco a interrompe | `QueryLimitsTest#everyConnectionStopsAQueryAfterThirtySeconds()` |

### Operação

Conferido com o sistema inteiro no ar, pelos cadastros de Parceiros, pelas liquidações de Títulos e pelos relatórios (`./scripts/verify.ps1 -Stage Operations`).

| Regra | Recusa | Prova |
|---|---|---|
| Com 8 cadastrando e 4 lendo sem parar, ao mesmo tempo, 95% dos pedidos respondem em até 2 segundos, e toda leitura traz os cadastros já confirmados | nenhuma | `parties.spec.ts › leituras e cadastros simultâneos respondem no prazo, e cada leitura traz todo cadastro já confirmado` |
| A API derrubada no meio dos cadastros não perde nenhum que confirmou. O pedido que ficou sem resposta é reenviado com a mesma chave e vira um cadastro só | nenhuma | `parties.spec.ts › a parada forçada da API não perde cadastro confirmado, e o reenvio do que ficou sem resposta não duplica` |
| A cópia do banco, tirada com o sistema no ar, não segura os cadastros e guarda o banco do instante em que começou: basta para refazê-lo num banco vazio, com o mesmo esquema e as mesmas linhas. O reenvio de um pedido de antes da cópia não cria outro cadastro; o que entrou depois de ela começar não está nela, e o reenvio o cadastra | nenhuma | `parties.spec.ts › o banco refeito do zero com a cópia volta igual, e o reenvio de um pedido antigo não duplica` |
| Com 5.000 lançamentos no caixa e 5.000 títulos em aberto, 8 pessoas liquidando com clique duplo e 4 lendo sem parar, 95% dos pedidos respondem em até 2 segundos. No fim, o saldo de cada título e o de cada conta batem com as liquidações confirmadas | nenhuma | `titles.spec.ts › com 5.000 lançamentos e 5.000 títulos na base, liquidações e leituras simultâneas respondem no prazo, e os livros batem` |
| A API derrubada no meio das liquidações não perde nenhuma que confirmou, e o reenvio da que ficou sem resposta não a dobra, nem no título nem no caixa | nenhuma | `titles.spec.ts › a parada forçada da API não perde liquidação confirmada, e o reenvio das que ficaram sem resposta não dobra nenhuma` |
| A cópia tirada com liquidações entrando guarda o título e o caixa do mesmo instante: no banco refeito, os livros batem | nenhuma | `titles.spec.ts › o banco refeito com a cópia tirada no meio das liquidações volta com os livros batendo, e o reenvio não dobra nenhuma` |
| Com um ano de 30.000 liquidações, 5.000 títulos em aberto e 1.000 transferências numa empresa, 8 pessoas liquidando com clique duplo e 4 lendo sem parar o painel, o DRE de 12 meses nos dois regimes e o fluxo de 12 meses, 95% dos pedidos respondem em até 2 segundos. Antes e depois da carga, os relatórios batem com os livros: o resultado por caixa é a soma das liquidações e dos estornos, e o por competência, a dos títulos, mês a mês; o saldo realizado de hoje é a soma das contas. Durante a carga, os saldos e os resultados de cada painel são do mesmo instante | nenhuma | `reports.spec.ts › com um ano de 30.000 liquidações e 5.000 títulos em aberto, os relatórios respondem no prazo enquanto outros liquidam, e batem com os livros` |

## Fatos publicados

A plataforma não publica fatos.

## Integrações e configuração

| Variável | Para que serve |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | O banco e a conta com que a API lê e grava dados |
| `DB_MIGRATE_USER`, `DB_MIGRATE_PASSWORD` | A conta que aplica as migrações. Sem elas, vale a da API |
| `FINANCE_DEMO` | `true` carrega os dados de demonstração |
| `FINANCE_DEMO_ISSUER`, `FINANCE_DEMO_JWKS` | O login do cliente de demonstração |
| `LOGIN_ORIGIN`, do servidor da página | A origem do login, quando ele fica em outro endereço, como `https://login.exemplo.com`; `http://` só vale para `localhost` e `127.0.0.1`. Vazia, a página só fala com o próprio endereço; o que não for uma origem a impede de subir |

O servidor da página (`infra/nginx.conf`) entrega os arquivos, repassa `/api/` e `/auth/`, envia os cabeçalhos de segurança e grava o endereço da conexão no lugar do que o navegador disser. Sem o login no ar, ele mostra uma página própria, "Login indisponível", com o mesmo código do erro. O `scripts/test_infrastructure.py` confere esses dois últimos pontos e o `LOGIN_ORIGIN`.
